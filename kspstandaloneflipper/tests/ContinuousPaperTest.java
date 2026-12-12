package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.util.List;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperJournal.Extra;

public final class ContinuousPaperTest {
    public static void main(String[] args) throws Exception {
        var dir = Files.createTempDirectory("continuous-paper");
        var journal = new StandaloneFlipperJournal(dir, "Player");
        var review = new Trade(558, "Mind rune", 10, 5, 6, 0);
        review.review(OrphanRecovery.MISSING);
        journal.save(review.snapshot());
        var other = new StandaloneFlipperJournal(dir, "Other");
        var research = new Research();
        research.restore(journal);
        research.startPaper(42, 100000);
        long[] time = {1800000000000L};
        StandaloneFlipperMarket.Source source = path -> {
            JsonParser parser = new JsonParser();
            long now = time[0] / 1000;
            if ("mapping".equals(path)) return parser.parse("[{id:42,name:'Item',limit:100,members:true}]");
            if ("latest".equals(path)) return parser.parse("{data:{42:{low:100,high:150,highTime:"
                    + now + ",lowTime:" + now + "}}}");
            int bucket = "1h".equals(path) ? 3600 : 300;
            return parser.parse("{timestamp:" + (now - now%bucket - bucket)
                    + ",data:{42:{highPriceVolume:6000,lowPriceVolume:6000,avgHighPrice:150,avgLowPrice:100}}}");
        };
        // Feed-only operation has no dashboard, GE client, dispatch callback or login dependency.
        try (var feed = new StandaloneFlipperMarket(source, () -> time[0], new MarketTape(dir))) {
            feed.bindPaper(research, false);
            String empty = journal.extra(Extra.PAPER);
            feed.refresh();
            assert empty.equals(journal.extra(Extra.PAPER));
            feed.bindPaper(research, true);
            for (int i = 0; i < 2; i++) {
                time[0] += 60000;
                feed.refresh();
            }
            assert research.paper().contains("held 5") : research.paper();
            assert feed.automated.snapshot.profiles.get(42).wallet.count == 1;
        }
        var restored = new Research();
        restored.restore(journal);
        assert restored.paper().contains("Running");
        try (var feed = new StandaloneFlipperMarket(source, () -> time[0], new MarketTape(dir))) {
            feed.bindPaper(restored, true);
            String saved = journal.extra(Extra.PAPER);
            feed.refresh();
            assert saved.equals(journal.extra(Extra.PAPER));
            time[0] += 60000;
            feed.refresh();
            assert restored.paper().contains("BALANCED   1 closed / 1 wins   net 200");
            assert feed.automated.snapshot.profiles.get(42).samples == 4;
            restored.stopPaper();
            String stopped = journal.extra(Extra.PAPER);
            time[0] += 60000;
            feed.refresh();
            assert journal.extra(Extra.PAPER).equals(stopped);
            assert feed.automated.snapshot.profiles.get(42).samples == 5;
            restored.resumePaper();
            var resumed = new Research();
            resumed.restore(journal);
            assert resumed.paper().contains("Running");
            feed.bindPaper(null, false);
            String detached = journal.extra(Extra.PAPER);
            time[0] += 60000;
            feed.refresh();
            assert journal.extra(Extra.PAPER).equals(detached);
        }
        assert other.extra(Extra.PAPER) == null;
        assert journal.load().equals(review.snapshot());
        assert new Ranking(List.of(review)).settledProfit(42) == null;
    }
}
