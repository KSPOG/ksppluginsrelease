package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.nio.file.Files;
import java.util.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ResearchSignalTest.NOW;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.SharedPaperBudgetTest.*;

public final class PaperMigrationTest {
    public static void main(String[] args) throws Exception {
        var dir = Files.createTempDirectory("legacy-wallet");
        var journal = new StandaloneFlipperJournal(dir, "Player");
        // Seed the former independent wallet format with 73 bids and 62 open holdings.
        var old = new AutoResearch(journal.automaticPaperDirectory());
        old.accept(rows(NOW, 1, 62), NOW);
        old.accept(rows(NOW+60000, 1, 62), NOW+60000);
        old.accept(rows(NOW+120000, 63, 73), NOW+120000);
        var original = old.snapshot;
        assert original.profiles.size() == 135;
        long cost = exposure(original);
        assert cost > 450762;
        var r = new Research();
        r.restore(journal);
        r.inventory(450762, 3);
        r.sampleAutomatic(rows(NOW+180000, 500, 10), false, Set.of(), NOW+180000);
        var migrated = r.automaticSnapshot();
        assert migrated.status.contains("73 bids • 62 held") : migrated.status;
        assert exposure(migrated) == cost && migrated.status.contains("0 free");
        assert migrated.profiles.get(1).samples == 2;
        assert migrated.profiles.get(500).wallet.requested == 0;
        r.sampleAutomatic(rows(NOW+240000, 1, 62), false, Set.of(), NOW+240000);
        var sold = r.automaticSnapshot().profiles.get(1);
        assert sold.wallet.count == 1 && sold.wallet.realized > 0;
        var resumed = new Research();
        resumed.restore(journal);
        resumed.inventory(450762, 3);
        resumed.sampleAutomatic(rows(NOW+300000, 500, 1), false, Set.of(), NOW+300000);
        assert resumed.automaticSnapshot().profiles.get(1).wallet.realized == sold.wallet.realized;
        assert resumed.automaticSnapshot().profiles.get(500).wallet.requested == 0;
        var other = new Research();
        other.restore(new StandaloneFlipperJournal(dir, "Other"));
        other.sampleAutomatic(rows(NOW+360000, 500, 1), false, Set.of(), NOW+360000);
        assert exposure(other.automaticSnapshot()) == 0;
    }
}
