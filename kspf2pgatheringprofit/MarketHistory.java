package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import net.runelite.client.plugins.microbot.util.grandexchange.Rs2GrandExchange;
import net.runelite.client.plugins.microbot.util.grandexchange.models.TimeSeriesDataPoint;
import net.runelite.client.plugins.microbot.util.grandexchange.models.TimeSeriesInterval;

/** Optional historical output screening. The script thread owns the queue and cache. */
final class MarketHistory
{
    static final class Summary
    {
        final long latest;
        final double mean, deviation, trend, inputCeiling;
        final int hourlyVolume, hourlyBuyVolume;

        Summary(long latest, double mean, double deviation, double trend, int hourlyVolume, int hourlyBuyVolume, double inputCeiling)
        {
            this.latest = latest;
            this.mean = mean;
            this.inputCeiling = inputCeiling;
            this.deviation = deviation;
            this.trend = trend;
            this.hourlyVolume = hourlyVolume;
            this.hourlyBuyVolume = hourlyBuyVolume;
        }

        boolean fresh(long now) { return latest <= now && now - latest <= 7200; }

        int conservativePrice(int current)
        {
            return Math.max(0, Math.min(current, (int) Math.floor(mean - deviation)));
        }

        int conservativeInput(int current)
        {
            if (current <= 0 || hourlyBuyVolume <= 0 || inputCeiling > Integer.MAX_VALUE) return 0;
            return Math.max(current, (int) Math.ceil(inputCeiling));
        }

        long marketSeconds(long quantity, boolean buying)
        {
            if (quantity <= 0) return 0;
            int volume = buying ? hourlyBuyVolume : hourlyVolume;
            return volume <= 0 ? -1 : (long) Math.ceil(3600.0 * quantity / volume);
        }

        double capacity(double expectedOutputs)
        {
            return expectedOutputs > 0 ? Math.min(1, hourlyVolume / expectedOutputs) : 0;
        }
    }

    static Summary summarize(List<TimeSeriesDataPoint> data, long now)
    {
        TreeMap<Long, TimeSeriesDataPoint> samples = new TreeMap<>();
        for (TimeSeriesDataPoint point : data)
        {
            if (point.timestamp <= now && point.timestamp > now - 86400 && point.lowPrice > 0
                    && point.highPrice > 0 && point.lowPriceVolume >= 0 && point.highPriceVolume >= 0)
                samples.put(point.timestamp, point);
        }
        if (samples.size() < 3 || now - samples.lastKey() > 7200) return null;
        double mean = 0, variance = 0, highMean = 0, highVariance = 0;
        long volume = 0, buyVolume = 0;
        int count = 0;
        for (TimeSeriesDataPoint point : samples.values())
        {
            double delta = point.lowPrice - mean;
            mean += delta / ++count;
            variance += delta * (point.lowPrice - mean);
            double highDelta = point.highPrice - highMean;
            highMean += highDelta / count;
            highVariance += highDelta * (point.highPrice - highMean);
            volume += point.lowPriceVolume;
            buyVolume += point.highPriceVolume;
        }
        double trend = (double) samples.lastEntry().getValue().lowPrice / samples.firstEntry().getValue().lowPrice - 1;
        // Count gaps as zero volume rather than extrapolating from active hours.
        long hours = Math.max(count, 1 + (samples.lastKey() - samples.firstKey()) / 3600);
        return new Summary(samples.lastKey(), mean, Math.sqrt(variance / count), trend,
                (int) (volume / hours), (int) (buyVolume / hours), highMean + Math.sqrt(highVariance / count));
    }

    private final Map<Integer, Summary> history = new HashMap<>();
    private final Map<Integer, Long> retryAt = new HashMap<>();
    private final Deque<Integer> requests = new ArrayDeque<>();
    private CompletableFuture<Summary> pending;
    private int item;
    private long nextRequest;

    Summary lookup(int id)
    {
        long now = System.currentTimeMillis() / 1000;
        if (now >= retryAt.getOrDefault(id, 0L) && id != item && !requests.contains(id))
            requests.addLast(id);
        Summary sample = history.get(id);
        return sample != null && sample.fresh(now) ? sample : null;
    }

    void clear()
    {
        requests.clear();
        history.clear();
        retryAt.clear();
        if (pending != null) pending.cancel(false);
        pending = null;
        item = 0;
        nextRequest = 0;
    }

    void poll(boolean enabled)
    {
        if (!enabled)
        {
            if (pending != null || !requests.isEmpty() || !retryAt.isEmpty()) clear();
            return;
        }
        long now = System.currentTimeMillis() / 1000;
        if (pending != null)
        {
            if (!pending.isDone()) return;
            Summary result = pending.getNow(null);
            if (result != null) history.put(item, result);
            retryAt.put(item, now + (result == null ? 300 : 1800));
            item = 0;
            pending = null;
        }
        if (requests.isEmpty() || now < nextRequest) return;
        int id = requests.removeFirst();
        item = id;
        nextRequest = now + 5;
        pending = CompletableFuture.supplyAsync(() ->
        {
            var series = Rs2GrandExchange.getTimeSeriesData(id, TimeSeriesInterval.ONE_HOUR);
            return series == null ? null : summarize(series.dataPoints, System.currentTimeMillis() / 1000);
        }).orTimeout(30, java.util.concurrent.TimeUnit.SECONDS).exceptionally(error -> null);
    }
}
