package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.*;
import java.nio.file.Files;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ResearchSignalTest.NOW;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.RiskModelTest.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperMarket.Quote;

public final class MarketEvidenceTest {
    static List<Quote> quotes(long time, int low, int recent, long bucket) {
        List<Quote> result = new ArrayList<>();
        for (int id = 1; id <= 20; id++)
            result.add(new Quote(id, "Test", false, 5000, low, 15, 6000, time/1000, time/1000, 0, 4, 4,
                    new MarketAnalysis(low, 15, 10, 15, low, 15, 6000, 6000, recent, recent,
                            NOW/1000 - 3600, bucket)));
        return result;
    }

    public static void main(String[] args) throws Exception {
        long now = NOW + STEP, bucket = NOW / 1000;
        var dir = Files.createTempDirectory("risk-confirm");
        var start = RiskStore.update(dir, quotes(NOW, 10, 500, bucket-300), NOW, false);
        var ticks = quotes(now, 9, 500, bucket);
        assert ticks.get(0).analysis.blocked(10);
        var tick = start.observe(ticks, now);
        assert tick.market.percent == 100 && tick.percent(1) == 100;
        assert tick.observe(quotes(now+STEP, 8, 500, bucket+300), now+STEP).market.percent == 0;
        var first = RiskStore.update(dir, quotes(now, 10, 100, bucket), now, false);
        assert first.percent(1) == 0 && first.market.percent == 100;
        var same = RiskStore.update(dir, quotes(now+STEP, 10, 100, bucket), now+STEP, false);
        assert same.market.percent == 100 && same.status.contains("20 pending");
        var next = RiskStore.update(dir, quotes(now+2*STEP, 10, 100, bucket+300), now+2*STEP, false);
        assert next.market.percent == 0 && next.details.contains("Liquidity collapse counted");
        assert next.details.contains("6000 → 1200");
        var duplicates = Collections.nCopies(20, ticks.get(0));
        assert tick.observe(duplicates, now).status.contains("0/1 liquid");
        var base = RiskModel.EMPTY.observe(batch(NOW, 0), NOW);
        var moderate = new ArrayList<Quote>();
        for (int id = 1; id <= 20; id++) moderate.add(item(id, now, 950, 6000));
        var pending = base.observe(moderate, now);
        assert pending.market.percent == 100 && pending.percent(1) == 50;
        assert pending.observe(moderate, now+STEP).market.percent == 100;
        moderate.clear();
        for (int id = 1; id <= 20; id++) moderate.add(item(id, now+STEP, 950, 6000));
        assert pending.observe(moderate, now+STEP).market.percent == 0;
    }
}
