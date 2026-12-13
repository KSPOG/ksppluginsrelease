package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.nio.file.*;
import java.nio.channels.FileChannel;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.RiskModelTest.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ResearchSignalTest.NOW;

public final class RiskStoreTest {
    public static void main(String[] args) throws Exception {
        var empty = Files.createTempDirectory("risk-empty-fallback");
        var emptyTape = new MarketTape(empty);
        assert emptyTape.fallbackRisk(batch(NOW, 0), NOW, NOW / 1000 - 300) == RiskModel.EMPTY;
        assert Files.notExists(empty.resolve("risk-v1.bin"));
        var dir = Files.createTempDirectory("risk-store");
        var tape = new MarketTape(dir);
        tape.risk(batch(NOW, 0), NOW, false);
        long now = NOW + STEP;
        var crash = tape.risk(batch(now, 8), now, false);
        assert crash.market.percent == 0 && crash.percent(1) == 0;
        var file = dir.resolve("risk-v1.bin");
        byte[] before = Files.readAllBytes(file);
        now += STEP;
        var restart = new MarketTape(dir);
        assert restart.risk(batch(now, 0), now, true).market.percent == 0;
        assert java.util.Arrays.equals(before, Files.readAllBytes(file));
        try (var channel = FileChannel.open(dir.resolve("risk.lock"), StandardOpenOption.WRITE);
                var lock = channel.lock()) {
            var busy = restart.risk(batch(now, 0), now, false);
            assert busy.market.percent == 0 && busy.status.contains("unavailable");
        }
        assert java.util.Arrays.equals(before, Files.readAllBytes(file));
        for (int i = 0; i < 3; i++, now += STEP) {
            var restored = new MarketTape(dir).risk(batch(now, 0), now, false);
            assert restored.market.percent == (i == 2 ? 25 : 0);
            assert restored.percent(1) == restored.market.percent;
        }
        Files.writeString(file, "broken");
        var reset = restart.risk(batch(now, 0), now, false);
        assert reset.market.percent == 0 && Files.readString(dir.resolve("risk-v1.bad")).equals("broken");
        assert restart.risk(batch(now, 0), now, true).market.percent == 0;
        assert restart.risk(batch(NOW, 0), NOW, false).status.contains("unavailable");
    }
}
