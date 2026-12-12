package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.nio.file.Files;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ResearchSignalTest.NOW;

public final class InterruptedCollectionTest {
    public static void main(String[] args) throws Exception {
        var dir = Files.createTempDirectory("short-restart");
        var journal = new StandaloneFlipperJournal(dir, "Player");
        var buy = new Trade(42, "Rune", 100, 5, 8, 0);
        buy.dispatched = true;
        buy.observe(new Trade.Offer(42, 0, 100, 40, 5, 200, "CANCELLED_BUY"));
        buy.receiptStarted = NOW;
        buy.receiptWorld = 301;
        buy.beginCollection(1000);
        journal.save(buy.snapshot());
        var state = journal.startup(new BuyLimits(), NOW + 5);
        assert state.receipts.interrupted(buy);
        var review = Trade.read(buy.snapshot());
        review.review("Collection unconfirmed");
        var row = review.snapshot();
        var receipts = state.receipts.stage(buy, review, row);
        assert !receipts.interrupted(buy);
        journal.save(row, state.last);
        var restored = journal.startup(new BuyLimits(), NOW + 10);
        var book = new SlotBook(restored.trades.values());
        var view = new StandaloneFlipperScript.View();
        view.world = 301;
        view.capacity = 3;
        view.coins = 1300;
        assert restored.receipts.observe(book, view, NOW + 50, 0) == null;
        view.inventory.put(42, 40);
        view.coins--;
        assert restored.receipts.observe(book, view, NOW + 100, 0) == null;
        view.coins++;
        assert restored.receipts.observe(book, view, NOW + 200, 0) == null;
        restored.receipts.interrupt(book.open);
        assert restored.receipts.observe(book, view, NOW + 1200, 0) == null;
        var held = restored.receipts.observe(book, view, NOW + 2200, 0);
        assert held != null && held.phase == Trade.Phase.HELD && held.cost == 200;
    }
}
