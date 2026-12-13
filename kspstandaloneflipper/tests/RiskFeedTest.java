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
        // Block the initial download so startup can be inspected deterministically.
        var entered = new java.util.concurrent.CountDownLatch(1);
        var release = new java.util.concurrent.CountDownLatch(1);
        StandaloneFlipperMarket.Source unavailable = path -> {
            entered.countDown();
            release.await();
            throw new java.io.IOException("Simulated unavailable market");
        };
        byte[] persisted = Files.readAllBytes(dir.resolve("risk-v1.bin"));
        try (var feed = new StandaloneFlipperMarket(unavailable, () -> time[0], new MarketTape(dir))) {
            try {
                feed.start();
                assert entered.await(5, java.util.concurrent.TimeUnit.SECONDS);
                assert feed.risk == RiskModel.PENDING;
                assert feed.quotes().isEmpty();
                assert feed.quote(42) == null;
                assert java.util.Arrays.equals(persisted, Files.readAllBytes(dir.resolve("risk-v1.bin")));
            } finally {
                release.countDown();
            }
        }
        // A failed initial refresh must not replace pending evidence or rewrite storage.
        try (var failed = new StandaloneFlipperMarket(path -> {
            throw new java.io.IOException("Simulated initial refresh failure");
        }, () -> time[0], new MarketTape(dir))) {
            failed.risk = RiskModel.PENDING;
            failed.refresh();
            assert failed.risk == RiskModel.PENDING;
            assert failed.quotes().isEmpty();
            assert java.util.Arrays.equals(persisted, Files.readAllBytes(dir.resolve("risk-v1.bin")));
        }
        // A fresh worker must restore the prior item restriction from disk.
        try (var restored = new StandaloneFlipperMarket(source, () -> time[0], new MarketTape(dir))) {
            restored.refresh();
            assert restored.risk != RiskModel.PENDING;
            assert restored.risk.percent(42) == 0;
            assert restored.quote(42).low == 850;
        }
    }
}
