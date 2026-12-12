package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import java.util.HashMap;
import java.util.Map;
import net.runelite.api.coords.WorldPoint;

/** Holds measurements only. Price and inventory estimates never enter the samples. */
final class PerformanceHistory
{
    private final Map<String, ProductionPace> rates = new HashMap<>();
    private final Map<ProcessingProfitMethod, Long> attempts = new java.util.EnumMap<>(ProcessingProfitMethod.class);
    private final Map<ProcessingProfitMethod, Long> successes = new java.util.EnumMap<>(ProcessingProfitMethod.class);

    static String site(GatheringMethod method, WorldPoint point)
    {
        return method.name() + "_" + point.getX() + "_" + point.getY() + "_" + point.getPlane();
    }

    synchronized void batch(ProcessingProfitMethod method, int count, int outputs)
    {
        attempts.merge(method, (long) count, Math::addExact);
        successes.merge(method, (long) outputs / method.outputQuantity, Math::addExact);
    }

    synchronized long attempts(ProcessingProfitMethod method) { return attempts.getOrDefault(method, 0L); }
    synchronized long successes(ProcessingProfitMethod method) { return successes.getOrDefault(method, 0L); }

    synchronized void observe(String key, int units, long duration, long now)
    {
        rates.computeIfAbsent(key, ignored -> new ProductionPace()).observe(units, duration, now);
    }

    synchronized double factor(String key, int baseline, long now)
    {
        ProductionPace rate = rates.get(key);
        return rate == null ? 1 : rate.factor(baseline, now);
    }

    synchronized ProductionPace.Summary summary(String key, long now)
    {
        ProductionPace rate = rates.get(key);
        return rate == null ? null : new ProductionPace.Summary(rate, now);
    }

    synchronized int observed(String key)
    {
        ProductionPace rate = rates.get(key);
        return rate == null ? 0 : rate.observed();
    }

    synchronized WorldPoint choose(GatheringMethod method, WorldPoint from, long now)
    {
        WorldPoint best = method.closest(from);
        double speed = factor(site(method, best), method.unitsHour, now);
        for (WorldPoint point : method.locations)
        {
            ProductionPace rate = rates.get(site(method, point));
            if (rate == null || !rate.ready(now)) continue;
            double candidate = rate.factor(method.unitsHour, now);
            if (candidate > speed)
            {
                best = point;
                speed = candidate;
            }
        }
        return best;
    }
}
