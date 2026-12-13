package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.OpportunityReplayTest.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperMarket.Quote;

public final class ThinOpportunityTest {
    static Quote thin(long age, int count) {
        long now = NOW / 1000;
        PriceHistory history = PriceHistory.EMPTY;
        for (int i = count; i > 0; i--)
            history = history.update(now, now - 300L * i, 1000, 1400, 30);
        return new Quote(43, "Test", false, 1000, 1000, 1400, 360, now, now - age, 0, 372, 372,
                new MarketAnalysis(1000, 1400, 1000, 1400, 1000, 1400, 360, 360, 30, 30), history);
    }

    public static void main(String[] args) throws Exception {
        var c = new StandaloneFlipperConfig() {};
        var scan = scan(c, Map.of(43, thin(0, 3)), 2, HALF, new Research());
        assert scan.best() != null && scan.best().quantity <= 3 && scan.best().profit >= 545 : scan.filters;
        assert scan.filters.contains("Secondary checked=1") && scan.filters.contains("retryFloor=250");
        assert scan(c, Map.of(43, thin(0, 2)), 2, HALF, new Research()).best() == null;
        assert scan(c, Map.of(43, thin(301, 3)), 2, HALF, new Research()).best() == null;
        var sale = new Trade(560, "Death rune", 222, 211, 219, 0);
        sale.phase = Trade.Phase.SELLING;
        sale.dispatched = true;
        var q = ItemRecoveryTest.quote(NOW, 200, 6000, 500, 5);
        sale.sellForecast = ExecutionReceiptTest.EMPTY.predict(q, false, StandaloneFlipperConfig.Pricing.BALANCED,
                false, 100, 222, 219, NOW);
        String label = ExecutionModel.active(List.of(sale));
        assert label.contains("STRESSED") && label.contains("informational only") && !label.contains("50.0%");
    }
}
