package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

/** Recent observations for one recipe or gathering site. */
final class ProductionPace
{
    private int samples;
    private double average;
    private long lastSample;
    private long totalUnits, totalMillis;

    static final class Summary
    {
        final int recent, historical, samples, weight;
        final long age;

        Summary(ProductionPace pace, long now)
        {
            recent = pace.observed();
            historical = pace.totalMillis == 0 ? 0 : (int) Math.round(3600000.0 * pace.totalUnits / pace.totalMillis);
            samples = pace.samples;
            weight = (int) Math.round(100 * pace.confidence(now));
            age = now < pace.lastSample ? -1 : now - pace.lastSample;
        }
    }

    void observe(int attempts, long elapsed, long now)
    {
        if (attempts <= 0 || attempts > 28 || elapsed < 5_000 || elapsed > 900_000) return;
        totalUnits = Math.addExact(totalUnits, attempts);
        totalMillis = Math.addExact(totalMillis, elapsed);
        double rate = attempts * 3_600_000.0 / elapsed;
        if (samples == 0 || now < lastSample || now - lastSample > 3_600_000L)
        {
            samples = 1;
            average = rate;
        }
        else
        {
            samples++;
            average += 0.25 * (rate - average);
        }
        lastSample = now;
    }

    int observed() { return (int) Math.round(average); }

    boolean ready(long now)
    {
        return samples >= 3 && now >= lastSample && now - lastSample <= 3_600_000L;
    }

    private double confidence(long now)
    {
        return ready(now) ? Math.min(1, samples / 10.0) : 0;
    }

    double factor(int baseline, long now)
    {
        if (baseline <= 0 || !ready(now)) return 1;
        double confidence = confidence(now);
        return 1 + confidence * (Math.min(1, average / baseline) - 1);
    }
}
