package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

/** Session purchase totals, counted only after the purchased stock is verified. */
final class GePurchaseAccounting
{
    private volatile long confirmed;
    private long pendingCollection;

    static boolean purchasedStock(int before, int filled, long present)
    {
        return before >= 0 && filled > 0 && present == (long) before + filled;
    }

    // A cancelled offer can clear before its refund reaches the bank.
    static boolean settledBuy(int before, int filled, long present, long openingCoins, long cost, long balance)
    {
        if (openingCoins < 0 || cost < 0 || cost > openingCoins || balance != openingCoins - cost)
            return false;
        if (filled == 0) return cost == 0 && before >= 0 && present == before;
        return cost >= filled && purchasedStock(before, filled, present);
    }

    static boolean returnedStock(int before, int sold, int remaining, long present)
    {
        return sold >= 0 && remaining >= 0 && (sold > 0 || remaining > 0) && before >= (long) sold + remaining
                && present == (long) before - sold;
    }

    static boolean plausibleReceipt(long gross, long received)
    {
        return gross > 0 && received >= gross - gross / 50 && received <= gross;
    }

    static boolean validFill(int ordered, int filled, int limit, long amount, boolean buy, boolean complete)
    {
        if (ordered <= 0 || limit <= 0 || filled < 0 || filled > ordered || (complete && filled != ordered))
            return false;
        if (filled == 0) return amount == 0;
        return amount >= filled && (!buy || amount <= (long) filled * limit);
    }

    long confirmed() { return confirmed; }

    void stage(long filledCost)
    {
        if (pendingCollection != 0 || filledCost < 0)
            throw new IllegalStateException("Invalid GE purchase collection");
        pendingCollection = filledCost;
    }

    long acknowledgeCollection()
    {
        long cost = pendingCollection;
        confirmed = Math.addExact(confirmed, cost);
        pendingCollection = 0;
        return cost;
    }

    void clearUnconfirmed() { pendingCollection = 0; }

    void reset()
    {
        clearUnconfirmed();
        confirmed = 0;
    }
}
