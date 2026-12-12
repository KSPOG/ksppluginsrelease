package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import static net.runelite.client.plugins.microbot.kspstandaloneflipper.OrphanRecovery.Action.*;

import java.nio.file.Files;
import java.util.List;
import java.util.Properties;

public final class SharedRefundTest {
    private static final long NOW = 1800000000000L;
    private static final long START = 39821443;
    private static final int WORLD = 302;

    private static Trade bid(int id, String name, int qty, int buy, int slot) {
        Trade t = new Trade(id, name, qty, buy, buy + 4, slot);
        t.created = t.updated = NOW - 30000;
        t.dispatched = true;
        t.phase = Trade.Phase.BUYING;
        return t;
    }

    private static StandaloneFlipperScript.View view(long coins) {
        StandaloneFlipperScript.View v = new StandaloneFlipperScript.View();
        v.name = "Test";
        v.world = WORLD;
        v.capacity = 8;
        v.coins = coins;
        return v;
    }

    private static OrphanRecovery inspect(SlotBook book, Properties evidence,
            StandaloneFlipperScript.View v) {
        Trade t = book.open.get(0);
        OrphanRecovery proof = new OrphanRecovery(t, v.name, v.world, NOW, 0, 1000000);
        proof.monitor(book, v.coins, evidence);
        assert proof.observe(t, v, NOW, false, false, false) == OPEN_GE;
        assert proof.observe(t, v, NOW + 1000, true, false, false) == WAIT;
        assert proof.observe(t, v, NOW + 2000, true, false, false) == WAIT;
        assert proof.observe(t, v, NOW + 4000, true, false, false) == CLOSE_GE;
        assert proof.observe(t, v, NOW + 5000, false, false, false) == OPEN_BANK;
        v.bank = START;
        assert proof.observe(t, v, NOW + 6000, false, true, false) == WAIT;
        assert proof.observe(t, v, NOW + 7000, false, true, true) == WAIT;
        assert proof.observe(t, v, NOW + 8000, false, true, true) == WAIT;
        return proof;
    }

    public static void main(String[] args) throws Exception {
        var dir = Files.createTempDirectory("shared-refund");
        var journal = new StandaloneFlipperJournal(dir, "Test");
        var trades = List.of(bid(558, "Mind rune", 10692, 2, 7),
                bid(557, "Earth rune", 16993, 4, 5), bid(21820, "Revenant ether", 1460, 171, 3));
        RebidLedger ledger = new RebidLedger();
        long gp = START;
        ledger.observe(SlotBook.EMPTY, WORLD, gp, NOW, 0);
        for (Trade t : trades) {
            t.submissionCoins = gp;
            gp -= SlotBook.exposure(t);
            ledger.debit(t, gp);
            Properties row = t.snapshot();
            ledger.checkpoint(row);
            journal.save(row);
        }
        for (Trade t : trades) {
            t.review(OrphanRecovery.MISSING);
            journal.save(t.snapshot());
        }
        SlotBook book = new SlotBook(trades);
        assert book.reserved == 339016;
        Properties evidence = journal.refundEvidence(book, WORLD, journal.load());
        assert new RefundGroup(book, evidence, WORLD, START).matches.size() == 3;
        assert new RefundGroup(book, evidence, WORLD + 1, START).matches.isEmpty();
        assert new RefundGroup(book, new Properties(), WORLD, START).matches.isEmpty();
        assert new RefundGroup(book, evidence, WORLD, START - 1).matches.isEmpty();
        Trade first = trades.get(0);
        // Rotating the scheduler must not replace the anchor halfway through a check.
        var rotation = view(START);
        var pinned = inspect(book, evidence, rotation);
        assert book.next(rotation, NOW, 15, false, 1) != first;
        assert pinned.target(book) == first && !pinned.current(new SlotBook(trades));
        assert pinned.observe(first, rotation, NOW + 10000, false, true, true) == ARCHIVE;
        rotation.bankItems.put(first.item, 1L);
        assert pinned.observe(first, rotation, NOW + 10100, false, true, true) == MANUAL;
        var request = new History.ArchiveRequest(first.id, 0);
        assert StandaloneFlipperScript.archiveRejection(request, first, rotation, false) != null;
        rotation.bankItems.clear();
        assert StandaloneFlipperScript.archiveRejection(request, first, rotation, true) != null;
        assert StandaloneFlipperScript.archiveRejection(request, first, rotation, false) == null;
        for (int conflict = 0; conflict < 5; conflict++) {
            var v = view(conflict == 0 ? 0 : gp + 21384);
            if (conflict == 1) v.bankItems.put(first.item, 5L);
            if (conflict == 2) v.inventory.put(first.item, 5);
            if (conflict == 3) v.occupied.add(first.item);
            var proof = inspect(book, evidence, v);
            if (conflict == 4) v.coins++;
            assert proof.observe(first, v, NOW + 10000, false, true, true) == MANUAL;
        }
        // Only Earth refunded initially. Replaying the same GP after restart must release nothing.
        long coins = gp + 67972;
        for (int i = 0; i < 3; i++) {
            var v = view(coins);
            Trade anchor = book.open.get(0);
            var proof = inspect(book, evidence, v);
            assert proof.observe(anchor, v, NOW + 10000, false, true, true) == ARCHIVE;
            Trade resolved = Trade.read(proof.selected(anchor).snapshot());
            if (i == 0) assert resolved.item == 557;
            proof.archive(resolved);
            Properties row = resolved.snapshot();
            proof.group().checkpoint(row, book, resolved, WORLD);
            journal.save(row, journal.load());
            journal = new StandaloneFlipperJournal(dir, "Test");
            var restored = journal.history();
            book = new SlotBook(restored.values());
            assert new History.Stats(restored.values(), 0).count == 0;
            evidence = journal.refundEvidence(book, WORLD, journal.load());
            if (i == 0) {
                assert book.reserved == 271044;
                assert new RefundGroup(book, evidence, WORLD, coins).matches.isEmpty();
                coins = START;
            }
        }
        assert book.reserved == 0 && book.open.isEmpty();
        Trade equal = bid(999, "Equal", 10692, 2, 0);
        equal.submissionCoins = START;
        equal.review(OrphanRecovery.MISSING);
        SlotBook tied = new SlotBook(List.of(first, equal));
        Properties tiedRow = new Properties();
        tiedRow.setProperty("reviewWorld", "302");
        tiedRow.setProperty("reviewBalance", "100");
        tiedRow.setProperty("reviewDebits", String.join(",", new java.util.TreeSet<>(List.of(first.id, equal.id))));
        assert new RefundGroup(tied, tiedRow, WORLD, 21484).reason.contains("Ambiguous");
        assert new RefundGroup(tied, tiedRow, WORLD, 42868).matches.size() == 2;
        System.out.println("Shared refunds, independent releases, stock conflicts and replay passed");
    }
}
