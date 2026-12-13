package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.List;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.OpportunityReplayTest.NOW;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperMarket.Quote;

public final class ItemRecoveryTest {
    static Quote quote(long time, int low, int volume, int recent, int deviation) {
        long t = time / 1000;
        return new Quote(560, "Death rune", false, 10000, low, 220, volume, t, t, deviation, 5, 5,
                new MarketAnalysis(low, 220, 211, 220, low, 220, volume, volume, recent, recent,
                        t - 3600, t - 300));
    }

    static RiskModel step(RiskModel model, long time, int volume, int recent) {
        return model.observe(List.of(quote(time, 211, volume, recent, 0)), time);
    }

    public static void main(String[] args) {
        long next = NOW + 300000;
        var thin = step(RiskModel.EMPTY, NOW, 192, 16);
        var dip = step(thin, next, 192, 3);
        assert dip.percent(560) == 50;
        assert step(dip, next + 300000, 192, 3).percent(560) == 0;
        assert thin.observe(List.of(quote(next, 180, 192, 3, 0)), next).percent(560) == 0;
        var base = step(RiskModel.EMPTY, NOW, 6000, 500);
        var missing = quote(next, 211, 6000, -1, Integer.MAX_VALUE);
        assert ExecutionModel.regime(missing, next) == ExecutionModel.Regime.UNKNOWN;
        assert base.observe(List.of(missing), next).percent(560) == 100;
        var blocked = step(base, next, 6000, 100);
        assert blocked.percent(560) == 0;
        for (int n = 1; n <= 9; n++) {
            long time = next + 300000L * n;
            blocked = step(blocked, time, 6000, 300);
            assert blocked.percent(560) == n / 3 * 25;
            assert step(blocked, time, 6000, 300).percent(560) == blocked.percent(560);
        }
        assert step(blocked, next + 3000000, 6000, 80).percent(560) == 0;
    }
}
