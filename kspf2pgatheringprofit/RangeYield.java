package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

/** Session measurements for the two early recipes without a verified range chart. */
final class RangeYield
{
    private ProcessingProfitMethod food;
    private int level;
    private long attempts, cooked;

    void clear()
    {
        food = null;
        attempts = cooked = 0;
    }

    void observe(ProcessingProfitMethod method, int startLevel, int endLevel, int used, int made, int burnt)
    {
        if (startLevel != endLevel || startLevel < method.level || !RangeChance.estimated(method, startLevel)
                || used < 1 || used > 28 || made < 0 || made > used || burnt != used - made) return;
        if (food != method || level != startLevel)
        {
            clear();
            food = method;
            level = startLevel;
        }
        attempts += used;
        cooked += made;
    }

    long samples(ProcessingProfitMethod method, int current)
    {
        return food == method && level == current ? attempts : 0;
    }

    double estimate(ProcessingProfitMethod method, int current, boolean early)
    {
        double baseline = RangeChance.success(method, current, early);
        if (!early || samples(method, current) < 20) return baseline;
        // Laplace smoothing prevents a short perfect run from implying zero burns.
        return (cooked + 1.0) / (attempts + 2.0);
    }
}
