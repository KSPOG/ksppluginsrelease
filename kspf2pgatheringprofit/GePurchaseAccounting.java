package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

/** Session purchase totals, counted only after the purchased stock is verified. */
final class GePurchaseAccounting
{
    private volatile long confirmed;
    private long pendingCollection;
    private long pendingRecipeStock;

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
