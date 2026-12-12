package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import static net.runelite.client.plugins.microbot.kspf2pgatheringprofit.ProcessingProfitMethod.*;

public final class RangeYieldTest
{
    public static void main(String[] args)
    {
        int mapped = 0;
        for (ProcessingProfitMethod food : values())
        {
            if (food.recipe.station() != ProductionRecipe.Station.RANGE) continue;
            int burnt = RangeYield.burntCount(food, id -> id, name -> name.equals("Burnt fish") ? -1 : 0);
            if (food == COOK_SHRIMPS) assert burnt == 7954;
            else if (food == COOK_LOBSTER) assert burnt == 381;
            else if (food == COOK_SWORDFISH) assert burnt == 375;
            else if (food.name().startsWith("BAKE_")) assert burnt > 0;
            else assert burnt == -1;
            mapped++;
        }
        assert mapped == 16;
        RangeYield model = new RangeYield();
        double cold = RangeChance.success(COOK_SALMON, 35, true);
        model.observe(COOK_SALMON, 35, 36, 20, 15, 5);
        model.observe(COOK_SALMON, 35, 35, 20, 16, 5);
        assert model.samples(COOK_SALMON, 35) == 0;
        model.observe(COOK_SALMON, 35, 35, 19, 14, 5);
        assert model.estimate(COOK_SALMON, 35, true) == cold;
        model.observe(COOK_SALMON, 35, 35, 1, 1, 0);
        assert model.estimate(COOK_SALMON, 35, true) == 16.0 / 22;
        assert model.estimate(COOK_SALMON, 35, false) == 0;
        assert model.samples(COOK_SALMON, 36) == 0 && model.samples(BAKE_REDBERRY_PIE, 35) == 0;
        model.observe(BAKE_REDBERRY_PIE, 30, 30, 28, 28, 0);
        assert model.estimate(BAKE_REDBERRY_PIE, 30, true) == 29.0 / 30;
        assert model.estimate(BAKE_REDBERRY_PIE, 45, true) == 1;
        model.observe(COOK_SALMON, 36, 36, 20, 10, 10);
        assert model.estimate(COOK_SALMON, 35, true) == 16.0 / 22;
        assert model.estimate(COOK_SALMON, 36, true) == 0.5;
        assert model.samples(BAKE_REDBERRY_PIE, 30) == 28;
        model.clear();
        assert model.samples(COOK_SALMON, 35) == 0;
        assert model.samples(BAKE_REDBERRY_PIE, 30) == 0;
        System.out.println("Level-specific cooking samples, reconciliation and smoothing passed.");
    }
}
