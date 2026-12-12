package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

public final class MarketQuoteCacheTest
{
    public static void main(String[] args)
    {
        AtomicInteger calls = new AtomicInteger();
        AtomicLong time = new AtomicLong();
        MarketQuoteCache cache = new MarketQuoteCache(id ->
        {
            int call = calls.incrementAndGet();
            if (call == 2) throw new IllegalStateException("simulated failure");
            if (call == 3 || call == 4) return new MarketQuoteCache.Quote(1, 0);
            return new MarketQuoteCache.Quote(120, 100);
        }, time::get);
        check(cache.quote(0).buy() == 0 && calls.get() == 0);
        check(cache.quote(1).buy() == 120);
        check(cache.cachedSell(1) == 100 && cache.cachedSell(2) == 0 && calls.get() == 1);
        check(cache.quote(1).sell() == 100 && calls.get() == 1);
        time.set(-1);
        check(cache.quote(1).sell() == 0);
        time.set(120_000);
        check(cache.quote(1).conservativeValue() == 100 && calls.get() == 2);
        time.set(239_999);
        check(cache.quote(1).sell() == 100 && calls.get() == 2);
        time.set(240_000);
        check(cache.quote(1).sell() == 100 && calls.get() == 3);
        time.set(480_000);
        check(cache.quote(1).sell() == 100 && calls.get() == 4);
        time.set(600_001);
        check(cache.cachedSell(1) == 0);
        check(cache.quote(1).sell() == 0 && calls.get() == 4);
        time.set(960_000);
        check(cache.quote(1).sell() == 100 && calls.get() == 5);
        cache.clear();
        check(cache.quote(1).sell() == 100 && calls.get() == 6);

        for (int id = 2; id <= 512; id++) check(cache.quote(id).sell() == 100);
        int before = calls.get();
        check(cache.quote(1).sell() == 100 && calls.get() == before);
        check(cache.quote(513).sell() == 100 && calls.get() == before + 1);
        check(cache.quote(1).sell() == 100 && calls.get() == before + 1);
        check(cache.quote(2).sell() == 100 && calls.get() == before + 2);
        System.out.println("Shared market quote cache tests passed.");
    }

    private static void check(boolean passed)
    {
        if (!passed) throw new AssertionError(StackWalker.getInstance().walk(
                frames -> frames.skip(1).findFirst().orElseThrow().toString()));
    }
}
