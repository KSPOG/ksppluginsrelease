package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.nio.file.*;
import java.util.Properties;

public final class StandaloneFlipperJournalTest {
    public static void main(String[] args) throws Exception {
        Path dir = Files.createTempDirectory("flipper-test");
        StandaloneFlipperJournal a = new StandaloneFlipperJournal(dir, "Alice");
        StandaloneFlipperJournal b = new StandaloneFlipperJournal(dir, "Bob");
        Properties p = new Properties();
        p.setProperty("state", "BUY_INTENT");
        p.setProperty("itemId", "42");
        a.save(p);
        a.save(p);
        if (!a.load().equals(p) || !b.load().isEmpty()) throw new AssertionError("isolation");
        Path file;
        try (java.util.stream.Stream<Path> paths = Files.list(dir)) {
            file =
                    paths.filter(x -> x.toString().endsWith(".properties"))
                            .findFirst()
                            .orElseThrow();
        }
        Properties raw = new Properties();
        try (java.io.InputStream in = Files.newInputStream(file)) {
            raw.load(in);
        }
        if (!"1".equals(raw.getProperty("count"))) throw new AssertionError("duplicate");
        p.setProperty("state", "BOUGHT");
        a.save(p);
        if (!a.load().equals(p) || !Files.exists(file.resolveSibling(file.getFileName() + ".bak")))
            throw new AssertionError("backup");
        Files.writeString(file, Files.readString(file).replace("BOUGHT", "SOLD"));
        try {
            a.load();
            throw new AssertionError("tamper accepted");
        } catch (java.io.IOException expected) {
        }
        // A pre-mirror installation has no commit receipt for this account.
        Path legacy = Files.createTempDirectory("legacy-flipper-test");
        a = new StandaloneFlipperJournal(legacy, "Alice");
        file = legacy.resolve(file.getFileName());
        Files.writeString(file, "itemId=42\nstate=BOUGHT\n");
        assert "LEGACY_REVIEW".equals(a.load().getProperty("certainty"));
        Files.writeString(file, "schema=2\ncount=9\n");
        try {
            a.load();
            throw new AssertionError("corruption accepted");
        } catch (java.io.IOException expected) {
        }
        System.out.println("Journal regression passed");
    }
}
