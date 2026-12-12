package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.RiskModelTest.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ResearchSignalTest.NOW;

public final class BasketStressTest {
    public static void main(String[] args) {
        var start = RiskModel.EMPTY.observe(batch(NOW, 0), NOW);
        long now = NOW + STEP;
        var quotes = List.of(item(1, now, 1000, 3000), item(2, now, 1000, 3000), item(3, now, 1000, 3000));
        var risk = new CapitalRisk(start.observe(quotes, now), SlotBook.EMPTY, 100000, 1);
        var top = new MarketScan.Top();
        for (var q : quotes) {
            assert risk.shockRate(q.id) == 30;
            top.add(new MarketScan.Entry(q, new MarketAnalysis.Prices(1000, 1100), 50, 5000, 3500, 1000));
        }
        var pool = top.snapshot(now, 3, 3, "");
        var caps = new Concentration.Remaining(Concentration.OFF, 100000, SlotBook.EMPTY);
        for (boolean auto : new boolean[]{true, false}) {
            var plan = new PortfolioPlan(pool, 90000, 3, 100, new Ranking(List.of()), SlotBook.EMPTY,
                    caps, PortfolioHistory.EMPTY, auto, risk).build();
            assert plan.entries.size() == 3;
            int units = plan.entries.stream().mapToInt(e -> e.quantity).sum();
            assert units == (auto ? 60 : 90) : units;
            if (auto) assert units * 1000L * 30 == risk.remainingHundredths;
        }
    }
}
