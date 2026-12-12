package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import static net.runelite.client.plugins.microbot.kspstandaloneflipper.OrphanRecovery.Action.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperScript.archiveRejection;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

public final class LegacyRecoveryTest {
    public static void main(String[] args) throws Exception {
        Properties row = new Properties();
        try (java.io.InputStream in =
                Files.newInputStream(Path.of("tests/steel-v201.properties"))) {
            row.load(in);
        }
        assert !row.getProperty("trade").contains("openingCapital");
        assert !row.getProperty("trade").contains("submissionCoins");
        Path dir = Files.createTempDirectory("legacy201");
        StandaloneFlipperJournal journal = new StandaloneFlipperJournal(dir, "Test");
        journal.save(row);
        Trade t = Trade.read(journal.load());
        assert OrphanRecovery.legacy(t);
        assert t.requested * t.buy == 98625 && 370973 - t.requested * t.buy == 272348;
        long now = t.updated + 801000;
        StandaloneFlipperScript.View v = new StandaloneFlipperScript.View();
        v.capacity = 3;
        v.name = "Test";
        v.world = 301;
        v.coins = 370973;
        OrphanRecovery auto = new OrphanRecovery(t, v.name, v.world, now, 0, 1000000);
        assert auto.observe(t, v, now, true, false, false) == MANUAL;
        History.ArchiveRequest ok = new History.ArchiveRequest(t.id, 370973);
        assert archiveRejection(ok, t, v, false).contains("Enable");
        assert archiveRejection(new History.ArchiveRequest(t.id, 0), t, v, true)
                .contains("required");
        assert archiveRejection(new History.ArchiveRequest("stale", 370973), t, v, true) != null;
        assert archiveRejection(new History.ArchiveRequest(t.id, 272348), t, v, true)
                .contains("370973");
        v.coins = 272348;
        assert archiveRejection(ok, t, v, true).contains("272348");
        v.coins = 370973;
        t.submissionCoins = 400000;
        assert archiveRejection(ok, t, v, true).contains("override");
        t.submissionCoins = 0;
        v.occupied.add(999);
        assert archiveRejection(ok, t, v, true) == null;
        v.occupied.add(t.item);
        assert archiveRejection(ok, t, v, true).contains("Matching");
        v.occupied.clear();
        assert archiveRejection(ok, t, v, true) == null;
        for (boolean conflict : new boolean[] {true, false}) {
            OrphanRecovery proof =
                    new OrphanRecovery(t, v.name, v.world, now, 100, 100000, ok.originalGP);
            assert proof.observe(t, v, now, true, false, false) == WAIT;
            assert proof.observe(t, v, now + 1500, true, false, false) == WAIT;
            assert proof.observe(t, v, now + 3000, true, false, false) == CLOSE_GE;
            assert proof.observe(t, v, now + 4000, false, false, false) == OPEN_BANK;
            v.bank = 0;
            assert proof.observe(t, v, now + 5000, false, true, false) == WAIT;
            assert proof.observe(t, v, now + 6000, false, true, true) == WAIT;
            assert proof.observe(t, v, now + 8000, false, true, true) == WAIT;
            if (conflict) {
                v.bankItems.put(t.item, 1L);
                assert proof.observe(t, v, now + 9000, false, true, true) == MANUAL;
                v.bankItems.clear();
                assert proof.observe(t, v, now + 10000, false, true, true) == MANUAL;
                assert Trade.read(journal.load()).phase == Trade.Phase.REVIEW;
                continue;
            }
            assert proof.observe(t, v, now + 9000, false, true, true) == ARCHIVE;
            assert proof.observe(t, v, now + 9100, false, true, true) == ARCHIVE;
            proof.archive(t);
        }
        assert archiveRejection(ok, t, v, true) != null;
        t.updated = now + 9100;
        journal.save(t.snapshot(), row);
        Trade saved = Trade.read(new StandaloneFlipperJournal(dir, "Test").load());
        assert saved.phase == Trade.Phase.ARCHIVED && saved.id.equals(ok.id);
        assert saved.reason.contains("User confirmed original GP 370973");
        assert saved.reason.contains(OrphanRecovery.MISSING);
        assert saved.cooldownUntil(15) == t.updated + 900000;
        assert saved.submissionCoins == 0 && saved.openingCapital == 0;
        System.out.println(
                "v2.0.1 serializer fixture, dashboard confirmation, GP, bank and archive replay"
                    + " passed");
    }
}
