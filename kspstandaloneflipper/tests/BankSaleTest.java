package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.nio.file.Files;
import java.util.List;

public final class BankSaleTest {
    private static final long NOW = 1800000000000L;

    private static StandaloneFlipperScript.View bank() {
        var v = new StandaloneFlipperScript.View();
        v.name = "Test";
        v.world = 302;
        v.capacity = 8;
        v.spaces = 2;
        v.coins = 4000;
        v.bank = 50000;
        v.bankEpoch = 7;
        v.freshBank = true;
        v.bankItems.put(558, 100L);
        v.inventory.put(444, 10);
        return v;
    }

    private static void conflicts() {
        var v = bank();
        BankSale row = new BankSale(v, 558, "Mind rune", null, 150, NOW);
        assert row.valid(v, SlotBook.EMPTY, 10, NOW);
        assert !row.valid(v, SlotBook.EMPTY, 0, NOW);
        assert !row.valid(v, SlotBook.EMPTY, 101, NOW);
        assert !row.valid(v, SlotBook.EMPTY, 10, NOW + 60001);
        v.name = "Other";
        assert !row.valid(v, SlotBook.EMPTY, 10, NOW);
        v = bank();
        v.world++;
        assert !row.valid(v, SlotBook.EMPTY, 10, NOW);
        v = bank();
        v.bankEpoch++;
        assert !row.valid(v, SlotBook.EMPTY, 10, NOW);
        v = bank();
        v.bankItems.put(558, 101L);
        assert !row.valid(v, SlotBook.EMPTY, 10, NOW);
        v = bank();
        v.spaces = 1;
        assert !row.valid(v, SlotBook.EMPTY, 10, NOW);
        v = bank();
        v.coins = Integer.MAX_VALUE;
        assert !row.valid(v, SlotBook.EMPTY, 10, NOW);
        v = bank();
        v.inventory.put(558, 1);
        assert !row.valid(v, SlotBook.EMPTY, 10, NOW);
        v = bank();
        v.offers.put(3, new Trade.Offer(558, 3, 5, 0, 100, 0, "BUYING"));
        assert !row.valid(v, SlotBook.EMPTY, 10, NOW);
        v.offers.put(3, new Trade.Offer(123, 3, 5, 0, 100, 0, "BUYING"));
        assert row.valid(v, SlotBook.EMPTY, 10, NOW);
        v.freshBank = false;
        assert !row.valid(v, SlotBook.EMPTY, 10, NOW);
    }

    private static void sale() throws Exception {
        var dir = Files.createTempDirectory("bank-sale");
        var journal = new StandaloneFlipperJournal(dir, "Test");
        var v = bank();
        BankSale row = new BankSale(v, 558, "Mind rune", null, 150, NOW);
        Trade intent = row.intent(10, NOW);
        journal.save(intent.snapshot());
        var state = new StandaloneFlipperJournal(dir, "Test").restore(new BuyLimits(), NOW);
        var book = new SlotBook(state.trades.values());
        assert book.reserved == 0 && !row.valid(v, book, 10, NOW);
        var selected = new BankSale(v, 558, "Mind rune", intent, 150, NOW);
        assert selected.valid(v, book, 10, NOW);
        assert !selected.valid(v, book, 9, NOW);
        var checks = new BankReceipts();
        v.inventory.put(558, 10);
        assert checks.observe(book, v, state.receipts, NOW, 2) == null && !checks.sampling();
        v.bankItems.put(558, 90L);
        assert checks.observe(book, v, state.receipts, NOW + 1000, 2) == null && checks.sampling();
        Trade t = checks.observe(book, v, state.receipts, NOW + 2000, 2);
        assert t != null && t.phase == Trade.Phase.HELD && t.outstanding() == 10;
        assert t.purchased == 0 && t.cost == 0 && ProfitDashboard.estimate(t) == null;
        assert !t.permits(149, 99999) && t.permits(150, 0);
        assert !selected.valid(v, book, 10, NOW + 2000);
        t.beginSale(1, 150);
        t.dispatched = true;
        Trade cancelled = Trade.read(t.snapshot());
        cancelled.observe(new Trade.Offer(558, 1, 10, 4, 150, 600, "CANCELLED_SELL"));
        cancelled.beginCollection(4000);
        cancelled.settle(6, 4588, 2);
        assert cancelled.phase == Trade.Phase.ARCHIVED && cancelled.proceeds == 588;
        assert cancelled.outstanding() == 6 && History.row(cancelled)[13] == null;
        var sale = new Trade.Offer(558, 1, 10, 10, 150, 1500, "SOLD");
        t.observe(sale);
        t.beginCollection(4000);
        assert t.sameCollection(sale);
        t.receiptStarted = NOW + 3000;
        t.receiptWorld = 302;
        t.settle(0, 4000);
        assert t.awaitingReceipt();
        journal.save(t.snapshot());
        state = journal.restore(new BuyLimits(), NOW + 4000);
        v.inventory.remove(558);
        v.coins += 1470;
        book = new SlotBook(state.trades.values());
        assert state.receipts.observe(book, v, NOW + 5000, 2) == null;
        Trade done = state.receipts.observe(book, v, NOW + 6000, 2);
        assert done != null && done.phase == Trade.Phase.ARCHIVED && done.proceeds == 1470;
        journal.save(done.snapshot());
        BuyLimits limits = new BuyLimits();
        var rows = journal.history(limits, NOW + 7000).values();
        assert limits.remaining(558, 100, NOW + 7000) == 100;
        assert new Ranking(rows).itemRows().length == 0 && new SlotBook(rows).open.isEmpty();
        var stats = new History.Stats(rows, 0);
        assert stats.count == 0 && stats.net == 0 && stats.bankSales == 1470;
        assert History.row(done)[13] == null && History.row(done)[29].equals(10);
        assert new ProfitDashboard.Snapshot(rows).profit.length == 1;
        assert v.inventory.get(444) == 10;
    }

    public static void main(String[] args) throws Exception {
        conflicts();
        sale();
        ExchangeAccess access = new ExchangeAccess();
        for (var target : List.of(ExchangeAccess.Target.CLERK, ExchangeAccess.Target.BANK)) {
            assert access.request(target, NOW);
            assert !access.request(target, NOW + 1000);
            assert access.request(target, NOW + 2500);
            assert !access.request(target, NOW + 5000);
            assert access.request(target, NOW + 7500);
            assert !access.request(target, NOW + 60000);
            access.arrived(target);
            assert access.request(target, NOW + 61000);
        }
        assert access.request(ExchangeAccess.Target.WALK, NOW);
        assert !access.request(ExchangeAccess.Target.WALK, NOW + 14999);
        System.out.println("Bank sale identity, interrupted receipt, manual offers, accounting and retry bounds passed");
    }
}
