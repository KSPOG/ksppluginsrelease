package net.runelite.client.plugins.microbot.kspstandaloneflipper;


/** An absolute bank quantity never identifies a collection. Compare verified container deltas. */
final class BankReceipts {
    private StandaloneFlipperScript.View before;
    private long checked;
    private String pending;
    private long sampled;
    private int epoch;

    void clear() {
        before = null;
        pending = null;
    }

    void remember(StandaloneFlipperScript.View view, long now) {
        if (before != null && (before.world != view.world || before.bankEpoch != view.bankEpoch
                || view.bank >= 0)) before = null;
        if (view.freshBank && view.bank >= 0 && view.bankEpoch > 0) {
            before = view;
            checked = now;
        }
    }

    void capture(Trade t, StandaloneFlipperScript.View view, long now) {
        t.bankStockBefore = t.bankCoinsBefore = null;
        if (before == null || now < checked || now - checked > 120000
                || before.world != view.world || before.bankEpoch != view.bankEpoch
                || !before.name.equals(view.name) || before.inventory.containsKey(t.item)) return;
        t.bankStockBefore = before.bankItems.getOrDefault(t.item, 0L);
        // Only accept a GP deposit if the exact terminal offer was already visible at the bank.
        if (t.sameCollection(before.offers.get(t.slot)) && before.coins == view.coins)
            t.bankCoinsBefore = before.bank;
        before = null;
    }

    boolean sampling() {
        return pending != null;
    }

    Trade observe(SlotBook book, StandaloneFlipperScript.View v, ReceiptRecovery receipts,
            long now, int retries) {
        if (v.freshBank && v.bankEpoch > 0 && v.bank >= 0 && !v.historyOpen
                && book.open.stream().noneMatch(t -> t.collecting() || t.phase == Trade.Phase.BUY_INTENT)) {
            for (Trade t : book.open) {
                if (book.ambiguousCredit(t, v)) continue;
                Trade result = verify(t, v, receipts.baseline(t.id), now, retries);
                if (result == null) continue;
                String key = t.id + "/" + v.bank + "/" + v.coins + "/" + result.phase
                        + "/" + v.bankItems.getOrDefault(t.item, 0L);
                if (!key.equals(pending) || epoch != v.bankEpoch || now < sampled || now - sampled > 4000) {
                    pending = key;
                    epoch = v.bankEpoch;
                    sampled = now;
                    return null;
                }
                if (now - sampled < 750) return null;
                clear();
                return result;
            }
        }
        pending = null;
        return null;
    }

    private static Trade verify(Trade t, StandaloneFlipperScript.View v, Long base, long now, int retries) {
        if (t.phase != Trade.Phase.REVIEW || t.bankStockBefore == null || t.bankStockBefore < 0
                || t.receiptWorld <= 0 || v.world != t.receiptWorld || t.slot >= v.capacity
                || now < t.receiptStarted || (!t.bankedStock && v.offers.containsKey(t.slot))
                || AutomaticReview.matching(t, v)) return null;
        long change = v.bankItems.getOrDefault(t.item, 0L) - t.bankStockBefore;
        int held = v.inventory.getOrDefault(t.item, 0);
        Trade candidate = Trade.read(t.snapshot());
        if (t.bankedStock) {
            if (change != 0 || held != t.outstanding() || held <= 0) return null;
            candidate.bankedStock = false;
            if ("CANCELLED_SELL".equals(t.terminal)
                    && (!t.abortSent || t.abortAt <= 0 || t.reprices >= retries)) {
                candidate.reason = "Cancelled sale with returned stock";
            } else {
                candidate.phase = Trade.Phase.HELD;
                candidate.reason = "Verified returned bank stock";
            }
            return candidate;
        }
        if (!t.awaitingReceipt() || base == null || base < 0 || base > Integer.MAX_VALUE
                || held != 0 || change != t.outstanding()) return null;
        long bankDelta = t.bankCoinsBefore == null ? 0 : v.bank - t.bankCoinsBefore;
        if (bankDelta < 0 || bankDelta > Integer.MAX_VALUE || (bankDelta > 0 && v.coins != base)
                || (change == 0 && bankDelta == 0)) return null;
        candidate.phase = t.receiptPhase;
        candidate.receiptPhase = null;
        candidate.reason = "";
        candidate.coinsBefore = base;
        candidate.settle(t.outstanding(), v.coins + bankDelta, retries);
        candidate.coinsBefore = t.coinsBefore;
        if (candidate.phase == Trade.Phase.REVIEW && !candidate.stockReview()) return null;
        candidate.bankReceipt = bankDelta > 0;
        if (change > 0) {
            candidate.bankedStock = true;
            candidate.phase = Trade.Phase.REVIEW;
            candidate.reason = "Verified bank receipt - withdraw " + change + " and reopen bank";
        }
        return candidate;
    }
}
