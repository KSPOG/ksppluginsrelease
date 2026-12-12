package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import com.google.gson.JsonParser;
import java.util.List;

public final class MarketIntelligenceTest {
    private static final long NOW = 1800000000L;

    private static void feed() {
        long[] now = {NOW + 15};
        int[] low = {100};
        var parser = new JsonParser();
        try (var market = new StandaloneFlipperMarket(path -> {
            if (path.equals("mapping"))
                return parser.parse("[{id:42,name:'Example',limit:100,members:true}]");
            if (path.equals("latest"))
                return parser.parse("{data:{42:{low:100,high:150,highTime:" + now[0]
                        + ",lowTime:" + now[0] + "}}}");
            boolean fast = path.equals("5m");
            long stamp = StandaloneFlipperMarket.completedStart(now[0], fast ? 300 : 3600);
            return parser.parse("{timestamp:" + stamp + ",data:{42:{avgLowPrice:"
                    + (fast ? low[0] : 100) + ",avgHighPrice:150,lowPriceVolume:1000,highPriceVolume:900}}}");
        }, () -> now[0] * 1000)) {
            market.refresh();
            var first = market.quote(42);
            assert first.history.samples == 1 && first.history.stability == -1;
            market.refresh();
            assert market.quote(42).history.samples == 1;
            now[0] += 300;
            market.refresh();
            now[0] += 300;
            low[0] = 105;
            market.refresh();
            var latest = market.quote(42);
            assert first.history.samples == 1 && latest.history.samples == 3;
            assert latest.history.trend == MarketAnalysis.Trend.RISING;
            assert latest.history.stability == 42 * 100 / 47;
            assert latest.history.typicalFlow == 900;
            assert latest.confidence > first.confidence;
            var policy = new AdaptivePolicy(new StandaloneFlipperConfig() {}, SlotBook.EMPTY,
                    500000, new Ranking(List.of()));
            assert policy.rules(latest).volume == 1000;
            assert policy.rules(first).volume == 500;
            var entry = new MarketScan.Entry(latest, new MarketAnalysis.Prices(100, 150),
                    10, 100, 470, 1000);
            assert entry.minutes() == 27 && entry.row().length == 15;
            assert entry.row()[12].equals(latest.history.stability);
            assert History.readOnly("Stability %", "Est. minutes").getColumnClass(0) == Integer.class;
            assert History.readOnly("Est. minutes").getColumnClass(0) == Long.class;
        }
    }

    public static void main(String[] args) {
        feed();
        PriceHistory history = PriceHistory.EMPTY;
        for (int i = 15; i >= 1; i--)
            history = history.update(NOW - (i - 1) * 300, NOW - i * 300, 100 + i, 150 + i, 100);
        assert history.samples == 12 && history.trend == MarketAnalysis.Trend.FALLING;
        assert history.weak() && history.stability > 90;
        assert history.update(NOW, NOW - 600, 1, 10000, 50) == history;
        assert history.update(NOW, NOW, 1, 10000, 50) == history;
        assert history.update(NOW, NOW - 300, 1, 10000, 0) == history;
        assert history.update(NOW + 1000, 0, 0, 0, 0).samples == 0;
        var unstable = history.update(NOW, NOW - 300, 149, 150, 100);
        assert unstable.stability == 0 && unstable.weak() && unstable.samples == 12;
        var degraded = MarketAnalysis.fiveMinuteOnly(100, 150, 100, 150, 4000, 4000);
        assert history.confidence(0, degraded) <= 50;
        assert history.confidence(0, degraded) > unstable.confidence(100, degraded);
        System.out.println("Validated intervals, history bounds, confidence, liquidity and duration passed");
    }
}
