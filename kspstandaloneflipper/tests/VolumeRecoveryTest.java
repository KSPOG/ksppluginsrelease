package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;

public final class VolumeRecoveryTest {
    private static final long NOW = 1797077692L;
    private static final String DATA =
            "{42:{highPriceVolume:1000,lowPriceVolume:500,avgHighPrice:150,avgLowPrice:100}}";

    private static void rejected(String raw) {
        JsonObject root = new JsonParser().parse(raw).getAsJsonObject();
        try {
            StandaloneFlipperMarket.bucket(root, NOW, 3600);
            throw new AssertionError("Rejected timestamp expected");
        } catch (IllegalArgumentException ex) {
            assert ex.getMessage().contains("expected=1797073200");
            assert ex.getMessage().contains("received=") && ex.getMessage().contains("ageSeconds=");
        }
    }

    private static final class Feed implements StandaloneFlipperMarket.Source {
        int retries;
        String fault = "stale";
        boolean brokenHour, wrongRetry;

        @Override
        public com.google.gson.JsonElement fetch(String path) throws IOException {
            long now = System.currentTimeMillis() / 1000;
            JsonParser parser = new JsonParser();
            if ("mapping".equals(path))
                return parser.parse("[{id:42,name:'Example',limit:100,members:false}]");
            if ("latest".equals(path))
                return parser.parse(
                        "{data:{42:{low:100,high:150,highTime:"
                                + now
                                + ",lowTime:"
                                + (now - 901)
                                + "}}}");
            long stamp = now;
            if ("1h".equals(path)) stamp = now - 8092;
            else if (path.startsWith("1h?timestamp=")) {
                retries++;
                stamp = Long.parseLong(path.split("=")[1]);
                assert stamp % 3600 == 0 && now - stamp >= 3600 && now - stamp <= 7200;
                if (brokenHour) throw new IOException("No hourly data");
                if (wrongRetry) stamp++;
            } else {
                assert "5m".equals(path);
                switch (fault) {
                    case "stale":
                        stamp -= 1000;
                        break;
                    case "future":
                        stamp += 3600;
                        break;
                    case "missing":
                        return parser.parse("{data:" + DATA + "}");
                    case "malformed":
                        return parser.parse("{timestamp:" + now + ",data:{42:false}}");
                    case "offline":
                        throw new IOException("5m unavailable");
                    default:
                        break;
                }
            }
            return parser.parse("{timestamp:" + stamp + ",data:" + DATA + "}");
        }
    }

    public static void main(String[] args) {
        assert StandaloneFlipperMarket.completedStart(NOW, 3600) == 1797073200L;
        assert StandaloneFlipperMarket.completedStart(1797076800L, 3600) == 1797073200L;
        rejected("{data:{}}");
        for (String value :
                new String[] {
                    "null", "0", "1797069600", "1797077693", "1.25", "1797073200000", "'bad'"
                }) rejected("{timestamp:" + value + ",data:{}}");
        Feed feed = new Feed();
        try (StandaloneFlipperMarket market = new StandaloneFlipperMarket(feed)) {
            for (String fault :
                    new String[] {"stale", "future", "missing", "malformed", "offline", "ok"}) {
                feed.fault = fault;
                market.refresh();
                assert market.quotes().size() == 1;
                StandaloneFlipperMarket.Quote q = market.quotes().iterator().next();
                assert q.volume == 500 && q.hourMargin == 47;
                assert q.analysis.liquidity == 500 && !q.analysis.blocked(10);
                assert q.analysis.trend == MarketAnalysis.Trend.FLAT;
                assert !StandaloneFlipperStrategy.fresh(
                        q.lowTime, System.currentTimeMillis() / 1000, 900);
                if (fault.equals("ok"))
                    assert q.fastMargin == 47 && market.status().equals("Ready");
                else {
                    assert q.fastMargin == Long.MIN_VALUE && q.deviation == Integer.MAX_VALUE;
                    assert !StandaloneFlipperStrategy.eligible(false, false, q.deviation, 10);
                }
            }
            assert feed.retries >= 1 && feed.retries <= 2;
        }
        for (boolean offline : new boolean[] {true, false}) {
            feed.brokenHour = offline;
            feed.wrongRetry = !offline;
            try (StandaloneFlipperMarket market = new StandaloneFlipperMarket(feed)) {
                market.refresh();
                assert market.quotes().isEmpty();
            }
        }
        System.out.println("Hourly retry, optional 5m isolation, liquidity and freshness passed");
    }
}
