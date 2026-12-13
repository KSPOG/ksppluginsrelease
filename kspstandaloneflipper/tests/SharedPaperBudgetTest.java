package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.*;
import java.nio.file.Files;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ResearchSignalTest.NOW;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperMarket.Quote;

public final class SharedPaperBudgetTest {
    static List<Quote> rows(long time, int first, int count) {
        List<Quote> result = new ArrayList<>();
        for (int id = first; id < first + count; id++)
            result.add(new Quote(id, "Item " + id, false, 50000, 100, 150, 1000000,
                    time/1000, time/1000, 0, 47, 47));
        return result;
    }

    static long exposure(AutoResearch.Snapshot snapshot) {
        return snapshot.profiles.values().stream().mapToLong(p ->
                (long) (p.wallet.held + p.wallet.requested) * p.wallet.bid).sum();
    }

    public static void main(String[] args) throws Exception {
        var b = new PaperBudget.Balance(450762, 3, 10);
        assert b.fresh(10).coins == 450762 && b.fresh(15_000_000_011L).coins == -1;
        assert new PaperBudget.Balance(1L + Integer.MAX_VALUE, 3, 0).coins == -1;
        for (int slots : new int[]{3, 8}) {
            var dir = Files.createTempDirectory("shared-gp");
            var journal = new StandaloneFlipperJournal(dir, "Player");
            var r = new Research();
            r.restore(journal);
            r.startPaper(558, 12345);
            r.sample(NOW, 450762, 9000000, 18290);
            r.sampleAutomatic(rows(NOW,1,16), true, Set.of(), NOW);
            assert exposure(r.automaticSnapshot()) == 0;
            r.inventory(450762, slots);
            r.sampleAutomatic(rows(NOW+60000,1,16), true, Set.of(), NOW+60000);
            var first = r.automaticSnapshot();
            long cost = exposure(first);
            assert cost <= 450762 && cost > 450762 - slots * 104 : cost;
            assert first.profiles.values().stream().filter(PaperBudget::active).count() == slots;
            assert first.profiles.values().stream().mapToLong(p -> p.wallet.cash).sum() == cost;
            assert r.paper().contains("Virtual GP 12345");
            var restart = new Research();
            restart.restore(journal);
            restart.inventory(100, slots);
            // Missing quotes cannot release reservations, including after a restart.
            restart.sampleAutomatic(rows(NOW+120000,100,10),true,Set.of(),NOW+120000);
            assert exposure(restart.automaticSnapshot()) == cost;
            restart.inventory(-1, slots);
            restart.sampleAutomatic(rows(NOW+180000,1,16),true,Set.of(),NOW+180000);
            assert exposure(restart.automaticSnapshot()) == cost;
            restart.inventory(450762, slots);
            restart.sampleAutomatic(rows(NOW+240000,1,16),true,Set.of(),NOW+240000);
            assert restart.automaticSnapshot().profiles.values().stream()
                    .filter(p -> p.wallet.held > 0).count() == slots;
            restart.inventory(0, slots);
            restart.sampleAutomatic(rows(NOW+300000,1,16),true,Set.of(),NOW+300000);
            var settled = restart.automaticSnapshot();
            assert settled.profiles.values().stream().mapToLong(p -> p.wallet.realized).sum() > 0;
            // Participation limits leave a partial sale on the larger F2P allocations.
            assert exposure(settled) < cost;
            if (slots == 3) assert exposure(settled) > 0;
            restart.sampleAutomatic(rows(NOW+360000,1,16),true,Set.of(),NOW+360000);
            assert exposure(restart.automaticSnapshot()) == 0;
            assert restart.paper().contains("Virtual GP 12345");
        }
    }
}
