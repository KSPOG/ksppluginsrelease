package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.nio.file.Files;
import java.util.List;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.HoldRecoveryTest.*;

public final class HoldBankTest {
    public static void main(String[] args) throws Exception {
        Trade t = collecting();
        t.bankStockBefore = 50L;
        t.bankCoinsBefore = 10000L;
        t.review("Collection unconfirmed");
        assert t.awaitingReceipt() && !t.recoveryHold();
        var journal = new StandaloneFlipperJournal(Files.createTempDirectory("bank-hold"), "Test");
        journal.save(t.snapshot());
        var state = journal.restore(new BuyLimits(), NOW + 2000);
        var book = new SlotBook(state.trades.values());
        var checks = new BankReceipts();
        var v = new StandaloneFlipperScript.View();
        v.name = "Test";
        v.capacity = 3;
        v.spaces = 20;
        v.world = 302;
        v.coins = 4000;
        v.bank = 10588;
        v.bankEpoch = 5;
        v.bankItems.put(t.item, 56L);
        assert checks.observe(book, v, state.receipts, NOW + 3000, 2) == null && !checks.sampling();
        v.freshBank = true;
        assert checks.observe(book, v, state.receipts, NOW + 4000, 2) == null;
        Trade bank = checks.observe(book, v, state.receipts, NOW + 5000, 2);
        assert bank != null && bank.recoveryHold() && bank.bankedStock && bank.proceeds == 588;
        book = new SlotBook(List.of(bank));
        assert book.stable(v) && book.entrySlots(3, 3) == 3;
        assert !HoldRecovery.ready(bank, quote(150, NOW + 70000), 150, NOW + 70000, 2, 4000);
        v.bankItems.put(t.item, 55L);
        assert !book.stable(v);
        v.bankItems.put(t.item, 56L);
        v.inventory.put(t.item, 6);
        assert checks.observe(book, v, state.receipts, NOW + 6000, 0) == null && !checks.sampling();
        v.bankItems.put(t.item, 50L);
        assert checks.observe(book, v, state.receipts, NOW + 7000, 0) == null;
        Trade stock = checks.observe(book, v, state.receipts, NOW + 8000, 0);
        assert stock != null && stock.recoveryHold() && !stock.bankedStock && stock.proceeds == 588;
    }
}
