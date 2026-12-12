package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

/** Recent observations for one recipe or gathering site. */
final class ProductionPace
{
    private int samples;
    private double average;
    private long lastSample;

    void observe(int attempts, long elapsed, long now)
    {
        if (attempts <= 0 || attempts > 28 || elapsed < 5_000 || elapsed > 900_000) return;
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

    double factor(int baseline, long now)
    {
        if (baseline <= 0 || !ready(now)) return 1;
        double confidence = Math.min(1, samples / 10.0);
        return 1 + confidence * (Math.min(1, average / baseline) - 1);
    }
}
