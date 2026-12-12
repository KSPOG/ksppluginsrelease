package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.nio.file.Files;
import java.util.List;
import java.util.Properties;

public final class DisconnectRecoveryTest {
    private static final long NOW = 1800000000000L;
    private static final long CASH = 384975;

    private static Trade purchase(int item, String name, int slot, int qty, int bid, long cost) {
        Trade t = new Trade(item, name, qty, bid, bid + 5, slot);
        t.dispatched = true;
        t.observe(new Trade.Offer(item, slot, qty, qty, bid, cost, "BOUGHT"));
        t.receiptStarted = NOW - 86400000;
        t.receiptWorld = 301;
        t.beginCollection(CASH);
        t.review("Collection unconfirmed");
        assert t.awaitingReceipt();
        return t;
    }

    private static StandaloneFlipperScript.View view() {
        var v = new StandaloneFlipperScript.View();
        v.capacity = 3;
        v.world = 301;
        v.coins = CASH;
        return v;
    }

    private static void runes() throws Exception {
        var dir = Files.createTempDirectory("disconnect-runes");
        var journal = new StandaloneFlipperJournal(dir, "Player");
        Trade chaos = purchase(562, "Chaos rune", 0, 1160, 99, 114840);
        Trade fire = purchase(554, "Fire rune", 1, 3683, 5, 18415);
        // Pre-upgrade rows have no per-receipt GP checkpoint.
        journal.save(chaos.snapshot());
        journal.save(fire.snapshot(), chaos.snapshot());
        var restart = journal.restore(new BuyLimits(), NOW);
        var book = new SlotBook(restart.trades.values());
        assert book.reserved == 133255 && book.open.size() == 2;
        var proof = restart.receipts;
        var v = view();
        assert !book.safeForEntry(v);
        assert proof.observe(book, v, NOW, 2) == null && !proof.sampling();
        v.inventory.put(562, 1159);
        assert proof.observe(book, v, NOW + 1000, 2) == null && !proof.sampling();
        v.inventory.put(562, 1160);
        v.coins++;
        assert proof.observe(book, v, NOW + 2000, 2) == null && !proof.sampling();
        v.coins--;
        assert proof.observe(book, v, NOW + 3000, 2) == null && proof.sampling();
        proof.clear();
        assert proof.observe(book, v, NOW + 4000, 2) == null;
        Trade first = proof.observe(book, v, NOW + 5000, 2);
        assert first.phase == Trade.Phase.HELD && first.id.equals(chaos.id);
        assert first.proceeds == 0 && first.outstanding() == 1160;
        Properties row = first.snapshot();
        proof.stage(chaos, first, row);
        journal.save(row, restart.last);
        restart = new StandaloneFlipperJournal(dir, "PLAYER").restore(new BuyLimits(), NOW);
        proof = restart.receipts;
        book = new SlotBook(restart.trades.values());
        v.inventory.put(554, 3683);
        v.offers.put(1, new Trade.Offer(fire.item, 1, 1, 0, 1, 0, "BUYING"));
        assert proof.observe(book, v, NOW + 6000, 2) == null && !proof.sampling();
        v.offers.put(1, new Trade.Offer(999, 1, 1, 0, 1, 0, "BUYING"));
        assert proof.observe(book, v, NOW + 7000, 2) == null;
        Trade second = proof.observe(book, v, NOW + 8000, 2);
        assert second.phase == Trade.Phase.HELD && second.id.equals(fire.id);
        row = second.snapshot();
        proof.stage(fire, second, row);
        journal.save(row, restart.last);
        restart = journal.restore(new BuyLimits(), NOW);
        book = new SlotBook(restart.trades.values());
        assert book.reserved == 133255 && book.open.size() == 2;
        assert restart.receipts.observe(book, v, NOW + 9000, 2) == null;
        assert !restart.receipts.sampling() && book.safeForEntry(v);
    }

    private static void movements() throws Exception {
        var journal = new StandaloneFlipperJournal(Files.createTempDirectory("gp-proof"), "Player");
        Trade pending = purchase(562, "Chaos rune", 0, 10, 100, 1000);
        journal.save(pending.snapshot());
        var proof = journal.restore(new BuyLimits(), NOW).receipts;
        Trade intent = new Trade(554, "Fire rune", 10, 5, 10, 1);
        intent.dispatched = true;
        intent.submissionCoins = CASH;
        journal.save(intent.snapshot());
        Trade bid = Trade.read(intent.snapshot());
        bid.observe(new Trade.Offer(554, 1, 10, 0, 5, 0, "BUYING"));
        Properties row = bid.snapshot();
        row.setProperty("gpBalance", Long.toString(CASH - 50));
        proof = proof.stage(intent, bid, row);
        journal.save(row);
        Trade collecting = Trade.read(bid.snapshot());
        collecting.observe(new Trade.Offer(554, 1, 10, 5, 5, 25, "CANCELLED_BUY"));
        collecting.beginCollection(CASH - 50);
        journal.save(collecting.snapshot());
        Trade held = Trade.read(collecting.snapshot());
        held.settle(5, CASH - 25);
        row = held.snapshot();
        row.setProperty("gpBalance", Long.toString(CASH - 25));
        proof.stage(collecting, held, row);
        journal.save(row);
        // Restore from the last checkpoint even when older intermediate rows are gone.
        var compact = new StandaloneFlipperJournal(Files.createTempDirectory("gp-compact"), "Player");
        compact.save(pending.snapshot());
        compact.save(row);
        for (var source : List.of(journal, compact)) {
            var restart = source.restore(new BuyLimits(), NOW);
            var book = new SlotBook(restart.trades.values());
            var v = view();
            v.inventory.put(562, 10);
            v.inventory.put(554, 5);
            proof = restart.receipts;
            assert proof.observe(book, v, NOW, 2) == null && !proof.sampling();
            v.coins -= 25;
            assert proof.observe(book, v, NOW + 1000, 2) == null;
            Trade result = proof.observe(book, v, NOW + 2000, 2);
            assert result.phase == Trade.Phase.HELD && result.coinsBefore == CASH;
        }
    }

    private static void saleCredit() {
        Trade pending = purchase(562, "Chaos rune", 0, 10, 100, 1000);
        Trade sale = purchase(554, "Fire rune", 1, 10, 5, 50);
        sale.phase = Trade.Phase.COLLECT_BUY;
        sale.receiptPhase = null;
        sale.settle(10, CASH);
        sale.beginSale(1, 100);
        sale.dispatched = true;
        sale.observe(new Trade.Offer(554, 1, 10, 10, 100, 1000, "SOLD"));
        sale.beginCollection(CASH);
        sale.review("Collection unconfirmed");
        var proof = new ReceiptRecovery();
        proof.replay(null, pending, pending.snapshot());
        proof.replay(null, sale, sale.snapshot());
        var v = view();
        v.inventory.put(562, 10);
        v.coins += 980;
        var book = new SlotBook(List.of(pending, sale));
        assert proof.observe(book, v, NOW, 2) == null;
        Trade sold = proof.observe(book, v, NOW + 1000, 2);
        assert sold.phase == Trade.Phase.COMPLETE && sold.net() == 930 && sold.tax == 20;
        var row = sold.snapshot();
        row.setProperty("gpBalance", Long.toString(v.coins));
        proof = proof.stage(sale, sold, row);
        book = new SlotBook(List.of(pending, sold));
        assert proof.observe(book, v, NOW + 2000, 2) == null;
        Trade stock = proof.observe(book, v, NOW + 3000, 2);
        assert stock.phase == Trade.Phase.HELD && stock.proceeds == 0;
    }

    private static void competingRefunds() {
        Trade a = purchase(562, "Chaos rune", 0, 10, 100, 990);
        Trade b = purchase(554, "Fire rune", 1, 10, 5, 40);
        var book = new SlotBook(List.of(a, b));
        var v = view();
        v.coins += 10;
        v.inventory.put(562, 10);
        v.inventory.put(554, 10);
        var proof = new ReceiptRecovery();
        proof.replay(null, a, a.snapshot());
        proof.replay(null, b, b.snapshot());
        assert proof.observe(book, v, NOW, 2) == null && !proof.sampling();
        assert proof.observe(book, v, NOW + 1000, 2) == null && !proof.sampling();
        a.cost = 0;
        assert !a.awaitingReceipt();
    }

    public static void main(String[] args) throws Exception {
        runes();
        movements();
        saleCredit();
        competingRefunds();
        System.out.println("Disconnect recovery, journal replay, GP movements and ambiguity passed");
    }
}
