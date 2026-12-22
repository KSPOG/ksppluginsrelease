package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import com.google.gson.JsonParser;

import java.io.IOException;

public final class MarketRecoveryTest {
    public static void main(String[] args) {
        long now = System.currentTimeMillis() / 1000;
        int[] mode = {0};
        StandaloneFlipperMarket.Source fixture = path -> {
                            JsonParser parser = new JsonParser();
                            if ("mapping".equals(path))
                                return parser.parse(
                                        "[{id:42,name:'Example',limit:100,members:false}]");
                            if ("latest".equals(path)) {
                                if (mode[0] == 1)
                                    throw new IOException("Synthetic endpoint interruption");
                                if (mode[0] == 2) return parser.parse("{data:{}}");
                                return parser.parse(
                                        "{data:{42:{low:100,high:150,highTime:"
                                                + now
                                                + ",lowTime:"
                                                + now
                                                + "}}}");
                            }
                            return parser.parse(
                                    "{timestamp:"
                                            + now
                                            + ",data:{42:{highPriceVolume:1000,lowPriceVolume:500,avgHighPrice:150,avgLowPrice:100}}}");
                        };
        StandaloneFlipperMarket market = new StandaloneFlipperMarket(fixture);
        market.refresh();
        assert market.quotes().size() == 1;
        StandaloneFlipperMarket.Quote first = market.quotes().iterator().next();
        assert first.volume == 500 && first.fastMargin == 47;
        for (int failure = 1; failure <= 2; failure++) {
            mode[0] = failure;
            market.refresh();
            assert market.current(first) && market.status().contains("failed");
        }
        mode[0] = 0;
        market.refresh();
        assert !market.current(first) && market.status().equals("Ready");
        var v = new StandaloneFlipperScript.View();
        v.inventory.put(42, 10);
        Trade held = new Trade(42, "Example", 10, 90, 150, 0);
        held.phase = Trade.Phase.HELD;
        held.purchased = 10;
        held.cost = 900;
        var positions = new SlotBook(java.util.List.of(held));
        var input = new Research.Input(new Research(), now * 1000, positions.open, positions,
                v, market, null, "fixture");
        assert input.portfolio.contains("net mark 980   unrealized 80");
        v.inventory.put(42, 9);
        assert new Research.Input(new Research(), now * 1000, positions.open, positions,
                v, market, null, "fixture").portfolio.contains("mark unavailable");
        market.close();
        market.refresh();
        assert market.quotes().isEmpty();
        // No real Copilot access: unavailable loopback endpoint must fall back to
        // a complete, validated Wiki snapshot, without claiming it is Copilot.
        try (StandaloneFlipperMarket fallback=new StandaloneFlipperMarket(fixture,System::currentTimeMillis,
                new CopilotPriceFeed(java.net.URI.create("http://127.0.0.1:1/")))) {
            fallback.priceSource=()->StandaloneFlipperConfig.PriceSource.FLIPPING_COPILOT;
            fallback.refresh();
            assert fallback.quote(42)!=null : "Wiki fallback when Copilot has no snapshot";
            assert fallback.status().contains("OSRS Wiki fallback") : fallback.status();
            assert fallback.ageSeconds()>=0;
        }
        try (StandaloneFlipperMarket strict = new StandaloneFlipperMarket(path -> {
            if ("latest".equals(path)) throw new AssertionError("Strict Copilot mode requested Wiki prices");
            return fixture.fetch(path);
        }, System::currentTimeMillis, new CopilotPriceFeed(java.net.URI.create("http://127.0.0.1:1/")))) {
            strict.priceSource=()->StandaloneFlipperConfig.PriceSource.COPILOT_ONLY;
            strict.refresh();
            assert strict.quote(42)==null : "Strict Copilot mode must not publish Wiki fallback";
        }
        System.out.println("Market interruption, invalid data, recovery, Copilot fallback and shutdown passed");
    }
}
