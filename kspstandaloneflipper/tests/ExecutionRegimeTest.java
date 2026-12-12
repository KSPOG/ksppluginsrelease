package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ExecutionReceiptTest.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ResearchSignalTest.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ExecutionModel.Regime.*;

public final class ExecutionRegimeTest {
    static StandaloneFlipperMarket.Quote quoteAt(int low) {
        return new StandaloneFlipperMarket.Quote(42, "Example", false, 5000, low, low+100,
                6000, NOW/1000, NOW/1000, 0, 90, 90,
                new MarketAnalysis(low,low+100,1000,1100,low,low+100,6000,6000,-1,-1));
    }

    public static void main(String[] args) {
        assert ExecutionModel.regime(Q, NOW) == STABLE;
        assert ExecutionModel.regime(Q, NOW + 301000) == UNKNOWN;
        assert ExecutionModel.regime(quoteAt(1020), NOW) == RISING;
        assert ExecutionModel.regime(quoteAt(980), NOW) == FALLING;
        assert ExecutionModel.regime(quoteAt(900), NOW) == STRESSED;
        var manual = policy(new StandaloneFlipperConfig() {
            public boolean manualTiming() { return true; }
        });
        for (int hits : new int[]{0, 4, 8}) {
            var model = new ExecutionModel(batch(100, 8, hits), NOW);
            var t = order(EMPTY, 100);
            t.buyForecast = model.predict(Q, true, StandaloneFlipperConfig.Pricing.BALANCED,
                    false, 100, 10, 1000, NOW);
            t.phase = Trade.Phase.BUYING;
            assert model.timing(t, Q, NOW, POLICY, 6, false) == 5 + hits/4;
            assert model.timing(t, Q, NOW, manual, 6, false) == 6;
            assert model.timing(t, Q, NOW, POLICY, 6, true) == 6;
            assert model.timing(t, quoteAt(980), NOW, POLICY, 6, false) == 6;
            assert model.timing(t, Q, NOW, POLICY, 3, false) >= 3;
            t.purchased = 1;
            assert model.timing(t, Q, NOW, POLICY, 6, false) == 6;
        }
    }
}
