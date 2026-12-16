package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

/** Durable GP evidence, with separate, deliberately transient inventory samples. */
final class ReceiptRecovery {
    private static final String PREFIX = "receiptBase.";
    private final Map<String, Long> balances = new HashMap<>();
    private final Map<String, Sample> samples = new HashMap<>();

    // A restart can happen inside the normal ten-second collection window.
    // Require delayed evidence even then. There is at most one collecting leg.
    private String interruptedId;
    private long interruptedAt;

    void interrupt(Iterable<Trade> trades) {
        clear();
        for (Trade t : trades) if (t.collecting()) {
            interruptedId = t.id;
            interruptedAt = t.receiptStarted;
        }
    }

    boolean interrupted(Trade t) {
        return t.collecting() && t.id.equals(interruptedId) && interruptedAt == t.receiptStarted;
    }

    private String batch, confirmedId;
    private long batchAt, confirmedGP, confirmedRefund;

    private static final class Sample {
        final long coins, time;
        final int quantity;

        Sample(long coins, long time, int quantity) {
            this.coins = coins;
            this.time = time;
            this.quantity = quantity;
        }
    }

    Long baseline(String id) {
        return balances.get(id);
    }

    void clear() {
        samples.clear();
        batch = confirmedId = null;
    }

    // Only the latest committed observation for each transaction can receive a credit.
    // Store all baselines together so journal compaction cannot lose intervening GP moves.
    ReceiptRecovery stage(Trade previous, Trade next, Properties row) {
        ReceiptRecovery staged = new ReceiptRecovery();
        staged.balances.putAll(balances);
        if (!next.id.equals(interruptedId) || next.collecting()) {
            staged.interruptedId = interruptedId;
            staged.interruptedAt = interruptedAt;
        }
        if (next.id.equals(confirmedId)) {
            if (previous == null || !previous.awaitingReceipt() || next.phase != Trade.Phase.HELD
                    || !Long.toString(confirmedGP).equals(row.getProperty("gpBalance")))
                throw new IllegalStateException("Combined refund checkpoint changed");
            // The inventory already contains the entire verified group. Consume only
            // this order's share. The same journal row checkpoints every sibling.
            staged.balances.remove(next.id);
            staged.balances.replaceAll((id, base) -> Math.addExact(base, confirmedRefund));
        } else staged.advance(previous, next, row);
        staged.balances.forEach((id, gp) -> row.setProperty(PREFIX + id, gp.toString()));
        return staged;
    }

    void replay(Trade previous, Trade next, Properties row) {
        advance(previous, next, row);
        // Older journals have no checkpoint. Replay only provable transitions in row order.
        balances.replaceAll((id, gp) -> Long.parseLong(row.getProperty(PREFIX + id, gp.toString())));
    }

    private void advance(Trade previous, Trade next, Properties row) {
        long before = balances.getOrDefault(next.id, next.coinsBefore);
        balances.remove(next.id);
        if (next.bankReceipt) return; // A bank credit cannot move an inventory GP baseline.
        if (next.awaitingReceipt()) {
            if (next.detachedBatchReceipt) return;
            balances.put(next.id, before);
            return;
        }
        if (balances.isEmpty() || previous == null) return;
        long delta;
        if (previous.phase == Trade.Phase.BUY_INTENT && next.phase == Trade.Phase.BUYING
                && next.dispatched) {
            before = next.submissionCoins;
            delta = -(long) next.requested * next.buy;
        } else if ((previous.collecting() || previous.awaitingReceipt())
                && (next.phase == Trade.Phase.HELD || next.phase == Trade.Phase.COMPLETE
                        || (next.bankUnits > 0 && next.phase == Trade.Phase.ARCHIVED)
                        || next.phase == Trade.Phase.CANCELLED || next.stockReview() || next.bankedStock)) {
            Trade.Phase side = previous.collecting() ? previous.phase : previous.receiptPhase;
            delta = side == Trade.Phase.COLLECT_BUY
                    ? (long) next.requested * next.buy - next.cost
                    : next.proceeds - previous.proceeds;
            if (delta < 0) return;
        } else return;
        if (before < 0 || before > Integer.MAX_VALUE
                || !Long.toString(before + delta).equals(row.getProperty("gpBalance"))) return;
        balances.replaceAll((id, gp) -> Math.addExact(gp, delta));
    }

    Trade observe(SlotBook book, StandaloneFlipperScript.View view, long now, int retries) {
        if (book.open.stream().anyMatch(t -> t.collecting() || t.phase == Trade.Phase.BUY_INTENT)) {
            clear();
            return null;
        }
        confirmedId = null;
        Trade ready = null;
        for (Trade t : book.open) {
            if (!t.awaitingReceipt() || t.detachedBatchReceipt) continue;
            Long base = balances.get(t.id);
            // Stock-only sales are checkpointed at collection; a missing shared
            // debit ledger is irrelevant only when no GP-bearing receipt competes.
            if (base == null && t.receiptPhase == Trade.Phase.COLLECT_SELL
                    && t.cancelledSaleReview() && t.sold == t.soldBefore
                    && t.saleValue == t.valueBefore
                    && t.proceeds == 0 && t.sold == 0
                    && t.coinsBefore > 0 && t.coinsBefore <= Integer.MAX_VALUE
                    && book.open.stream().noneMatch(other -> !other.id.equals(t.id)
                            && (other.collecting() || other.awaitingReceipt() || other.uncertainIntent()
                                    || (other.phase == Trade.Phase.REVIEW && other.expectsCredit()))))
                base = t.coinsBefore;
            Trade candidate = base == null ? null : verify(t, book, view, now, retries, base);
            if (candidate == null || book.ambiguousCredit(t, view)) {
                samples.remove(t.id);
                continue;
            }
            int held = view.inventory.getOrDefault(t.item, 0);
            Sample sample = samples.get(t.id);
            if (sample == null || sample.coins != view.coins || sample.quantity != held
                    || now < sample.time || now - sample.time > 4000) {
                samples.put(t.id, new Sample(view.coins, now, held));
            } else if (now - sample.time >= 750 && (ready == null || !t.expectsCredit())) {
                // Commit exact stock-only receipts before moving any shared GP baseline.
                ready = candidate;
            }
        }
        if (ready != null) {
            clear();
            return ready;
        }
        return sharedRefund(book, view, now);
    }

    // Only fixed buy refunds can be added together. Never partition sale proceeds,
    // a subset of missing credits, or different historical inventory baselines.
    private Trade sharedRefund(SlotBook book, StandaloneFlipperScript.View v, long now) {
        String previous = batch;
        batch = null;
        long total = 0, base = -1;
        int count = 0;
        Trade first = null;
        StringBuilder key = new StringBuilder();
        for (Trade t : book.open) {
            if (!t.awaitingReceipt() || !t.expectsCredit()) continue;
            if (t.detachedBatchReceipt) return null;
            Long gp = balances.get(t.id);
            if (gp == null || gp < 0 || gp > Integer.MAX_VALUE || (base >= 0 && base != gp)
                    || t.receiptPhase != Trade.Phase.COLLECT_BUY || t.receiptWorld != v.world
                    || now < t.receiptStarted || t.slot >= v.capacity || t.purchased <= 0
                    || AutomaticReview.matching(t, v) || v.inventory.getOrDefault(t.item, 0) != t.purchased)
                return null;
            long refund = (long) t.requested * t.buy - t.cost;
            if (refund <= 0 || refund > Integer.MAX_VALUE - total) return null;
            base = gp;
            total += refund;
            count++;
            if (first == null) first = t;
            key.append(t.id).append('/').append(t.updated).append('/').append(refund).append(';');
        }
        if (count < 2 || base + total != v.coins || v.coins > Integer.MAX_VALUE) return null;
        batch = key.append(base).toString();
        if (!batch.equals(previous) || now < batchAt || now - batchAt > 4000) {
            batchAt = now;
            return null;
        }
        if (now - batchAt < 750) return null;
        clear();
        confirmedId = first.id;
        confirmedGP = v.coins;
        confirmedRefund = (long) first.requested * first.buy - first.cost;
        Trade result = Trade.read(first.snapshot());
        result.phase = first.receiptPhase;
        result.receiptPhase = null;
        // Run the same purchase checks against only this order's share of the proven total.
        result.coinsBefore = v.coins - confirmedRefund;
        result.settle(v.inventory.get(first.item), v.coins);
        result.coinsBefore = first.coinsBefore;
        if (result.phase != Trade.Phase.HELD) {
            clear();
            return null;
        }
        result.reason = "Verified exact stock and combined purchase refunds";
        return result;
    }

    private Trade verify(Trade t, SlotBook book, StandaloneFlipperScript.View view, long now, int retries, long base) {
        if (view.world != t.receiptWorld || t.slot >= view.capacity || now < t.receiptStarted
                || AutomaticReview.matching(t, view) || book.ambiguousCredit(t, view)
                || base < 0 || base > Integer.MAX_VALUE || view.coins > Integer.MAX_VALUE)
            return null;
        // A cancelled sale without new fills has no GP credit; exact inventory,
        // baseline GP and terminal offer identity establish its stock receipt.
        if (t.receiptPhase == Trade.Phase.COLLECT_SELL && t.cancelledSaleReview()
                && t.sold == t.soldBefore && t.saleValue == t.valueBefore
                && (view.coins != base || view.inventory.getOrDefault(t.item, 0) != t.outstanding()
                    || book.open.stream().anyMatch(other -> !other.id.equals(t.id)
                            && other.awaitingReceipt() && other.expectsCredit())))
            return null;
        // A sale with new fills requires the exact recorded GP delta and the
        // original receipt checkpoint. Never turn a returned stack into profit.
        if (t.receiptPhase == Trade.Phase.COLLECT_SELL && t.sold > t.soldBefore
                && (view.coins <= base || book.ambiguousCredit(t, view)))
            return null;
        Trade candidate = Trade.read(t.snapshot());
        candidate.phase = t.receiptPhase;
        candidate.receiptPhase = null;
        candidate.reason = "";
        candidate.coinsBefore = base;
        candidate.settle(view.inventory.getOrDefault(t.item, 0), view.coins, retries);
        candidate.coinsBefore = t.coinsBefore;
        if (candidate.phase == Trade.Phase.HELD) {
            candidate.receiptPhase = null;
            candidate.reason = "Delayed cancelled sale receipt verified; "
                    + view.inventory.getOrDefault(t.item, 0) + " units returned";
        }
        return candidate.phase != Trade.Phase.REVIEW || candidate.stockReview() ? candidate : null;
    }

    boolean sampling() {
        return batch != null || !samples.isEmpty();
    }
}
