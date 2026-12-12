package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

/** Ordinary range only. Values reproduce the OSRS Wiki item charts on the 256-roll scale. */
final class RangeChance
{
    private RangeChance() {}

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
            default: return 0;
        }
    }

    private static double interpolate(int level, int low, int high)
    {
        int rolls = low + ((level - 1) * (high - low) + 49) / 98;
        return Math.min(256, rolls) / 256.0;
    }
}
