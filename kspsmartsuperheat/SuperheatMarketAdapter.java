package net.runelite.client.plugins.microbot.kspsmartsuperheat;

import lombok.extern.slf4j.Slf4j;
import net.runelite.client.plugins.microbot.kspsupport.KspGePrices;

/**
 * Smart Superheat-only adapter around the shared market feed.
 *
 * KspGePrices.Quote stores (buy = high, sell = low) and Quote.fresh()
 * requires buy >= sell. Some HAR-derived feeds emit the spread in
 * (low, high) order or with millisecond timestamps; this adapter
 * normalizes those for Smart Superheat without touching the shared
 * KspGePrices contract used by other plugins.
 */
@Slf4j
final class SuperheatMarketAdapter
{
    private static final boolean LOG_ONCE = true;
    private volatile boolean logged;

    KspGePrices.Quote quote(int itemId, KspGePrices.PriceSource source)
    {
        KspGePrices.Quote raw = KspGePrices.marketQuote(itemId, source);
        KspGePrices.Quote normalized = normalize(raw);
        if (LOG_ONCE && !logged && raw != null)
        {
            logged = true;
            log.info("Smart Superheat market probe | item={} source={} rawBuy={} rawSell={} rawBuyTime={} rawSellTime={} normalizedBuy={} normalizedSell={}",
                    itemId, raw.source, raw.buy, raw.sell, raw.buyTime, raw.sellTime,
                    normalized == null ? "-" : normalized.buy,
                    normalized == null ? "-" : normalized.sell);
        }
        return normalized;
    }

    private static KspGePrices.Quote normalize(KspGePrices.Quote q)
    {
        if (q == null) return null;

        int high = q.buy;
        int low = q.sell;
        long highTime = q.buyTime;
        long lowTime = q.sellTime;

        // Field order: Quote expects buy=high >= sell=low.
        if (high < low)
        {
            int tmp = high; high = low; low = tmp;
            long t = highTime; highTime = lowTime; lowTime = t;
        }

        // Timestamp scale: Quote.fresh() compares against seconds.
        long nowSeconds = System.currentTimeMillis() / 1000L;
        if (highTime > nowSeconds * 10L) highTime /= 1000L;
        if (lowTime > nowSeconds * 10L) lowTime /= 1000L;

        // Missing timestamps: fall back to now so fresh() can still pass.
        if (highTime <= 0L) highTime = nowSeconds;
        if (lowTime <= 0L) lowTime = nowSeconds;

        if (high == q.buy && low == q.sell && highTime == q.buyTime && lowTime == q.sellTime)
            return q; // already normalized
        return new KspGePrices.Quote(high, low, highTime, lowTime, q.source);
    }
}