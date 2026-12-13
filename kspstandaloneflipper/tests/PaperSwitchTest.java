package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.nio.file.Files;
import com.google.gson.JsonParser;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ResearchSignalTest.NOW;

public final class PaperSwitchTest {
    public static void main(String[] args) throws Exception {
        var dir = Files.createTempDirectory("wallet-switch");
        var legacy = ResearchSignalTest.history(12, true);
        String legacyJson = new com.google.gson.Gson().toJson(legacy);
        assert !legacyJson.contains("observed");
        var restoredProfile = new com.google.gson.Gson().fromJson(legacyJson, AutoResearch.Profile.class);
        restoredProfile.check(NOW);
        assert restoredProfile.lastObservation() == legacy.wallet.last;
        var journal = new StandaloneFlipperJournal(dir, "Player");
        var account = new Research();
        account.restore(journal);
        account.inventory(450762, 3);
        account.startPaper(42, 100000);
        long[] time = {NOW};
        var c = new IntelligenceTest.Settings();
        StandaloneFlipperMarket.Source source = path -> {
            var json = new JsonParser();
            long now = time[0] / 1000;
            if ("mapping".equals(path)) return json.parse("[{id:42,name:'Item',limit:100,members:false}]");
            if ("latest".equals(path)) return json.parse("{data:{42:{low:100,high:150,highTime:"
                    + now + ",lowTime:" + now + "}}}");
            int bucket = "1h".equals(path) ? 3600 : 300;
            return json.parse("{timestamp:" + (now - now%bucket - bucket)
                    + ",data:{42:{highPriceVolume:6000,lowPriceVolume:6000,avgHighPrice:150,avgLowPrice:100}}}");
        };
        try (var feed = new StandaloneFlipperMarket(source, () -> time[0], new MarketTape(dir))) {
            feed.paperEnabled = c::automaticPaperTrading;
            feed.bindPaper(account, false);
            for (int i = 0; i < 3; i++) {
                feed.refresh();
                time[0] += 60000;
            }
            var p = feed.automated.snapshot.profiles.get(42);
            assert p.samples == 3 && p.wallet.last == 0 && p.wallet.requested == 0;
            assert account.automaticSnapshot().profiles.isEmpty();
            assert account.paper().contains("BALANCED   1 closed");
            c.mask = 1;
            feed.refresh();
            assert account.automaticSnapshot().profiles.get(42).wallet.requested == 100;
            var previous = account.automaticSnapshot();
            c.mask = 0;
            time[0] += 60000;
            feed.refresh();
            assert account.automaticSnapshot() == previous;
            p = feed.automated.snapshot.profiles.get(42);
            assert p.samples == 5 && p.wallet.held == 0 && p.wallet.requested == 100;
            p.check(time[0]);
        }
        var restored = new Research();
        restored.restore(journal);
        restored.inventory(450762, 3);
        try (var feed = new StandaloneFlipperMarket(source, () -> time[0], new MarketTape(dir))) {
            feed.bindPaper(restored, false);
            time[0] += 60000;
            feed.refresh();
            assert feed.automated.snapshot.profiles.get(42).samples == 6;
            assert restored.automaticSnapshot().profiles.get(42).wallet.held > 0;
        }
    }
}
