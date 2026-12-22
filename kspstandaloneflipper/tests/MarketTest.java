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
        assert config.priceSource()==StandaloneFlipperConfig.PriceSource.FLIPPING_COPILOT;
        assert config.budget() == 1000000 && config.minMargin() == 10 && config.minVolume() == 100;
        assert config.maxQuantity() == 1000
                && !config.allowMembers()
                && config.excludedIds().isEmpty()
                && !config.execute();
        var copilot = new CopilotMarketProtocol.Snapshot(java.util.Map.of(
                100, new CopilotMarketProtocol.Price(100, 150, 990, 995),
                101, new CopilotMarketProtocol.Price(100, 2147483648L, 990, 995),
                102, new CopilotMarketProtocol.Price(100, 150, 990, 1001),
                103, new CopilotMarketProtocol.Price(0, 150, 990, 995)), 1000);
        JsonObject selectedPrices = StandaloneFlipperMarket.copilotLatest(copilot, 1000);
        assert selectedPrices.size() == 1;
        JsonObject selectedPrice = selectedPrices.getAsJsonObject("100");
        assert selectedPrice.get("low").getAsInt() == 100;
        assert selectedPrice.get("high").getAsInt() == 150;
        assert selectedPrice.get("lowTime").getAsInt() == 990;
        assert selectedPrice.get("highTime").getAsInt() == 995;
        try (var market = new StandaloneFlipperMarket(path -> { throw new AssertionError("Unexpected network access"); })) {
            market.priceSource = () -> StandaloneFlipperConfig.PriceSource.FLIPPING_COPILOT;
            assert market.quotes().isEmpty() && market.quote(100) == null;
            assert market.ageSeconds() == -1;
            assert market.status().contains("Flipping Copilot");
        }
        System.out.println("Market timestamps, membership, deviation and config passed");
    }
}
