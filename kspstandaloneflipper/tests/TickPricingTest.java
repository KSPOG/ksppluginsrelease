package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ResearchSignalTest.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperConfig.Pricing.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperStrategy.margin;

public final class TickPricingTest {
    public static void main(String[] args) {
        var q = quote(NOW, 95, 100, 10000);
        var auto = POLICY.entryPrices(q, BALANCED);
        assert auto.sell == 99 && margin(auto.buy, auto.sell) == margin(95, 100);
        assert POLICY.entryPrices(q, CONSERVATIVE).sell == 100;
        var manual = policy(new StandaloneFlipperConfig() {
            public boolean manualMarket() { return true; }
        });
        assert manual.entryPrices(q, BALANCED).sell == 100;
        for (int slow : new int[]{0, 1}) {
            var a = new MarketAnalysis(100, 150, 100, 150, 100, 150,
                    slow == 0 ? 500 : 3000, slow == 1 ? 500 : 3000, -1, -1);
            var p = a.balanceTicks(a.prices(100, 150, BALANCED), 100, 150);
            assert p.buy == (slow == 0 ? 105 : 103) && p.sell == (slow == 0 ? 147 : 145);
            for (int buy = 1; buy < 250; buy++)
                for (int sell = buy + 1; sell < buy + 150; sell++) {
                    var base = a.prices(buy, sell, AGGRESSIVE);
                    var next = a.balanceTicks(base, buy, sell);
                    assert next.buy >= buy && next.sell <= sell && next.sell > next.buy;
                    assert margin(next.buy, next.sell) >= margin(base.buy, base.sell);
                }
        }
    }
}
