package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.nio.file.*;
import java.util.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.AutonomousResearchTest.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.AutoResearch.*;

public final class DiscoveryRetentionTest {
    public static void main(String[] args) throws Exception {
        Path dir = Files.createTempDirectory("full-profiles");
        var store = new ResearchStore(dir);
        for (int batch = 0; batch <= LIMIT / BATCH; batch++) {
            var quotes = new ArrayList<StandaloneFlipperMarket.Quote>();
            long now = NOW + batch * INTERVAL;
            for (int i = 1; i <= BATCH; i++)
                quotes.add(quote(batch * BATCH + i, now, 100, 150));
            Snapshot view = store.update(quotes, now, NOW);
            assert view.profiles.size() == Math.min(LIMIT, (batch + 1) * BATCH);
            assert !view.status.contains("Recovered");
        }
        long next = NOW + (LIMIT / BATCH + 1) * INTERVAL;
        Snapshot view = new ResearchStore(dir).update(List.of(), next, next);
        assert view.profiles.size() == LIMIT && !view.profiles.containsKey(1);
        assert view.profiles.containsKey(LIMIT + BATCH);
        try (var files = Files.list(dir)) {
            assert files.count() == 3; // current, previous, lock
        }
        long stamp = (next + RETENTION) / 1000;
        var degraded = new StandaloneFlipperMarket.Quote(1, "Example", false, 50, 100, 150, 100,
                stamp, stamp, 0, 0, 0, MarketAnalysis.fiveMinuteOnly(100, 150, 100, 150, 100, 100));
        assert store.update(List.of(degraded), next + RETENTION, next).profiles.isEmpty();
    }
}
