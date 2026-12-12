package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ResearchSignalTest.NOW;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.MarketTape.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StrategyEvaluation.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperConfig.Pricing.BALANCED;

public final class StrategyEvaluationTest {
    static List<Point> samples() {
        List<Point> data = new ArrayList<>();
        for (int h = 47; h >= 0; h--) data.add(new Point(NOW - h * HOUR, 1000, 1100, 6000, 5000));
        return data;
    }

    public static void main(String[] args) {
        var series = samples();
        var result = new StrategyEvaluation(BALANCED, compare(series, BALANCED));
        assert result.selected == 0 && result.passed == 3 : result.describe();
        assert result.closes[0] == 12 && result.closes[BASE] == 12;
        for (int i = 36; i < 48; i++)
            series.set(i, new Point(series.get(i).time, 1000, 1001, 6000, 5000));
        var shock = new StrategyEvaluation(BALANCED, compare(series, BALANCED));
        assert Arrays.equals(result.picks, shock.picks);
        assert shock.selected == BASE && shock.passed == 2;
        var base = new Trial(100, 0, 0, 2);
        var edge = new Trial(105, 0, 0, 2);
        assert !new Trial(104, 0, 0, 2).beats(base);
        assert !new Trial(400, 0, 0, 1).beats(base);
        assert !new Trial(120, 10, 10, 4).beats(base);
        assert winner(new Trial[]{edge, base, edge}) == BASE;
        Trial[] a = {edge, base, base}, b = {edge, base, new Trial(110, 0, 0, 2)};
        var rotating = new StrategyEvaluation(BALANCED, new Trial[][]{a, b, b, b});
        assert rotating.passed == 3 && rotating.selected == BASE;
        series.set(2, new Point(series.get(2).time, 800, 900, 6000, 5000));
        var open = replay(series.subList(0, 3), BALANCED, BASE);
        assert open.closed == 0 && open.net == 0 && open.downside > 0 && open.drawdown >= open.downside;
    }
}
