package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.List;

/** Regression for an unfilled cancelled sale whose inventory receipt arrives after timeout. */
public final class CancelledSaleReconciliationTest {
    private static final long NOW = 1800000000000L;

    private static Trade cancelled(int sold, long value, long coins) {
        Trade t = new Trade(1656, "Sapphire necklace", 42, 370, 390, 1);
        t.created = t.legStarted = t.updated = NOW - 120000;
        t.purchased = 42;
        t.cost = 15540;
        t.phase = Trade.Phase.SELLING;
        t.dispatched = true;
        t.abortSent = true;
        t.abortAt = NOW - 20000;
        t.observe(new Trade.Offer(1656, 1, 42, sold, 390, value, "CANCELLED_SELL"));
        t.receiptStarted = NOW - 10000;
        t.receiptWorld = 301;
        t.beginCollection(coins);
        t.review("Collection unconfirmed");
        return Trade.read(t.snapshot());
    }

    private static StandaloneFlipperScript.View view(int stock, long coins) {
        StandaloneFlipperScript.View v = new StandaloneFlipperScript.View();
        v.world = 301;
        v.capacity = 3;
        v.coins = coins;
        v.name = "Player";
        v.spaces = 20;
        v.inventory.put(1656, stock);
        return v;
    }

    public static void main(String[] args) {
        Trade t = cancelled(0, 0, 196368);
        assert t.cancelledSaleReview() && t.awaitingReceipt();
        assert !OrphanRecovery.eligible(t) && !AutomaticReview.eligible(t);
        assert t.outstanding() == 42 && t.cost == 15540;
        ReceiptRecovery recovery = new ReceiptRecovery();
        var book = new SlotBook(List.of(t));
        var v = view(42, 196368);
        assert recovery.observe(book, v, NOW, 2) == null;
        Trade held = recovery.observe(book, v, NOW + 1000, 2);
        assert held != null && held.phase == Trade.Phase.HELD : "Stock-only receipt was not recovered";
        assert held.outstanding() == 42 && held.proceeds == 0 && held.cost == 15540;
        assert held.receiptPhase == null && !held.awaitingReceipt();
        assert recovery.observe(new SlotBook(List.of(held)), v, NOW + 2000, 2) == null;
        assert !recovery.sampling();
        assert new SlotBook(List.of(held)).reserved == 15540;

        // Migrate the live v4.7.33 HELD row once the retry limit is exhausted.
        held.reprices = 2;
        assert !held.parkExhausted(2, true, 41, false);
        assert !held.parkExhausted(2, true, 42, true);
        assert !held.parkExhausted(2, false, 42, false);
        assert held.parkExhausted(2, true, 42, false);
        held = Trade.read(held.snapshot());
        assert held.recoveryHold() && held.cost == 15540 && held.proceeds == 0;
        var parked = new SlotBook(List.of(held));
        assert parked.parked() == 1 && parked.active.isEmpty() && parked.stable(v);
        assert parked.next(v, NOW + 3000, 15, true, 0) == null;
        assert !held.parkExhausted(2, true, 42, false);
        assert !HoldRecovery.finalListing(held, 389, 2);
        assert HoldRecovery.finalListing(held, 390, 2);
        held.beginSale(0, 390, true);
        assert held.reprices == 2 && held.recoveryRelisted && !held.recoveryHold();

        // Global collection must never combine multiple terminal offer receipts.
        var collectView = view(0, 196368);
        collectView.offers.put(1, new Trade.Offer(1656, 1, 42, 0, 390, 0, "CANCELLED_SELL"));
        assert StandaloneFlipperScript.singleCollectable(collectView, 1);
        collectView.offers.put(0, new Trade.Offer(561, 0, 100, 0, 137, 0, "BUYING"));
        assert StandaloneFlipperScript.singleCollectable(collectView, 1);
        collectView.offers.put(0, new Trade.Offer(561, 0, 100, 100, 137, 13700, "BOUGHT"));
        assert !StandaloneFlipperScript.singleCollectable(collectView, 1);
        assert !StandaloneFlipperScript.singleCollectable(collectView, 2);

        // Global collection includes a previously failed sale receipt and a new buy.
        Trade old = cancelled(42, 16380, 196368);
        old.terminal = "SOLD";
        Trade buy = new Trade(561, "Nature rune", 100, 137, 145, 0);
        buy.phase = Trade.Phase.BUYING;
        buy.dispatched = true;
        buy.offerWorld = 301;
        var batchView = view(0, 196368);
        batchView.inventory.clear();
        batchView.offers.put(1, new Trade.Offer(1656, 1, 42, 42, 390, 16380, "SOLD"));
        batchView.offers.put(0, new Trade.Offer(561, 0, 100, 100, 137, 13700, "BOUGHT"));
        var batch = GlobalCollection.prepare(new SlotBook(List.of(old, buy)), batchView, NOW);
        assert batch.size() == 2;
        assert GlobalCollection.live(batch, batchView);
        assert !GlobalCollection.prepare(new SlotBook(List.of(buy)), batchView, NOW).iterator().hasNext();
        batchView.offers.clear();
        batchView.inventory.put(561, 100);
        batchView.coins += 42L * (390 - StandaloneFlipperStrategy.tax(390));
        assert GlobalCollection.received(batch, batchView);
        batchView.coins++;
        assert !GlobalCollection.received(batch, batchView);
        batchView.coins--;
        for (Trade leg : batch) {
            Trade settled = GlobalCollection.settle(leg, batchView, 2);
            assert settled.phase == (leg.item == 561 ? Trade.Phase.HELD : Trade.Phase.COMPLETE);
            if (leg.item == 1656) assert settled.proceeds == leg.batchCredit;
        }

        var missingStock = view(41, 196368);
        assert new ReceiptRecovery().observe(book, missingStock, NOW + 1000, 2) == null;
        var wrongGp = view(42, 196369);
        assert new ReceiptRecovery().observe(book, wrongGp, NOW + 1000, 2) == null;
        var wrongWorld = view(42, 196368);
        wrongWorld.world = 302;
        assert new ReceiptRecovery().observe(book, wrongWorld, NOW + 1000, 2) == null;
        var competing = cancelled(0, 0, 196368);
        competing.item = 1658;
        competing.name = "Emerald necklace";
        competing.slot = 0;
        var concurrent = new SlotBook(List.of(t, competing));
        assert new ReceiptRecovery().observe(concurrent, v, NOW + 1000, 2) == null;

        var partial = cancelled(4, 1560, 196368);
        assert partial.awaitingReceipt() && partial.cancelledSaleReview();
        assert new ReceiptRecovery().observe(new SlotBook(List.of(partial)), view(38, 196368),
                NOW + 1000, 2) == null : "Partial sale cannot be settled without proceeds";
        Trade restored = Trade.read(partial.snapshot());
        restored.phase = restored.receiptPhase;
        restored.receiptPhase = null;
        restored.coinsBefore = 196368;
        long expectedReceipt = 4L * (390 - StandaloneFlipperStrategy.tax(390));
        restored.settle(38, 196368 + expectedReceipt, 2);
        assert restored.phase == Trade.Phase.HELD : restored.reason;
        assert restored.proceeds == expectedReceipt && restored.outstanding() == 38;
        assert restored.cost == 15540 && restored.tax == 1560 - expectedReceipt;

        Trade previouslySold = cancelled(0, 0, 196368);
        // Missing accounting evidence must not be inferred from stock alone.
        previouslySold.proceeds = 760;
        previouslySold.sold = 2;
        previouslySold.saleValue = 780;
        previouslySold.valueBefore = 780;
        assert !previouslySold.awaitingReceipt();
        assert new ReceiptRecovery().observe(new SlotBook(List.of(previouslySold)), view(40, 196368),
                NOW + 1000, 2) == null;

        var noReview = Trade.read(t.snapshot());
        noReview.receiptPhase = null;
        assert !noReview.awaitingReceipt();
        assert new ReceiptRecovery().observe(new SlotBook(List.of(noReview)), v, NOW + 1000, 2) == null;
        String blocker = StandaloneFlipperScript.reconciliationBlocker(book, v, NOW + 2000);
        assert blocker.contains("Sapphire necklace") && blocker.contains("slot 2")
                && blocker.contains("REVIEW") && blocker.contains("receipt evidence pending");
    }
}
