package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ResearchSignalTest.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperConfig.Pricing.*;

public final class StrategyAdaptationTest {
    public static void main(String[] args) throws Exception {
        var q = quote(NOW,1000,1100,6000);
        var book = StrategyStoreTest.book(48);
        var normal = ResearchSignal.evaluate(history(48, true), q, NOW, POLICY);
        var tuned = normal.adapt(book, q, NOW, POLICY, BALANCED);
        assert tuned.validatedOffset == 75 : tuned.explain();
        assert tuned.pricing < normal.pricing && tuned.pricing >= normal.pricing - .10;
        assert tuned.duration == normal.duration && tuned.sizing == normal.sizing;
        var base = q.analysis.prices(1000, 1100, BALANCED);
        assert tuned.prices(q, base).buy < normal.prices(q, base).buy;
        assert normal.adapt(book, q, NOW + 5400000, POLICY, BALANCED) == normal;
        assert normal.adapt(book, q, NOW - 1, POLICY, BALANCED) == normal;
        assert normal.adapt(book, q, NOW, POLICY, CONSERVATIVE) == normal;
        assert normal.adapt(StrategyStoreTest.book(47), q, NOW, POLICY, BALANCED) == normal;
        var custom = policy(new StandaloneFlipperConfig() {
            public boolean manualMarket() { return true; }
        });
        assert normal.adapt(book, q, NOW, custom, BALANCED) == normal;
        var weak = ResearchSignal.evaluate(history(48, false), q, NOW, POLICY);
        assert weak.adapt(book, q, NOW, POLICY, BALANCED) == weak;
        // Two units clear 150 GP only at the adjusted margin. Require three.
        var top = new MarketScan.Top();
        top.add(new MarketScan.Entry(q, base, 10, 5000, 800, 200, 1, tuned,
                PortfolioPlan.Factors.NEUTRAL, 65));
        var pool = top.snapshot(NOW, 1, 1, "");
        var caps = new Concentration.Remaining(new Concentration(100, 100), 100000, SlotBook.EMPTY);
        for (int n : new int[]{2, 3}) {
            var plan = new PortfolioPlan(pool, n * base.buy, 1, 150, RANKING, SlotBook.EMPTY,
                    caps, PortfolioHistory.EMPTY, true).build();
            if (n == 2) assert plan.entries.isEmpty();
            else assert plan.best().profit == 240 && plan.best().eligibleMargin == 65;
        }
    }
}
