package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.Properties;

/** One read-only inspection. Neither missing stock nor matching GP proves a sale. */
final class ReviewEvidence {
    final String id, summary;
    private final String account, trade;
    final boolean verifiedPurchase, buySide;
    private final int world, epoch, inventory;
    private final long banked;
    private final long coins, bank, inspected;

    ReviewEvidence(Trade t, StandaloneFlipperScript.View v, long now, int records,
            long submission, long debit, boolean terminalDebit, boolean buySide, Long receiptBase, String terminal) {
        id = t.id;
        trade = t.snapshot().getProperty("trade");
        account = v.name;
        world = v.world;
        epoch = v.bankEpoch;
        coins = v.coins;
        bank = v.bank;
        inspected = now;
        inventory = v.inventory.getOrDefault(t.item, 0);
        banked = v.bankItems.getOrDefault(t.item, 0L);
        this.buySide = buySide;
        verifiedPurchase = buySide && terminalDebit && debit == t.cost && submission - debit == coins;
        String balance = receiptBase == null ? "No verified collection baseline"
                : "Collection baseline after verified movements " + receiptBase
                        + " GP, observed difference " + (coins - receiptBase) + " GP";
        summary = t.name + " — " + t.reason + "\nTransaction " + id
                + "\n" + records + " retained observations, terminal offer "
                + (terminal.isEmpty() ? "unknown" : terminal)
                + "\nBought " + t.purchased + " for " + t.cost + " GP, sold " + t.sold
                + ", received " + t.proceeds + " GP"
                + "\nPre-bid GP " + (submission > 0 ? Long.toString(submission) : "unknown")
                + ", verified bid debit " + (debit > 0 ? debit + " GP" : "unavailable")
                + "\nCurrent inventory GP " + coins + "\n" + balance
                + "\nNo matching GE offer. Inventory " + inventory + ", bank " + banked + "."
                + "\nThe journal does not prove final settlement."
                + "\nArchive only if you independently resolved this transaction."
                + "\nThis releases " + SlotBook.exposure(t)
                + " GP of exposure. It adds no coins, sales or profit.";
    }

    static String conflict(Trade t, StandaloneFlipperScript.View v, boolean execute) {
        if (execute) return "Disable Execute offers before reviewing " + t.name;
        if (v == null || v.world <= 0 || v.name == null || !v.freshBank || v.bank < 0
                || v.bankEpoch <= 0)
            return "Close the bank for two seconds, then reopen it for a fresh stock check";
        if (v.occupied.contains(t.item) || v.offers.values().stream().anyMatch(o -> o.item == t.item))
            return t.name + " still has a GE offer";
        int inventory = v.inventory.getOrDefault(t.item, 0);
        long banked = v.bankItems.getOrDefault(t.item, 0L);
        if (inventory != 0 || banked != 0)
            return t.name + " in inventory " + inventory + ", in bank " + banked
                    + ". Check the stock before resolving this trade.";
        return null;
    }

    boolean matches(Trade t, StandaloneFlipperScript.View v) {
        return v != null && v.freshBank && account.equals(v.name) && world == v.world
                && epoch == v.bankEpoch && bank == v.bank && coins == v.coins
                && inventory == v.inventory.getOrDefault(t.item, 0)
                && banked == v.bankItems.getOrDefault(t.item, 0L)
                && trade.equals(t.snapshot().getProperty("trade"));
    }

    Trade resolve(Trade t, StandaloneFlipperScript.View v, boolean execute, long now) {
        if (t == null || t.phase != Trade.Phase.REVIEW || t.purchased <= 0
                || !trade.equals(t.snapshot().getProperty("trade"))
                || conflict(t, v, execute) != null || !account.equals(v.name)
                || world != v.world || epoch != v.bankEpoch || bank != v.bank || coins != v.coins
                || now < inspected || now - inspected > 120000) return null;
        Properties snapshot = t.snapshot();
        Trade resolved = Trade.read(snapshot);
        if (!resolved.archive(id, execute, false, 0, 0)) return null;
        resolved.reason = "Manual reconciliation confirmed, excluded from profit. Inventory GP "
                + coins + ", bank GP " + bank + ", matching stock and offers absent. " + t.reason;
        return resolved;
    }
}
