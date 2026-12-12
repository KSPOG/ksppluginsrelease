package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.Properties;

/** Read-only recovery of a delayed collect. No repeat GE click and no cross-transaction receipt. */
final class ReceiptRecovery {
    private String id;
    private long coins, sampledAt;
    private int quantity;

    void clear() {
        id = null;
    }

    Trade observe(
            Trade t, Properties last, StandaloneFlipperScript.View view, long now, int retries) {
        if (!t.awaitingReceipt()
                || view.world != t.receiptWorld
                || t.slot >= view.capacity
                || now < t.receiptStarted
                || now - t.receiptStarted > 60000
                || !t.snapshot().getProperty("trade").equals(last.getProperty("trade"))
                || view.offers.containsKey(t.slot)
                || view.occupied.contains(t.item)
                || view.offers.values().stream().anyMatch(o -> o.item == t.item)) {
            clear();
            return null;
        }
        int held = view.inventory.getOrDefault(t.item, 0);
        Trade candidate = Trade.read(t.snapshot());
        candidate.phase = t.receiptPhase;
        candidate.receiptPhase = null;
        candidate.reason = "";
        candidate.settle(held, view.coins, retries);
        if (candidate.phase == Trade.Phase.REVIEW && !candidate.stockReview()) {
            clear();
            return null;
        }
        if (!t.id.equals(id)
                || coins != view.coins
                || quantity != held
                || now < sampledAt
                || now - sampledAt > 4000) {
            id = t.id;
            coins = view.coins;
            quantity = held;
            sampledAt = now;
            return null;
        }
        if (now - sampledAt < 750) return null;
        clear();
        return candidate;
    }

    boolean sampling() {
        return id != null;
    }
}
