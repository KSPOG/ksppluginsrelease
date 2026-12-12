package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.util.List;

public final class PublicationDelayTest {
    private static final long LATE = 1797076800L;
    private static final long EXPECTED = 1797080400L;
    private static final long NOW = LATE + 7631;

    private static final class Feed implements StandaloneFlipperMarket.Source {
        long now = NOW, hour = LATE, retry, offset, lowAge, highAge;
        int retries, lowCount = 3000, highCount = 2000, lowAverage = 100;
        boolean missing;
        StandaloneFlipperMarket open() {
            return new StandaloneFlipperMarket(this, () -> now * 1000);
        }

        public JsonElement fetch(String path) throws IOException {
            JsonParser json = new JsonParser();
            if (path.equals("mapping"))
                return json.parse("[{id:42,name:'Example',limit:100,members:false}]");
            if (path.equals("latest"))
                return json.parse("{data:{42:{low:100,high:150,lowTime:" + (now - lowAge)
                        + ",highTime:" + (now - highAge) + "}}}");
            if (path.equals("5m")) {
                if (missing) throw new IOException("Missing recent interval");
                long stamp = StandaloneFlipperMarket.completedStart(now, 300) + offset;
                return json.parse("{timestamp:" + stamp + ",data:{42:{avgLowPrice:" + lowAverage
                        + ",avgHighPrice:150,lowPriceVolume:" + lowCount
                        + ",highPriceVolume:" + highCount + "}}}");
            }
            long stamp = hour;
            if (!path.equals("1h")) {
                assert path.equals("1h?timestamp=" + EXPECTED) : path;
                retries++;
                stamp = retry;
            }
            if (stamp == 0) throw new IOException("Hourly report pending");
            return json.parse("{timestamp:" + stamp
                    + ",data:{42:{avgLowPrice:100,avgHighPrice:150,lowPriceVolume:10000,highPriceVolume:9000}}}");
        }
    }

    private static void grace() {
        Feed f = new Feed();
        f.missing = true;
        try (StandaloneFlipperMarket market = f.open()) {
            market.refresh();
            assert f.retries == 1 && market.status().contains("delayed");
            assert market.quote(42).volume == 9000;
            f.hour = 0;
            f.now = LATE + 7800;
            market.refresh();
            assert market.quote(42) != null;
            f.now++;
            assert market.quotes().isEmpty();
            market.refresh();
            assert market.quotes().isEmpty();
            f.retry = EXPECTED;
            market.refresh();
            assert market.status().equals("Ready - 1h only");
            assert market.quote(42).hourMargin == 47;
        }
        f = new Feed();
        f.retry = EXPECTED;
        try (StandaloneFlipperMarket market = f.open()) {
            market.refresh();
            market.refresh();
            assert f.retries == 1 && market.status().equals("Ready");
        }
    }

    private static void degraded() {
        Feed f = new Feed();
        f.hour = 0;
        f.retry = EXPECTED + 1;
        try (StandaloneFlipperMarket market = f.open()) {
            market.refresh();
            StandaloneFlipperMarket.Quote q = market.quote(42);
            assert market.status().contains("Degraded") && q.analysis.fiveMinuteOnly;
            assert q.volume == 0 && q.hourMargin == Long.MIN_VALUE;
            assert q.analysis.liquidity == 2000 && q.fastMargin == 47;
            assert q.analysis.trend == MarketAnalysis.Trend.UNKNOWN;
            for (StandaloneFlipperConfig config : List.of(
                    new StandaloneFlipperConfig() {},
                    new StandaloneFlipperConfig() {
                        public boolean automatic() { return false; }
                        public int volatility() { return 0; }
                        public int minVolume() { return 0; }
                    })) {
                AdaptivePolicy p = new AdaptivePolicy(config, SlotBook.EMPTY, 500000,
                        new Ranking(List.of()));
                AdaptivePolicy.Rules r = p.rules(q);
                assert r.age <= 120 && r.volume >= 1000 && r.roi >= 200;
                assert r.quantity <= 10 && r.deviation == 5 && r.crash <= 5;
                assert r.pricing == StandaloneFlipperConfig.Pricing.CONSERVATIVE;
                assert r.allocation <= p.cash / 2;
            }
            f.now += 121;
            assert !market.current(q) && market.quotes().isEmpty();
            f.hour = EXPECTED;
            market.refresh();
            assert !market.quote(42).analysis.fiveMinuteOnly;
            assert market.status().equals("Ready");
        }
        f = new Feed();
        f.hour = 0;
        f.now = LATE + 7799;
        try (StandaloneFlipperMarket market = f.open()) {
            market.refresh();
            assert market.quote(42) != null;
            f.now++;
            assert market.quotes().isEmpty();
        }
    }

    private static void invalid() {
        for (int i = 0; i < 9; i++) {
            Feed f = new Feed();
            f.hour = LATE + 1; // Misaligned timestamps get no extended grace.
            switch (i) {
                case 0: f.lowCount = 0; break;
                case 1: f.highCount = -1; break;
                case 2: f.offset = -300; break;
                case 3: f.offset = 300; break;
                case 4: f.lowAverage = 0; break;
                case 5: f.lowAge = 121; break;
                case 6: f.highAge = -1; break;
                case 7: f.offset = 1; break;
                default: f.missing = true;
            }
            try (StandaloneFlipperMarket market = f.open()) {
                market.refresh();
                assert market.quotes().isEmpty() : i;
            }
        }
    }

    public static void main(String[] args) {
        Feed f = new Feed();
        try (StandaloneFlipperMarket market = f.open()) {
            assert market.warningDue("refresh") && market.warningDue("5m");
            f.now += 299;
            assert !market.warningDue("refresh");
            f.now++;
            assert market.warningDue("refresh");
        }
        grace();
        degraded();
        invalid();
        System.out.println("Publication grace, pinned retry, verified 5m fallback and recovery passed");
    }
}
