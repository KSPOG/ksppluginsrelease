package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ResearchSignalTest.NOW;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.RiskModelTest.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperMarket.Quote;

public final class MarketCalibrationTest {
    // Match the observed counts. The screenshot does not disclose the individual causes.
    static List<Quote> replay(long time, int dips, boolean stagger) {
        List<Quote> rows = new ArrayList<>();
        for (int id = 1; id <= 152; id++) {
            long stamp = time / 1000 - (stagger && id > 74 ? 60 : 0);
            int recent = id <= dips ? 100 : 500;
            rows.add(new Quote(id, "Item " + id, false, 5000, 100, 110, 6000, stamp, stamp,
                    stagger && id > 74 ? Integer.MAX_VALUE : 0, 9, 9,
                    new MarketAnalysis(100, 110, 100, 110, 100, 110, 6000, 6000, recent, recent)));
        }
        return rows;
    }

    public static void main(String[] args) {
        var baseline = RiskModel.EMPTY.observe(replay(NOW, 0, false), NOW);
        long now = NOW + STEP;
        var shock = baseline.observe(replay(now, 73, true), now);
        System.out.println(shock.status + " ceiling " + shock.market.percent + " recovery " + shock.market.clean);
        assert shock.status.contains("73 pending") && shock.status.contains("1 fresh healthy");
        assert shock.market.percent == 100 && shock.percent(1) == 0;
        var repeat = shock.observe(replay(now, 73, true), now + 60000);
        assert repeat.market.percent == 100;
        assert shock.observe(replay(now + STEP, 0, false), now + STEP).market.percent == 100;
        var pause = shock.observe(replay(now + STEP, 73, false), now + STEP);
        assert pause.market.percent == 0 && pause.status.contains("73/152");
        assert pause.market.clean == 0 && pause.status.contains("48% weighted");
        for (int i = 1; i <= 12; i++) {
            long t = now + (i + 1) * STEP;
            pause = pause.observe(replay(t, 0, false), t);
            assert pause.market.percent == i / 3 * 25;
        }
    }
}
