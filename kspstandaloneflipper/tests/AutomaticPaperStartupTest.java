package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.util.Set;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ResearchSignalTest.NOW;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperJournal.Extra;

public final class AutomaticPaperStartupTest {
    public static void main(String[] args) throws Exception {
        var dir = Files.createTempDirectory("paper-start");
        var a = new StandaloneFlipperJournal(dir, "Player");
        var b = new StandaloneFlipperJournal(dir, "Other");
        var review = new Trade(558, "Mind rune", 10, 5, 6, 0);
        review.review(OrphanRecovery.MISSING);
        a.save(review.snapshot());
        long[] time = {NOW};
        StandaloneFlipperMarket.Source source = path -> {
            var json = new JsonParser();
            long seconds = time[0] / 1000;
            if (path.equals("mapping")) return json.parse("[{id:42,name:'A',limit:100,members:false},"
                    + "{id:43,name:'B',limit:100,members:true},{id:44,name:'C',limit:100,members:false}]");
            var data = new com.google.gson.JsonObject();
            for (int id = 42; id <= 44; id++) data.add(Integer.toString(id),
                    json.parse(path.equals("latest") ? "{low:100,high:150,highTime:"
                            + seconds + ",lowTime:" + seconds + "}"
                            : "{highPriceVolume:6000,lowPriceVolume:6000,avgHighPrice:150,avgLowPrice:100}"));
            int period = path.equals("1h") ? 3600 : 300;
            return json.parse("{timestamp:" + (seconds - seconds % period - period) + ",data:" + data + "}");
        };
        Research account = new Research();
        account.restore(a);
        account.inventory(450762, 3);
        try (var feed = new StandaloneFlipperMarket(source, () -> time[0], new MarketTape(dir))) {
            feed.bindPaper(account, false, Set.of(44));
            feed.refresh();
            var paper = account.automaticSnapshot();
            assert paper.profiles.keySet().equals(Set.of(42)) : paper.status;
            assert paper.profiles.get(42).wallet.requested == 100;
            assert paper.profiles.get(42).wallet.held == 0 && a.extra(Extra.PAPER) == null;
            assert feed.tape.strategies.items.get(42).results.isEmpty();
            account.startPaper(42, 10000);
            account.stopPaper();
            String stopped = a.extra(Extra.PAPER);
            time[0] += 60000;
            feed.refresh();
            assert account.automaticSnapshot().profiles.get(42).wallet.held == 5;
            assert a.extra(Extra.PAPER).equals(stopped);
        }
        time[0] += 60000;
        var restored = new Research();
        restored.restore(a);
        restored.inventory(450762, 3);
        try (var feed = new StandaloneFlipperMarket(source, () -> time[0], new MarketTape(dir))) {
            feed.refresh();
            assert feed.automated.snapshot.profiles.size() == 3;
            // Bind after the first snapshot. No second refresh or dashboard is needed.
            feed.bindPaper(restored, false, Set.of(44));
            long end = System.nanoTime() + 5000000000L;
            while (restored.automaticSnapshot().profiles.isEmpty() && System.nanoTime() < end)
                Thread.sleep(10);
            var p = restored.automaticSnapshot().profiles.get(42);
            assert p != null && p.wallet.count == 1 && p.wallet.realized == 200;
            assert restored.paperStatus().contains("Stopped");
            var other = new Research();
            other.restore(b);
            other.inventory(450762, 3);
            feed.bindPaper(other, true);
            long deadline = System.nanoTime() + 5000000000L;
            while (other.automaticSnapshot().profiles.isEmpty() && System.nanoTime() < deadline)
                Thread.sleep(10);
            assert other.automaticSnapshot().profiles.size() == 3;
            assert other.automaticSnapshot().profiles.get(42).wallet.count == 0;
            assert a.load().equals(review.snapshot()) && b.load().isEmpty();
        }
    }
}
