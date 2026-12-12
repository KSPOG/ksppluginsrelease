package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.nio.file.*;
import java.util.List;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.AutonomousResearchTest.*;

public final class ResearchStoreTest {
    public static void main(String[] args) throws Exception {
        Path dir = Files.createTempDirectory("auto-restart");
        var first = new AutoResearch(dir);
        first.accept(List.of(quote(42, NOW, 100, 150)), NOW);
        var original = first.snapshot;
        assert original.profiles.get(42).wallet.requested == 100;
        first.accept(List.of(quote(42, NOW+5000, 100, 150)), NOW+5000);
        assert first.snapshot == original;
        for (int i = 1; i <= 2; i++) {
            long t = NOW + i * 60000;
            var resumed = new AutoResearch(dir);
            resumed.accept(List.of(quote(42, t, 100, 150)), t);
            var p = resumed.snapshot.profiles.get(42);
            assert p != null && p.samples == i + 1 : resumed.snapshot.status;
            if (i == 1) assert p.wallet.held == 5 && p.wallet.realized == 0;
            else assert p.wallet.count == 1 && p.wallet.realized == 5 * (146 - 104 - 2) : p.wallet;
        }
        assert original.profiles.get(42).samples == 1;
        var peer = new AutoResearch(dir);
        peer.accept(List.of(quote(42, NOW+121000, 100, 150)), NOW+121000);
        assert peer.snapshot.profiles.get(42).samples == 3;
        Files.writeString(dir.resolve("profiles.tmp"), "unpublished");
        Files.writeString(dir.resolve("profiles.gz"), "truncated");
        var restored = new AutoResearch(dir);
        restored.accept(List.of(quote(42, NOW+180000, 100, 150)), NOW+180000);
        assert !Files.exists(dir.resolve("profiles.tmp"));
        assert restored.snapshot.status.contains("Recovered") : restored.snapshot.status;
        assert restored.snapshot.profiles.get(42).wallet.count == 1;
        for (String file : List.of("profiles.gz", "previous.gz")) Files.writeString(dir.resolve(file), "bad");
        restored.accept(List.of(quote(42, NOW+240000, 100, 150)), NOW+240000);
        assert restored.snapshot.status.contains("paused");
        assert Files.readString(dir.resolve("profiles.gz")).equals("bad");
    }
}
