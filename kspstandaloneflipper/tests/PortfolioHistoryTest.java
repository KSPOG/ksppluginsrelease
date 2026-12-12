package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.nio.file.Files;
import java.util.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.MarketTape.HOUR;

public final class PortfolioHistoryTest {
    static final long NOW = 1800000000000L;

    static StandaloneFlipperMarket.Quote quote(int id, int price, long time) {
        return new StandaloneFlipperMarket.Quote(id, "Item " + id, false, 500, price, price + 10,
                10000, time / 1000, time / 1000, 0, 8, 8);
    }

    static PortfolioHistory history() throws Exception {
        var dir = Files.createTempDirectory("portfolio-history");
        var tape = new MarketTape(dir);
        for (int i = 12; i >= 0; i--) {
            long time = NOW - i * HOUR;
            int shift = i % 2 * 10;
            var quotes = new ArrayList<>(List.of(quote(1, 100 + shift, time),
                    quote(2, 100 + shift, time), quote(3, 100 - shift, time), quote(4, 100, time)));
            if (i != 5) quotes.add(quote(5, 100 + shift, time));
            tape.record(quotes, time);
            if (i == 1) assert tape.portfolio.correlation(1, 2, time) == null;
        }
        // Reload the same persisted UTC buckets. Do not sample the new prices twice.
        var restart = new MarketTape(dir);
        restart.record(List.of(quote(1, 500, NOW), quote(2, 3, NOW)), NOW);
        assert restart.portfolio.correlation(1, 2, NOW) > .999;
        return tape.portfolio;
    }

    public static void main(String[] args) throws Exception {
        var h = history();
        assert h.correlation(1, 2, NOW) > .999;
        assert h.correlation(1, 3, NOW) < -.999;
        assert h.correlation(1, 4, NOW) == null;
        assert h.correlation(1, 5, NOW) == null;
        assert h.correlation(1, 2, NOW + 2 * HOUR) == null;
        assert h.correlation(1, 2, NOW - 1) == null;
        assert h.correlation(1, 99, NOW) == null;
    }
}
