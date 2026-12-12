package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import static net.runelite.client.plugins.microbot.kspstandaloneflipper.RiskModelTest.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ResearchSignalTest.NOW;

public final class RiskBreadthTest {
    public static void main(String[] args) {
        var baseline = RiskModel.EMPTY.observe(batch(NOW, 0), NOW);
        long now = NOW + STEP;
        assert baseline.observe(batch(now, 2), now).market.percent == 75;
        assert baseline.observe(batch(now, 4), now).market.percent == 50;
        assert baseline.observe(batch(now, 8).subList(0, 19), now).market.percent == 100;
        var pause = baseline.observe(batch(now, 8), now);
        assert pause.market.percent == 0 && pause.percent(20) == 100;
        assert pause.observe(batch(now, 0), now + STEP).market.clean == 0;
        for (int i = 1; i <= 12; i++) {
            long tick = now + i * STEP;
            pause = pause.observe(batch(tick, 0), tick);
            assert pause.market.percent == 25 * (i / 3);
        }
    }
}
