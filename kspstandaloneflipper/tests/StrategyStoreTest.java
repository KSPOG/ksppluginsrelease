package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.nio.file.*;
import java.util.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ResearchSignalTest.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperConfig.Pricing.BALANCED;

public final class StrategyStoreTest {
    static StrategyBook book(int count) throws Exception {
        var w = new MarketTape.Window();
        w.series.put(42, StrategyEvaluationTest.samples().subList(48 - count, 48));
        return StrategyBook.update(Files.createTempDirectory("trial"), List.of(quote(NOW,1000,1100,6000)), w, NOW);
    }

    public static void main(String[] args) throws Exception {
        Path dir = Files.createTempDirectory("archive");
        var tape = new MarketTape(dir);
        var series = StrategyEvaluationTest.samples();
        for (var p : series) tape.record(List.of(quote(p.time, p.low, p.high, p.flow)), p.time);
        assert tape.strategies.items.get(42).result(BALANCED).selected == 0 : tape.strategies.status;
        var quotes = List.of(quote(NOW,1000,1100,6000));
        var restart = new MarketTape(dir);
        restart.record(quotes, NOW);
        assert restart.strategies.status.contains("1 restored") : restart.strategies.status;
        assert restart.strategies.describe(42).equals(tape.strategies.describe(42));
        Files.writeString(dir.resolve("strategy-v1.bin"), "truncated");
        var w = new MarketTape.Window();
        w.series.put(42, series);
        assert StrategyBook.update(dir, quotes, w, NOW).status.contains("Rebuilt");
        assert StrategyBook.update(dir, quotes, w, NOW).status.contains("1 restored");
        series.set(0, new MarketTape.Point(series.get(0).time,1000,1101,6000,5000));
        assert StrategyBook.update(dir, quotes, w, NOW).status.contains("0 restored");
        series.remove(39);
        var gap = StrategyBook.update(dir, quotes, w, NOW).items.get(42);
        assert gap.samples == 8 && gap.results.isEmpty();
        assert StrategyBook.update(dir, quotes, w, NOW - 1).items.isEmpty();
        assert StrategyBook.update(dir.resolve("missing"), quotes, w, NOW).items.isEmpty();
    }
}
