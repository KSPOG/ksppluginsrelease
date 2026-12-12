package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.nio.file.Files;

public final class BankIntegrityTest {
    private static StandaloneFlipperScript.View bank(int epoch, long coins, long stock) {
        var v = new StandaloneFlipperScript.View();
        v.name = "Test";
        v.capacity = 8;
        v.world = 302;
        v.bank = coins;
        v.bankItems.put(558, stock);
        v.coins = 4000;
        v.freshBank = true;
        v.bankEpoch = epoch;
        return v;
    }

    private static Trade receipt(boolean buy, BankReceipts checks) {
        Trade t = new Trade(558, "Mind rune", 10, 100, 150, 0);
        t.dispatched = true;
        t.submissionCoins = 5000;
        if (!buy) {
            t.purchased = 10;
            t.cost = 1000;
            t.phase = Trade.Phase.SELLING;
        }
        var offer = new Trade.Offer(558, 0, 10, buy ? 6 : 10, buy ? 100 : 150,
                buy ? 600 : 1500, buy ? "CANCELLED_BUY" : "SOLD");
        t.observe(offer);
        var before = bank(7, 10000, 50);
        before.offers.put(0, offer);
        checks.remember(before, 1000);
        t.receiptStarted = 2000;
        t.receiptWorld = 302;
        t.beginCollection(4000);
        var ge = bank(7, -1, 0);
        ge.freshBank = false;
        checks.remember(ge, 2000);
        checks.capture(t, ge, 2000);
        assert t.bankCoinsBefore == 10000 && t.bankStockBefore == 50;
        t.review("Collection unconfirmed");
        assert t.awaitingReceipt();
        return t;
    }

    private static void recover(boolean buy) throws Exception {
        var checks = new BankReceipts();
        var journal = new StandaloneFlipperJournal(Files.createTempDirectory("bank"), "Test");
        Trade t = receipt(buy, checks);
        journal.save(t.snapshot());
        var state = journal.restore(new BuyLimits(), 3000);
        var book = new SlotBook(state.trades.values());
        var after = bank(8, buy ? 10400 : 11470, buy ? 56 : 50);
        var conflict = bank(8, after.bank, buy ? 55 : 50);
        if (!buy) conflict.coins++;
        assert checks.observe(book, conflict, state.receipts, 2500, 0) == null && !checks.sampling();
        conflict = bank(8, after.bank, buy ? 56 : 50);
        conflict.world++;
        assert checks.observe(book, conflict, state.receipts, 2600, 0) == null && !checks.sampling();
        after.freshBank = false;
        assert checks.observe(book, after, state.receipts, 3000, 0) == null && !checks.sampling();
        after.freshBank = true;
        after.bank++;
        assert checks.observe(book, after, state.receipts, 4000, 0) == null;
        after.bank--;
        after.occupied.add(558);
        assert checks.observe(book, after, state.receipts, 5000, 0) == null && !checks.sampling();
        after.occupied.clear();
        // A manual offer reused the old slot during a disconnect. A matching item
        // elsewhere still blocks verification. Research state must never count as a receipt.
        after.offers.put(0, new Trade.Offer(999, 0, 1, 0, 20, 0, "BUYING"));
        after.occupied.add(999);
        after.offers.put(2, new Trade.Offer(558, 2, 1, 0, 20, 0, "BUYING"));
        assert checks.observe(book, after, state.receipts, 5500, 0) == null && !checks.sampling();
        after.offers.remove(2);
        var research = new Research();
        research.restore(journal);
        research.startPaper(new int[]{558, 999}, 10000);
        research.sample(5600, after.coins, after.bank, book.managedExposure);
        state = journal.startup(new BuyLimits(), 5700);
        book = new SlotBook(state.trades.values());
        assert book.reserved > 0 && state.last.equals(t.snapshot());
        assert checks.observe(book, after, state.receipts, 6000, 0) == null;
        after.bankEpoch++;
        assert checks.observe(book, after, state.receipts, 7000, 0) == null;
        Trade result = checks.observe(book, after, state.receipts, 8000, 0);
        assert result != null && result.bankReceipt;
        journal.save(result.snapshot(), state.last);
        state = journal.restore(new BuyLimits(), 9000);
        book = new SlotBook(state.trades.values());
        assert checks.observe(book, after, state.receipts, 9000, 0) == null;
        if (buy) {
            assert result.bankedStock && result.phase == Trade.Phase.REVIEW;
            assert book.reserved == 600 && result.proceeds == 0;
            assert book.safeForEntry(after) && book.next(after, 10000, 15, true, 0) == null;
            after.inventory.put(558, 6);
            assert checks.observe(book, after, state.receipts, 10000, 0) == null && !checks.sampling();
            after.bankItems.put(558, 50L);
            assert checks.observe(book, after, state.receipts, 11000, 0) == null;
            Trade held = checks.observe(book, after, state.receipts, 12000, 0);
            assert held.phase == Trade.Phase.HELD && !held.bankedStock && held.purchased == 6;
        } else {
            assert result.phase == Trade.Phase.COMPLETE && result.net() == 470;
            assert result.tax == 30 && book.reserved == 0;
        }
    }

    private static void funding() throws Exception {
        var window = new FundingWindow();
        assert !window.due(0, 0, 1000, 0, 50, false);
        assert !window.due(0, 990, 1000, 0, 50, true);
        assert !window.due(0, 800, 1000, 500, 50, true);
        assert window.due(0, 50, 1000, 500, 50, true);
        assert window.canOpen(0) && !window.canOpen(1000);
        assert window.canOpen(3000) && window.canOpen(9000) && !window.canOpen(30000);
        window.completed(30000);
        assert !window.due(329999, 0, 1000, 0, 0, true);
        assert window.due(330000, 0, 1000, 0, 0, true);
        var journal = new StandaloneFlipperJournal(Files.createTempDirectory("fund"), "Test");
        var w = new SessionPolicy.Withdrawal(50, 500, 200, 1000);
        journal.save(w.snapshot("BANK_PENDING"));
        assert journal.restore(new BuyLimits(), 3000).confirmedFunding == 0;
        journal.save(w.snapshot("BANK_CONFIRMED"));
        journal.save(w.snapshot("BANK_UNCHANGED"));
        var restored = journal.restore(new BuyLimits(), 4000);
        assert restored.confirmedFunding == 200;
        assert new History.Stats(restored.trades.values(), 0).net == 0;
    }

    public static void main(String[] args) throws Exception {
        recover(true);
        recover(false);
        funding();
        System.out.println("Bank stock, GP receipts, replay, funding cadence and accounting passed");
    }
}
