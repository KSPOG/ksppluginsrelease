package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import static net.runelite.client.plugins.microbot.kspf2pgatheringprofit.ProcessingProfitMethod.*;

public final class RangeChanceTest
{
    public static void main(String[] args)
    {
        int supported = 0;
        for (ProcessingProfitMethod method : values())
        {
            if (method.productionType != ProductionType.COOKING) continue;
            double prior = 0;
            for (int level = 1; level <= 99; level++)
            {
                double chance = RangeChance.success(method, level, true);
                check(chance >= prior && chance <= 1);
                check(level >= method.level || chance == 0);
                check(RangeChance.success(method, level, false) == (level >= method.minimumSelectionLevel ? 1 : 0));
                prior = chance;
            }
            if (RangeChance.success(method, method.level, true) > 0) supported++;
        }
        check(supported == 16);
        // Ordinary range thresholds, independent of the recipe definitions.
        // https://oldschool.runescape.wiki/w/Cooking/Burn_level (ordinary range)
        threshold(34, COOK_SHRIMPS, COOK_ANCHOVIES);
        threshold(38, BAKE_BREAD, COOK_SARDINE);
        threshold(41, COOK_HERRING);
        threshold(45, BAKE_REDBERRY_PIE);
        threshold(49, COOK_TROUT);
        threshold(54, COOK_PIKE, BAKE_MEAT_PIE);
        threshold(58, COOK_SALMON);
        threshold(63, COOK_TUNA, BAKE_APPLE_PIE);
        threshold(68, BAKE_PLAIN_PIZZA);
        threshold(74, BAKE_CAKE, COOK_LOBSTER);
        threshold(80, COOK_SWORDFISH);
        for (ProcessingProfitMethod food : new ProcessingProfitMethod[]{COOK_SALMON, BAKE_REDBERRY_PIE})
        {
            for (int level = food.level; level < food.minimumSelectionLevel; level++)
            {
                check(RangeChance.estimated(food, level));
                check(!RangeChance.eligible(food, level, false, false));
                check(!RangeChance.eligible(food, level, false, true));
                check(!RangeChance.eligible(food, level, true, false));
                check(RangeChance.eligible(food, level, true, true));
                check(RangeChance.success(food, level, true) < 1);
            }
            check(!RangeChance.estimated(food, food.minimumSelectionLevel));
            check(RangeChance.success(food, food.minimumSelectionLevel, false) == 1);
        }
        check(RangeChance.success(BAKE_PLAIN_PIZZA, 35, true) == 154 / 256.0);
        check(RangeChance.success(COOK_LOBSTER, 40, true) == 156 / 256.0);
        check(RangeChance.success(BAKE_BREAD, 1, true) == 119 / 256.0);
        check(RangeChance.success(COOK_SWORDFISH, 45, true) == 157 / 256.0);
        check(RangeChance.success(COOK_SWORDFISH, 46, true) == 160 / 256.0);
        check(RangeChance.success(COOK_SWORDFISH, 80, true) == 1);
        check(!RangeChance.eligible(COOK_SALMON, 57, false, true));
        check(!RangeChance.eligible(BAKE_REDBERRY_PIE, 44, true, false));
        check(RangeChance.eligible(COOK_SALMON, 58, false, false));
        check(RangeChance.eligible(BAKE_REDBERRY_PIE, 10, true, true));
        check(RangeChance.success(COOK_SALMON, 57, true) == 251 / 256.0);
        check(RangeChance.success(BAKE_REDBERRY_PIE, 10, true) == 52 / 256.0);
        check(RangeChance.success(IRON_BAR, 15, true) == 0.5);
        var recipe = BAKE_BREAD.recipe;
        check(recipe.estimatedProfitPerHour(id -> 60, 100, 0.5).orElseThrow() == -11000);
        check(recipe.estimatedXpPerHour(0.5) == 20000);
        check(recipe.estimatedProfitPerHour(id -> 1, 100, Double.NaN).isEmpty());
        System.out.println("Range level boundaries, burn-adjusted XP and signed margins passed.");
    }

    private static void threshold(int level, ProcessingProfitMethod... foods)
    {
        for (ProcessingProfitMethod food : foods)
        {
            check(food.minimumSelectionLevel == level);
            check(RangeChance.success(food, level - 1, true) < 1);
            check(RangeChance.success(food, level, true) == 1);
        }
    }

    private static void check(boolean valid)
    {
        if (!valid) throw new AssertionError();
    }
}
