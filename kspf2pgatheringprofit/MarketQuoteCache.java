package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import java.util.LinkedHashMap;
import java.util.Objects;
import java.util.function.IntFunction;
import java.util.function.LongSupplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** One session's shared market observations. Zero means no usable price. */
final class MarketQuoteCache
{
    private static final Logger LOG = LoggerFactory.getLogger(MarketQuoteCache.class);
    private static final long REFRESH_MS = 120_000L;
    private static final long MAX_AGE_MS = 600_000L;
    private static final long MAX_RETRY_MS = 900_000L;
    private static final int CAPACITY = 512;
    private static final Quote UNAVAILABLE = new Quote(0, 0);

    static final class Quote
    {
        private final int buy;
        private final int sell;

        Quote(int buy, int sell)
        {
            this.buy = buy;
            this.sell = sell;
        }

        public int buy() { return buy; }
        public int sell() { return sell; }

        @Override
        public boolean equals(Object obj)
        {
            if (this == obj) return true;
            if (!(obj instanceof Quote)) return false;
            Quote other = (Quote) obj;
            return buy == other.buy
                    && sell == other.sell;
        }

        @Override
        public int hashCode()
        {
            return Objects.hash(buy, sell);
        }

        int conservativeValue()
        {
            return Math.min(buy, sell);
        }
    }

    private static final class Observation
    {
        Quote quote;
        long observedAt;
        long nextRequestAt;
        int failures;

        Observation(long now) { nextRequestAt = now; }
    }

    private final LinkedHashMap<Integer, Observation> observations = new LinkedHashMap<>(64, 0.75f, true);
    private final IntFunction<Quote> fetch;
    private final LongSupplier clock;

    MarketQuoteCache(IntFunction<Quote> fetch, LongSupplier clock)
    {
        this.fetch = fetch;
        this.clock = clock;
    }

    void clear() { observations.clear(); }

    int cachedSell(int id)
    {
        Observation observed = observations.get(id);
        if (observed == null || observed.quote == null) return 0;
        long age = clock.getAsLong() - observed.observedAt;
        return age >= 0 && age <= MAX_AGE_MS ? observed.quote.sell() : 0;
    }

    Quote quote(int id)
    {
        if (id <= 0) return UNAVAILABLE;
        long requestedAt = clock.getAsLong();
        long now = requestedAt;
        Observation observation = observations.computeIfAbsent(id, ignored -> new Observation(requestedAt));
        if (observations.size() > CAPACITY) observations.remove(observations.keySet().iterator().next());

        if (now >= observation.nextRequestAt)
        {
            observation.nextRequestAt = now + REFRESH_MS;
            Quote latest = null;
            try
            {
                latest = fetch.apply(id);
            }
            catch (RuntimeException error)
            {
                LOG.debug("KSP F2P market lookup failed for item {}", id, error);
            }
            long finished = clock.getAsLong();
            if (latest != null && latest.buy() > 0 && latest.sell() > 0)
            {
                observation.quote = latest;
                observation.observedAt = finished;
                observation.nextRequestAt = finished + REFRESH_MS;
                observation.failures = 0;
            }
            else
            {
                observation.failures = Math.min(5, observation.failures + 1);
                long retry = Math.min(MAX_RETRY_MS, REFRESH_MS << (observation.failures - 1));
                observation.nextRequestAt = finished + retry;
            }
            now = finished;
        }

        return observation.quote != null && now >= observation.observedAt && now - observation.observedAt <= MAX_AGE_MS
                ? observation.quote : UNAVAILABLE;
    }
}
