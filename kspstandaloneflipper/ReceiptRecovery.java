package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

/** Durable GP evidence, with separate, deliberately transient inventory samples. */
final class ReceiptRecovery {
    private static final String PREFIX = "receiptBase.";
    private final Map<String, Long> balances = new HashMap<>();
    private final Map<String, Sample> samples = new HashMap<>();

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
    }

    // Only the latest committed observation for each transaction can receive a credit.
    // Store all baselines together so journal compaction cannot lose intervening GP moves.
    ReceiptRecovery stage(Trade previous, Trade next, Properties row) {
        ReceiptRecovery staged = new ReceiptRecovery();
        staged.balances.putAll(balances);
        staged.advance(previous, next, row);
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
        Trade ready = null;
        for (Trade t : book.open) {
            if (!t.awaitingReceipt()) continue;
            Long base = balances.get(t.id);
            Trade candidate = base == null ? null : verify(t, view, now, retries, base);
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
        if (ready != null) clear();
        return ready;
    }

    private Trade verify(Trade t, StandaloneFlipperScript.View view, long now, int retries, long base) {
        if (view.world != t.receiptWorld || t.slot >= view.capacity || now < t.receiptStarted
                || view.offers.containsKey(t.slot) || view.occupied.contains(t.item)
                || view.offers.values().stream().anyMatch(o -> o.item == t.item)
                || base < 0 || base > Integer.MAX_VALUE || view.coins > Integer.MAX_VALUE)
            return null;
        Trade candidate = Trade.read(t.snapshot());
        candidate.phase = t.receiptPhase;
        candidate.receiptPhase = null;
        candidate.reason = "";
        candidate.coinsBefore = base;
        candidate.settle(view.inventory.getOrDefault(t.item, 0), view.coins, retries);
        candidate.coinsBefore = t.coinsBefore;
        return candidate.phase != Trade.Phase.REVIEW || candidate.stockReview() ? candidate : null;
    }

    boolean sampling() {
        return !samples.isEmpty();
    }
}
