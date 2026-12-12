package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import java.util.List;
import net.runelite.client.plugins.microbot.util.grandexchange.models.TimeSeriesDataPoint;

public final class MarketHistoryTest
{
    public static void main(String[] args)
    {
        long now = 100000;
        var a = new TimeSeriesDataPoint(now - 10800, 120, 110, 50, 100);
        var b = new TimeSeriesDataPoint(now - 3600, 110, 100, 50, 100);
        var c = new TimeSeriesDataPoint(now, 100, 90, 50, 100);
        var future = new TimeSeriesDataPoint(now + 1, 200, 190, 50, 100);
        var old = new TimeSeriesDataPoint(now - 86400, 500, 400, 50, 100);
        check(MarketHistory.summarize(List.of(a, b, b), now) == null);
        check(MarketHistory.summarize(List.of(a, b, c), now + 7201) == null);
        var result = MarketHistory.summarize(List.of(c, b, a, b, future, old), now);
        check(result != null && result.mean == 100 && result.trend < 0);
        check(result.hourlyVolume == 75 && result.capacity(150) == 0.5);
        check(result.marketSeconds(75, false) == 3600);
        check(result.marketSeconds(37, true) == 3600);
        check(result.marketSeconds(0, true) == 0);
        check(result.capacity(50) == 1 && result.capacity(0) == 0);
        check(result.conservativePrice(120) == 91 && result.conservativePrice(80) == 80);
        check(result.conservativeInput(80) == 119 && result.conservativeInput(150) == 150);
        check(result.conservativeInput(0) == 0);
        check(!result.fresh(now + 7201));
        System.out.println("Hourly market history, freshness, volume and volatility tests passed.");
    }

    private static void check(boolean valid)
    {
        if (!valid) throw new AssertionError();
    }
}
