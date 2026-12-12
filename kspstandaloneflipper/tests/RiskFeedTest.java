package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import com.google.gson.JsonParser;
import java.nio.file.Files;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ResearchSignalTest.NOW;

/** A real refresh pipeline with controlled Wiki responses and no dashboard or live GE. */
public final class RiskFeedTest {
    public static void main(String[] args) throws Exception {
        var dir = Files.createTempDirectory("risk-feed");
        long[] time = {NOW};
        int[] price = {1000};
        StandaloneFlipperMarket.Source source = path -> {
            var parser = new JsonParser();
            long now = time[0] / 1000;
            if ("mapping".equals(path)) return parser.parse("[{id:42,name:'Example',limit:5000,members:true}]");
            if ("latest".equals(path)) return parser.parse("{data:{42:{low:" + price[0]
                    + ",high:1100,highTime:" + now + ",lowTime:" + now + "}}}");
            int period = "1h".equals(path) ? 3600 : 300;
            return parser.parse("{timestamp:" + (now - now%period - period)
                    + ",data:{42:{highPriceVolume:6000,lowPriceVolume:6000,avgHighPrice:1100,avgLowPrice:1000}}}");
        };
        try (var feed = new StandaloneFlipperMarket(source, () -> time[0], new MarketTape(dir))) {
            feed.refresh();
            assert feed.risk.items.containsKey(42) && feed.risk.percent(42) == 100;
            time[0] += 60000;
            price[0] = 850;
            feed.refresh();
            assert feed.risk.percent(42) == 0 && feed.quote(42).low == 850;
            assert feed.automated.snapshot.profiles.get(42).samples == 2;
            assert feed.risk.items.get(42).reason.equals("Crash");
        }
    }
}
