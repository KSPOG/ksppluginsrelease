package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import com.google.gson.JsonObject;

public final class MarketTest {
    public static void main(String[] args) {
        JsonObject response = new JsonObject();
        response.add("data", new JsonObject());
        response.addProperty("timestamp", 900);
        assert StandaloneFlipperMarket.bucket(response, 1000, 300) != null;
        for (long invalid : new long[] {0, 1, 1001}) {
            response.addProperty("timestamp", invalid);
            try {
                StandaloneFlipperMarket.bucket(response, 1000, 300);
                throw new AssertionError("Invalid snapshot accepted");
            } catch (IllegalArgumentException expected) {
            }
        }
        assert StandaloneFlipperStrategy.deviation(105, 100) == 5;
        assert StandaloneFlipperStrategy.deviation(106, 101) == 5;
        assert !StandaloneFlipperStrategy.eligible(true, false, 0, 0);
        assert StandaloneFlipperStrategy.eligible(true, true, 5, 5);
        assert !StandaloneFlipperStrategy.eligible(false, true, 6, 5);
        assert StandaloneFlipperStrategy.eligible(false, false, Integer.MAX_VALUE, 0);
        JsonObject avg = new JsonObject();
        avg.addProperty("avgHighPrice", 150);
        avg.addProperty("avgLowPrice", 100);
        assert StandaloneFlipperMarket.historicalMargin(avg) == 47;
        avg.addProperty("avgLowPrice", 4294967396L);
        assert StandaloneFlipperMarket.historicalMargin(avg) == Long.MIN_VALUE;
        Ranking ranking = new Ranking(java.util.Collections.emptyList());
        StandaloneFlipperMarket.Quote stable =
                new StandaloneFlipperMarket.Quote(
                        1, "A", false, 10, 100, 150, 500, 900, 900, 1, 47, 47);
        StandaloneFlipperMarket.Quote spike =
                new StandaloneFlipperMarket.Quote(
                        2, "B", false, 10, 100, 150, 500, 900, 900, 60, -2, 0);
        assert ranking.score(stable, 47, 10) > ranking.score(spike, 47, 10);
        assert ranking.score(stable, 47, 10) <= 470;
        assert ranking.score(stable, -1, 10) == 0;
        StandaloneFlipperConfig config = new StandaloneFlipperConfig() {};
        assert config.budget() == 1000000 && config.minMargin() == 10 && config.minVolume() == 100;
        assert config.maxQuantity() == 1000
                && !config.allowMembers()
                && config.excludedIds().isEmpty()
                && !config.execute();
        System.out.println("Market timestamps, membership, deviation and config passed");
    }
}
