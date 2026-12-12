package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.nio.file.*;
import java.util.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.MarketTape.HOUR;

public final class MarketTapeTest {
    private static StandaloneFlipperMarket.Quote quote(int id, int price, long time) {
        return new StandaloneFlipperMarket.Quote(id, "Item", false, 100, price, price + 10, 500,
                time / 1000, time / 1000, 0, 1, 1);
    }

    public static void main(String[] args) throws Exception {
        long now = 1800000000000L;
        Path dir = Files.createTempDirectory("market-history");
        var tape = new MarketTape(dir);
        tape.record(List.of(quote(1, 90, now - 800*HOUR)), now - 800*HOUR);
        for (int i = 29; i >= 0; i--) {
            long time = now - i * HOUR;
            int price = i == 0 ? 240 : 100 + i % 4;
            tape.record(List.of(quote(1, price, time), quote(2, price, time),
                    quote(3, 10, time - HOUR)), time);
            new MarketTape(dir).record(List.of(quote(1, 1, time)), time);
        }
        var window = new MarketTape(dir).read(Set.of(1, 2, 3), now);
        assert window.get(1).size() == 30 && window.get(3).isEmpty();
        assert window.get(1).get(29).low == 240;
        assert MarketTape.summary(window.get(1), 24, now).contains("24 samples");
        assert MarketTape.summary(window.get(1), 168, now).contains("ANOMALY");
        assert MarketTape.summary(window.get(1), 720, now).contains("30 samples");
        assert MarketTape.correlation(window.get(1), window.get(2)) > .999;
        assert MarketTape.correlation(window.get(1), window.get(3)) == null;
        assert !Files.exists(dir.resolve((now / HOUR - 800) + ".gz"));
        Path latest = dir.resolve(now / HOUR + ".gz");
        byte[] bytes = Files.readAllBytes(latest);
        Files.write(latest, Arrays.copyOf(bytes, bytes.length - 4));
        window = tape.read(Set.of(1), now);
        assert window.damaged == 1 && window.get(1).size() == 29;
    }
}
