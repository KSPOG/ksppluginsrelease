package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

/** Session measurements for the two early recipes without a verified range chart. */
final class RangeYield
{
    private static final class Sample
    {
        long attempts, cooked;
    }

    private final Map<ProcessingProfitMethod, Map<Integer, Sample>> byFood =
            new EnumMap<>(ProcessingProfitMethod.class);

    static int burntCount(ProcessingProfitMethod method, java.util.function.IntUnaryOperator quantity,
                          java.util.function.ToIntFunction<String> named)
    {
        int baked = BakedFood.burntId(method.firstId);
        if (baked != 0) return quantity.applyAsInt(baked);
        switch (method)
        {
            case COOK_SHRIMPS: return quantity.applyAsInt(net.runelite.api.ItemID.BURNT_SHRIMP);
            case COOK_LOBSTER: return quantity.applyAsInt(net.runelite.api.ItemID.BURNT_LOBSTER);
            case COOK_SWORDFISH: return quantity.applyAsInt(net.runelite.api.ItemID.BURNT_SWORDFISH);
            default: return named.applyAsInt("Burnt fish");
        }
    }

    void clear()
    {
        byFood.clear();
    }

    void observe(ProcessingProfitMethod method, int startLevel, int endLevel, int used, int made, int burnt)
    {
        if (startLevel != endLevel || startLevel < method.level || !RangeChance.estimated(method, startLevel)
                || used < 1 || used > 28 || made < 0 || made > used || burnt != used - made) return;
        Sample sample = byFood.computeIfAbsent(method, key -> new HashMap<>())
                .computeIfAbsent(startLevel, key -> new Sample());
        sample.attempts += used;
        sample.cooked += made;
    }

    private Sample lookup(ProcessingProfitMethod method, int current)
    {
        Map<Integer, Sample> levels = byFood.get(method);
        return levels == null ? null : levels.get(current);
    }

    long samples(ProcessingProfitMethod method, int current)
    {
        Sample sample = lookup(method, current);
        return sample == null ? 0 : sample.attempts;
    }

    double estimate(ProcessingProfitMethod method, int current, boolean early)
    {
        Sample sample = lookup(method, current);
        if (!early || sample == null || sample.attempts < 20) return RangeChance.success(method, current, early);
        // Laplace smoothing prevents a short perfect run from implying zero burns.
        return (sample.cooked + 1.0) / (sample.attempts + 2.0);
    }
}
