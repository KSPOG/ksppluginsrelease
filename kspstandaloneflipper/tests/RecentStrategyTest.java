package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.nio.file.*;
import java.util.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ResearchSignalTest.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.MarketTape.FIVE;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperConfig.Pricing.BALANCED;

public final class RecentStrategyTest {
    public static void main(String[] args) throws Exception {
        Path dir = Files.createTempDirectory("short-trials");
        var tape = new MarketTape(dir);
        for (int i = 0; i < 49; i++) {
            long now = NOW + i * FIVE;
            var data = List.of(quote(now, 1000, 1100, 6000));
            tape.recordLive(data, now);
            var trial = tape.strategies.items.get(42);
            assert trial.samples == Math.min(i + 1, 48);
            if (i < 47) assert trial.result(BALANCED) == null;
            else assert trial.result(BALANCED).passed == 3;
            if (i == 47) {
                tape = new MarketTape(dir);
                tape.recordLive(data, now);
                assert tape.strategies.status.contains("1 restored") : tape.strategies.status;
            }
        }
        try (var files = Files.list(dir.resolve("strategy-5m"))) {
            assert files.filter(p -> p.toString().endsWith(".gz")).count() == 48;
        }
        long last = NOW + 48 * FIVE;
        tape.recordLive(List.of(quote(last, 1000, 1100, 6000)), last + FIVE);
        assert tape.strategies.items.isEmpty();
        tape.recordLive(List.of(quote(last + 2*FIVE, 1000, 1100, 6000)), last + 2*FIVE);
        assert tape.strategies.items.get(42).samples == 1;
    }
}
