package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.nio.file.*;
import java.util.*;
import com.google.gson.JsonParser;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperJournal.Extra;

public final class ResearchRestartTest {
    public static void main(String[] args) throws Exception {
        Path dir = Files.createTempDirectory("research-restart");
        var journal = new StandaloneFlipperJournal(dir, "Player");
        var other = new StandaloneFlipperJournal(dir, "Second");
        long[] time = {1800000000000L};
        Trade original = new Trade(558, "Mind rune", 100, 5, 6, 0);
        journal.save(original.snapshot());
        var r = new Research();
        r.restore(journal);
        r.startPaper(new int[]{558, 554}, 10001);
        r.sample(time[0], 900, -1, 100);
        r.apply(new Concentration(12, 35));
        try (var feed = new StandaloneFlipperMarket(path -> {
            JsonParser parser = new JsonParser();
            long now = time[0] / 1000;
            if ("mapping".equals(path)) return parser.parse("[{id:558,name:'Mind rune',limit:10,members:false}]");
            if ("latest".equals(path)) return parser.parse("{data:{558:{low:100,high:150,highTime:"
                    + now + ",lowTime:" + now + "}}}");
            return parser.parse("{timestamp:" + now + ",data:{558:{highPriceVolume:1000,lowPriceVolume:500,avgHighPrice:150,avgLowPrice:100}}}");
        }, () -> time[0], new MarketTape(dir))) {
            feed.bindPaper(r, false);
            for (int i=0; i<2; i++) {
                feed.refresh();
                time[0] += MarketTape.HOUR;
            }
            assert r.paper().contains("held 10") && r.paper().contains("held 0") : r.paper();
            r.stopPaper();
            String saved = journal.extra(Extra.PAPER);
            Research resumed = new Research();
            resumed.restore(journal);
            assert resumed.caps.item == 12 && resumed.caps.group == 35;
            assert resumed.paper().contains("held 10");
            var snapshot = new Research.Input(resumed, time[0], List.of(), SlotBook.EMPTY,
                    new StandaloneFlipperScript.View(), feed, journal, "");
            assert snapshot.balances.size() == 1 && snapshot.balances.get(0)[1] == 1000;
            feed.bindPaper(resumed, false);
            feed.refresh();
            assert saved.equals(journal.extra(Extra.PAPER));
            resumed.resumePaper();
            feed.refresh();
            assert resumed.paper().contains("1 closed / 1 wins") : resumed.paper();
            String settled = journal.extra(Extra.PAPER);
            time[0] += 1000;
            resumed.tickPaper(java.util.Map.of(558, feed.quote(558)), false, time[0]);
            assert settled.equals(journal.extra(Extra.PAPER));
            assert resumed.paper().contains("Running");
            resumed.stopPaper();
            assert resumed.paper().contains("Stopped");
        }
        for (Extra kind : Extra.values()) assert other.extra(kind) == null;
        assert journal.load().equals(original.snapshot());
        try (var paths = Files.list(dir)) {
            for (Path path : (Iterable<Path>)paths::iterator)
                if (path.toString().matches(".*[.](paper|capital|caps)$")) Files.writeString(path, "broken");
        }
        Research damaged = new Research();
        damaged.restore(journal);
        assert damaged.paused() && damaged.paper().contains("Invalid");
        damaged.sample(time[0], 200, 300, 10);
        try {
            journal.extra(Extra.CAPITAL);
            throw new AssertionError("Corrupt capital history overwritten");
        } catch (java.io.IOException expected) { }
        damaged.apply(Concentration.OFF);
        assert !damaged.paused() && journal.load().equals(original.snapshot());
    }
}
