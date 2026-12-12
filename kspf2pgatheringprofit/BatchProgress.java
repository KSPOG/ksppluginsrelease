package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

/** Count whole attempts across split inventory updates and reconcile before banking. */
final class BatchProgress
{
    private final int initial, initialSecond;
    private final ProcessingProfitMethod method;

    BatchProgress(ProcessingProfitMethod method, int initial, int initialSecond)
    {
        this.initial = initial;
        this.initialSecond = initialSecond;
        this.method = method;
    }

    int newAttempts(int remaining, int recorded)
    {
        return Math.max(0, method.recipe.attemptsConsumed(initial, remaining) - recorded);
    }

    boolean settled(int remaining, int second, int attempts, int outputs, int burns, boolean trackBurns)
    {
        if (initial - remaining != attempts * method.firstAmount || outputs < 0) return false;
        if (method.secondId > 0 && initialSecond - second != attempts * method.secondAmount) return false;
        int maximum = attempts * method.outputQuantity;
        if (trackBurns) return burns >= 0 && outputs <= maximum && maximum - outputs == burns;
        // Iron and other range recipes may consume inputs without a saleable output.
        if (method.recipe.station() == ProductionRecipe.Station.RANGE || method.recipe.successProbability() < 1)
            return outputs <= maximum;
        return outputs == maximum;
    }
}
