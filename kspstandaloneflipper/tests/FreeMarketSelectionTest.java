package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.OpportunityReplayTest.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperMarket.Quote;

public final class FreeMarketSelectionTest {
    private static PriceHistory history(long now, int low, int high, int samples) {
        PriceHistory h = PriceHistory.EMPTY;
        for (int i = samples; i > 0; i--) {
            long end = now / 1000 - 300L * (i - 1);
            h = h.update(end, end - 300, low, high, 30);
        }
        return h;
    }

    private static Quote lot(boolean members, int samples) {
        return new Quote(45, "Lot", members, 100, 3000, 3600, 200, NOW/1000, NOW/1000,
                0, 528, 528, new MarketAnalysis(3000, 3600, 3000, 3600, 3000, 3600,
                        200, 200, 30, 30), history(NOW, 3000, 3600, samples));
    }

    public static void main(String[] args) throws Exception {
        var config = new StandaloneFlipperConfig() {};
        var p = new AdaptivePolicy(config, earth(), 479632, new Ranking(List.of()), NOW, HALF);
        assert p.retryFloor(lot(true, 6), NOW) == 250;
        assert p.retryFloor(lot(false, 5), NOW) == 250;
        var q = lot(false, 6);
        assert p.retryFloor(q, NOW) == 187;
        var result = scan(config, Map.of(45, q), 2, HALF, new Research());
        assert result.best() != null && result.best().quantity == 2 : result.filters;
        assert result.filters.contains("Secondary checked=1");
        var manual = new StandaloneFlipperConfig() {
            public boolean manualMarket() { return true; }
            public int minVolume() { return 500; }
        };
        assert scan(manual, Map.of(45, q), 2, HALF, new Research()).best() == null;
        var risk = ItemRecoveryTest.step(RiskModel.EMPTY, NOW, 6000, 500);
        risk = ItemRecoveryTest.step(risk, NOW + 300000, 6000, 100);
        assert risk.percent(560) == 0;
        for (int i = 2; i <= 4; i++) {
            long now = NOW + i * 300000L, t = now / 1000;
            var rising = new Quote(560, "Death rune", false, 1000, 215, 225, 6000, t, t, 3, 6, 5,
                    new MarketAnalysis(215, 225, 211, 220, 215, 225, 6000, 6000, 300, 300,
                            t - 3600, t - 300), history(now, 215, 225, 3));
            risk = risk.observe(List.of(rising), now);
            assert risk.percent(560) == (i == 4 ? 25 : 0);
        }
        long next = NOW + 1500000;
        assert risk.observe(List.of(ItemRecoveryTest.quote(next, 175, 6000, 300, 2)), next).percent(560) == 0;
    }
}
