package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.util.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ResearchSignalTest.NOW;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperMarket.*;

public final class DelayedRecoveryTest {
    public static void main(String[] args) throws Exception {
        long[] time = {1797141600L + 8885};
        boolean[] ready = {false};
        int[] retries = {0};
        Source source = path -> {
            var json = new JsonParser();
            long now = time[0];
            if (path.equals("mapping")) return json.parse("[{id:42,name:'A',limit:500,members:false}]");
            if (path.equals("latest")) return json.parse("{data:{42:{low:100,high:150,highTime:"
                    + now + ",lowTime:" + now + "}}}");
            long stamp = 1797141600L;
            if (path.equals("5m")) stamp = completedStart(now, 300) - (ready[0] ? 0 : 300);
            if (path.startsWith("5m?")) {
                retries[0]++;
                stamp = completedStart(now, 300);
                assert path.equals("5m?timestamp=" + stamp);
            }
            if (ready[0] && path.startsWith("1h")) stamp = completedStart(now, 3600);
            return json.parse("{timestamp:" + stamp
                    + ",data:{42:{highPriceVolume:6000,lowPriceVolume:6000,avgHighPrice:150,avgLowPrice:100}}}");
        };
        try (var feed = new StandaloneFlipperMarket(source, () -> time[0]*1000, new MarketTape(Files.createTempDirectory("delay")))) {
            feed.refresh();
            assert retries[0] == 1 && feed.status().contains("hour delayed") : feed.status();
            assert feed.quote(42).analysis.fiveMinuteOnly && feed.quote(42).volume == 0;
            assert feed.risk == RiskModel.PENDING : feed.risk.status;
            assert feed.risk.forWorld(false).market.percent == 0;
            assert feed.risk.forWorld(true).market.percent == 0;
            time[0] += 121;
            assert feed.quote(42) == null;
            ready[0] = true;
            feed.refresh();
            assert !feed.quote(42).analysis.fiveMinuteOnly && feed.status().equals("Ready");
            assert feed.risk != RiskModel.PENDING && feed.risk != RiskModel.EMPTY;
            assert feed.risk.items.containsKey(42);
        }
        var normal = RiskModel.EMPTY.observe(RiskModelTest.batch(NOW, 0), NOW);
        var paused = new RiskModel(normal.items, new RiskModel.Gate(0, 0, NOW/1000), NOW/1000, "Paused");
        for (int i = 1; i <= 4; i++) {
            long now = NOW + i * 300000L, end = now / 1000;
            List<Quote> rows = new ArrayList<>();
            for (int id = 1; id <= 20; id++)
                rows.add(new Quote(id, "Item", false, 5000, 1000, 1100, 0, end, end, 0, 80, Long.MIN_VALUE,
                        MarketAnalysis.fiveMinuteOnly(1000,1100,1000,1100,2000,2000)));
            assert paused.fallback(rows, now, end-600) == paused;
            assert paused.fallback(rows, now+121000, end-300).market == paused.market;
            assert paused.fallback(rows.subList(1,20), now, end-300).market == paused.market;
            paused = paused.fallback(rows, now, end-300);
            assert paused.market.percent == (i >= 3 ? 25 : 0);
            assert paused.fallback(rows, now, end-300).market == paused.market;
            assert paused.memberGate.percent == 0;
        }
    }
}
