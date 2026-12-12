package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperConfig.Pricing.*;

import java.util.Collections;

public final class MarketAnalysisTest {
    private static MarketAnalysis sample(int low, int high, int recentLow, int recentHigh) {
        return new MarketAnalysis(low, high, 100, 150, recentLow, recentHigh, 500, 1000, 10, 200);
    }

    private static StandaloneFlipperMarket.Quote quote(int volume) {
        return new StandaloneFlipperMarket.Quote(
                1,
                "A",
                false,
                100,
                100,
                150,
                volume,
                90,
                90,
                1,
                47,
                47,
                new MarketAnalysis(100, 150, 100, 150, 100, 150, volume, volume, -1, -1));
    }

    public static void main(String[] args) {
        MarketAnalysis flat = sample(100, 150, 100, 150);
        assert flat.trend == MarketAnalysis.Trend.FLAT && flat.liquidity == 120;
        MarketAnalysis up = sample(110, 165, 105, 155);
        MarketAnalysis down = sample(94, 145, 98, 148);
        assert up.trend == MarketAnalysis.Trend.RISING;
        assert down.trend == MarketAnalysis.Trend.FALLING;
        assert !down.blocked(10);
        assert sample(90, 160, 100, 150).blocked(10);
        assert !sample(91, 160, 100, 150).blocked(10);
        assert sample(120, 135, 100, 150).blocked(10);
        assert sample(100, 150, 100, 130).blocked(10);
        assert sample(100, 150, 120, 150).blocked(10);
        assert sample(90, 150, 0, 0).blocked(10);
        assert !sample(100, 150, 0, 0).blocked(10);
        MarketAnalysis.Prices safe = flat.prices(100, 150, CONSERVATIVE);
        MarketAnalysis.Prices mid = flat.prices(100, 150, BALANCED);
        MarketAnalysis.Prices fast = flat.prices(100, 150, AGGRESSIVE);
        assert safe.buy == 100 && safe.sell == 150;
        assert mid.buy == 104 && mid.sell == 146;
        assert fast.buy == 109 && fast.sell == 141;
        assert up.prices(100, 150, BALANCED).buy > mid.buy;
        assert down.prices(100, 150, BALANCED).sell < mid.sell;
        assert down.prices(100, 150, BALANCED).buy == 100;
        assert StandaloneFlipperStrategy.quantity(1000, 1000, mid.buy, 100, 100, flat.liquidity)
                == 9;
        for (StandaloneFlipperConfig.Pricing style : StandaloneFlipperConfig.Pricing.values()) {
            MarketAnalysis.Prices large = up.prices(1, Integer.MAX_VALUE, style);
            assert large.buy >= 1 && large.sell > large.buy;
            MarketAnalysis.Prices tight = flat.prices(48, 50, style);
            assert tight.buy == 48 && tight.sell == 50;
        }
        assert new MarketAnalysis(100, 150, 100, 150, 0, 150, 500, 700, 0, 100).liquidity == 0;
        assert new MarketAnalysis(100, 150, 100, 150, 0, 0, 500, 700, -1, -1).liquidity == 500;
        Ranking ranking = new Ranking(Collections.emptyList());
        assert ranking.hourly(quote(10000), 20, 10) > ranking.hourly(quote(100), 47, 10);
        assert ranking.hourly(quote(0), 47, 10) == 0;
        assert ranking.hourly(quote(500), -1, 10) == 0;
        assert Math.abs(flat.cycleHours(6) - (1.0 / 60 + 1 + 0.12)) < 1e-10;
        System.out.println(
                "Price trends, crash thresholds, adaptive prices, liquidity and hourly ranking"
                        + " passed");
    }
}
