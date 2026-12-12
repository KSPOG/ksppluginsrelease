package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

/** Session purchase totals, counted only after the purchased stock is verified. */
final class GePurchaseAccounting
{
    private volatile long confirmed;
    private long pendingCollection;
    private long pendingRecipeStock;

    static boolean returnedStock(int before, int sold, int remaining, long present)
    {
        return sold >= 0 && remaining > 0 && before >= (long) sold + remaining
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

    long acknowledgeCollection(boolean recipeTrip)
    {
        long cost = pendingCollection;
        pendingCollection = 0;
        if (recipeTrip) pendingRecipeStock += cost;
        else confirmed += cost;
        return cost;
    }

    void confirmRecipeStock()
    {
        confirmed += pendingRecipeStock;
        pendingRecipeStock = 0;
    }

    void clearUnconfirmed()
    {
        pendingCollection = pendingRecipeStock = 0;
    }

    void reset()
    {
        clearUnconfirmed();
        confirmed = 0;
    }
}
