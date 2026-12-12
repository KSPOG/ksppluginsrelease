package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.io.IOException;
import java.nio.file.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ResearchSignalTest.NOW;

public final class JournalGuardTest {
    public static void main(String[] args) throws Exception {
        Path dir = Files.createTempDirectory("guard");
        var ledger = new StandaloneFlipperJournal(dir, "Player");
        var t = new Trade(42, "Rune", 100, 5, 8, 0);
        t.dispatched = true;
        t.observe(new Trade.Offer(42, 0, 100, 20, 5, 100, "BUYING"));
        ledger.save(t.snapshot());
        Path file;
        try (var files = Files.list(dir)) {
            file = files.filter(p -> p.toString().endsWith(".properties")).findFirst().orElseThrow();
        }
        byte[] original = Files.readAllBytes(file);
        var wrong = Trade.read(t.snapshot());
        wrong.cost--;
        try {
            ledger.save(wrong.snapshot(), t.snapshot());
            throw new AssertionError("Regressing spend accepted");
        } catch (IOException expected) {
            assert java.util.Arrays.equals(original, Files.readAllBytes(file));
        }
        for (int i = 0; i < 4; i++) {
            // A plain Properties reader silently accepts the last copy, leaving the digest unchanged.
            Files.writeString(file, "count=1\n", StandardOpenOption.APPEND);
            assert ledger.startup(new BuyLimits(), NOW).last.equals(t.snapshot());
            assert ledger.integrity().startsWith("Restored");
        }
        try (var files = Files.list(dir)) {
            assert files.filter(p -> p.toString().contains(".damaged-")).count() == 1;
        }
        try (var f = new java.io.RandomAccessFile(file.toFile(), "rw")) {
            f.setLength(StandaloneFlipperJournal.FILE_LIMIT + 1);
        }
        assert ledger.startup(new BuyLimits(), NOW).last.equals(t.snapshot());
        assert Files.size(file) < 10000;
    }
}
