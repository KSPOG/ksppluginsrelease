package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import com.google.gson.JsonParser;

import java.io.IOException;

public final class MarketRecoveryTest {
    public static void main(String[] args) {
        long now = System.currentTimeMillis() / 1000;
        int[] mode = {0};
        StandaloneFlipperMarket market =
                new StandaloneFlipperMarket(
                        path -> {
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
                        });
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
        market.close();
        market.refresh();
        assert market.quotes().isEmpty();
        System.out.println("Market interruption, invalid data, recovery and shutdown passed");
    }
}
