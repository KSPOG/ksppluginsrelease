package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

public final class BakedFoodTest
{
    public static void main(String[] args)
    {
        int count = 0;
        for (ProcessingProfitMethod method : ProcessingProfitMethod.values())
        {
            if (!method.name().startsWith("BAKE_")) continue;
            count++;
            check(method.recipe.station() == ProductionRecipe.Station.RANGE);
            check(method.minimumSelectionLevel > method.level);
            check(BakedFood.burntId(method.firstId) > 0);
            check(BakedFood.stockOnly(method.firstId) == (method.outputId == 1891 || method.outputId == 2289));
            int units = ProductionBatchCalculator.units(method.recipe, id -> 100, id -> 0,
                    28, 28, method.extraSlotsPerAttempt);
            check(units == (method.outputId == 1891 ? 14 : 28));
        }
        check(count == 6);
        check(BakedFood.cost(1889, id -> 10) == 30);
        check(BakedFood.cost(2287, id -> id == 1985 ? 0 : 10) == 0);
        check(BakedFood.cost(2287, id -> Integer.MAX_VALUE) == 0);
        check(BakedFood.cost(2307, id -> 42) == 42);
        System.out.println("Range baking, stock restrictions, returned tins and input pricing passed.");
    }

    private static void check(boolean valid)
    {
        if (!valid) throw new AssertionError();
    }
}
