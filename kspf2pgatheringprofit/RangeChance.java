package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

/** Ordinary range projections. Two explicitly selected stock-only recipes use threshold estimates. */
final class RangeChance
{
    private RangeChance() {}

    static boolean estimated(ProcessingProfitMethod method, int level)
    {
        return level < method.minimumSelectionLevel && (method == ProcessingProfitMethod.COOK_SALMON
                || method == ProcessingProfitMethod.BAKE_REDBERRY_PIE);
    }

    static boolean eligible(ProcessingProfitMethod method, int level, boolean manual, boolean stockOnly)
    {
        return !estimated(method, level) || (manual && stockOnly);
    }

    static double success(ProcessingProfitMethod method, int level, boolean allowBurns)
    {
        if (level < method.level) return 0;
        if (level >= method.minimumSelectionLevel) return method.recipe.successProbability();
        if (!allowBurns) return 0;
        switch (method)
        {
            case COOK_SHRIMPS:
            case COOK_ANCHOVIES: return interpolate(level, 129, 513);
            case COOK_SARDINE:
            case BAKE_BREAD: return interpolate(level, 119, 493);
            case COOK_HERRING: return interpolate(level, 109, 473);
            case COOK_TROUT: return interpolate(level, 89, 432);
            case COOK_PIKE:
            case BAKE_MEAT_PIE: return interpolate(level, 79, 413);
            case COOK_TUNA:
            case BAKE_APPLE_PIE: return interpolate(level, 59, 373);
            case BAKE_PLAIN_PIZZA: return interpolate(level, 49, 353);
            case COOK_LOBSTER:
            case BAKE_CAKE: return interpolate(level, 39, 333);
            case COOK_SWORDFISH: return interpolate(level, 31, 311);
            case COOK_SALMON:
            case BAKE_REDBERRY_PIE:
                // Planning proxy only. Interpolate from zero at level one to the
                // no-burn threshold, rounding down to a whole roll.
                return ((level - 1) * 256 / (method.minimumSelectionLevel - 1)) / 256.0;
            default: return 0;
        }
    }

    private static double interpolate(int level, int low, int high)
    {
        int rolls = low + ((level - 1) * (high - low) + 49) / 98;
        // Interpolation rounds to 256 one level early for four foods.
        // Only the explicit no-burn check above can promise 100% success.
        return Math.min(255, rolls) / 256.0;
    }
}
