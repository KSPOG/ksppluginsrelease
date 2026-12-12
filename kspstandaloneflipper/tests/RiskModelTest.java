package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ResearchSignalTest.NOW;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperMarket.Quote;

public final class RiskModelTest {
    static final long STEP = 300000;
    static Quote item(int id, long time, int low, int flow) {
        return new Quote(id, "Item " + id, false, 5000, low, low + 100, flow,
                time / 1000, time / 1000, 0, 90, 90,
                new MarketAnalysis(low, low+100, low, low+100, low, low+100, flow, flow, -1, -1));
    }

    static List<Quote> batch(long now, int shocks) {
        List<Quote> result = new ArrayList<>();
        for (int id = 1; id <= 20; id++)
            result.add(item(id, now, id <= shocks ? 850 : 1000, 6000));
        return result;
    }

    static RiskModel sample(RiskModel prior, long now, int price, int volume) {
        return prior.observe(List.of(item(42, now, price, volume)), now);
    }

    public static void main(String[] args) {
        RiskModel start = sample(RiskModel.EMPTY, NOW, 1000, 6000);
        long now = NOW + STEP;
        assert sample(start, now, 1000, 4200).percent(42) == 75;
        assert sample(start, now, 1000, 3000).percent(42) == 50;
        assert sample(start, now, 1000, 1500).percent(42) == 0;
        assert sample(start, now, 950, 6000).percent(42) == 50;
        var crash = sample(start, now, 900, 6000);
        assert crash.percent(42) == 0 && crash.percent(43) == 100 && crash.market.percent == 100;
        var rising = crash;
        for (int i = 1; i <= 12; i++) {
            rising = sample(rising, now + i * STEP, 1000, 6000);
            assert rising.percent(42) == 25 * (i / 3);
            var duplicate = sample(rising, now + i * STEP, 1000, 6000);
            assert duplicate.items.get(42).gate.clean == rising.items.get(42).gate.clean;
        }
        var warm = sample(crash, now + STEP, 1000, 6000);
        var shock = sample(warm, now + 2 * STEP, 800, 6000);
        assert shock.items.get(42).gate.clean == 0;
        assert sample(warm, now + 5 * STEP, 1000, 6000).items.get(42).gate.clean == 1;
        var stale = crash.observe(batch(NOW, 0), now + 600000);
        assert stale.percent(42) == 0 && stale.items.size() == 1;
    }
}
