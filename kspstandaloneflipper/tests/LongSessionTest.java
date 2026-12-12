package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.nio.file.Files;
import java.util.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ResearchSignalTest.NOW;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.AutoResearch.INTERVAL;

/** Simulated minutes. Exercise trading limits, manual and autonomous paper, risk and the hourly archive. */
public final class LongSessionTest {
    static void run(int days) throws Exception {
        var dir = Files.createTempDirectory("long-session");
        var research = new Research();
        research.startPaper(new int[]{1, 2}, 1000000);
        var data = new AutoResearch.Dataset();
        var tape = new MarketTape(dir);
        var limits = new BuyLimits();
        var risk = RiskModel.EMPTY;
        var health = new FeedHealth();
        int outages = 0;
        int minutes = days * 1440;
        for (int i = 0; i < minutes; i++) {
            long now = NOW + i * INTERVAL;
            long mono = i * INTERVAL * 1000000L;
            limits.expire(now);
            research.sample(now, 100000, -1, 0);
            if (!health.begin(mono)) continue;
            if (i % 1440 >= 100 && i % 1440 < 111) {
                outages++;
                health.finish(mono, false);
                continue;
            }
            health.finishDownload();
            var a = RiskModelTest.item(1, now, i % 1440 == 200 ? 70 : 100, 6000);
            var b = RiskModelTest.item(2, now, 200, 6000);
            var pair = List.of(a, b);
            research.tickPaper(Map.of(1, a, 2, b), true, now);
            data.sample(pair, now);
            risk = risk.observe(pair, now);
            assert risk.items.size() == 2;
            if (i % 1440 == 200) assert risk.percent(1) == 0;
            if (i % 60 == 0) {
                tape.record(pair, now);
                var t = new Trade(i + 100, "Limited", 1, 5, 8, 0);
                t.purchased = 1;
                t.updated = now;
                limits.record(null, t, now);
                assert limits.tracked() <= 4;
            }
            if (i % 1440 == 0) data.check();
            health.finish(mono, true);
        }
        assert outages == 4 * days : outages;
        assert risk.percent(1) == 100;
        data.check();
        assert data.profiles.size() == 2 && data.profiles.get(1).samples == minutes - 15L * days;
        assert data.profiles.get(1).wallet.count > days;
        assert research.paperStatus().startsWith("Running");
        long end = NOW + minutes * INTERVAL;
        assert tape.read(Set.of(1), end-1).get(1).size() == days * 24;
        try (var feed = new StandaloneFlipperMarket(path -> { throw new AssertionError(); })) {
            var input = new Research.Input(research, end, List.of(), SlotBook.EMPTY,
                    new StandaloneFlipperScript.View(), feed, null, "");
            assert input.balances.size() == 1440;
            assert input.diagnostics.contains("Feed") && input.diagnostics.contains("stalls");
        }
        System.out.println(days + " simulated days passed, " + minutes + " minutes");
    }

    public static void main(String[] args) throws Exception { run(7); }
}
