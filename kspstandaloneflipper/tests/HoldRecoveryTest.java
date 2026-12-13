package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.nio.file.Files;
import java.util.List;

public final class HoldRecoveryTest {
    static final long NOW = 1800000000000L;

    static Trade sale() {
        var t = new Trade(558, "Mind rune", 10, 100, 150, 0);
        t.created = t.legStarted = t.updated = NOW - 180000;
        t.cost = 1000;
        t.purchased = 10;
        t.phase = Trade.Phase.SELLING;
        t.dispatched = true;
        t.observe(new Trade.Offer(558, 0, 10, 3, 150, 450, "SELLING"));
        return t;
    }

    static Trade collecting() {
        Trade t = sale();
        t.holdAt = t.abortAt = NOW;
        t.abortSent = true;
        // A fourth unit sold between the abort check and cancellation.
        t.observe(new Trade.Offer(558, 0, 10, 4, 150, 600, "CANCELLED_SELL"));
        t.receiptStarted = NOW + 1000;
        t.receiptWorld = 302;
        t.beginCollection(4000);
        return Trade.read(t.snapshot());
    }

    static Trade held() {
        var t = collecting();
        t.settle(6, 4588, 0);
        assert t.recoveryHold() && t.proceeds == 588 && t.outstanding() == 6;
        return t;
    }

    static StandaloneFlipperMarket.Quote quote(int high, long stamp) {
        return new StandaloneFlipperMarket.Quote(558, "Mind rune", false, 1000, high - 5, high,
                3000, stamp / 1000, stamp / 1000, 0, 1, 1,
                new MarketAnalysis(high - 5, high, 110, 115, 0, 0, 3000, 3000, -1, -1));
    }

    public static void main(String[] args) throws Exception {
        Trade t = sale();
        var low = quote(90, NOW);
        assert HoldRecovery.drop(t, low, NOW, 120, 500, 10, 2);
        assert !HoldRecovery.drop(t, low, NOW, 120, 500, 10, 0);
        assert !HoldRecovery.drop(t, low, NOW + 121000, 120, 500, 10, 2);
        assert !HoldRecovery.drop(t, low, NOW, 120, 4000, 10, 2);
        assert !HoldRecovery.drop(t, quote(103, NOW), NOW, 120, 500, 10, 2);
        t = collecting();
        t.settle(6, 4587, 2);
        assert t.phase == Trade.Phase.REVIEW && !t.recoveryHold() && t.proceeds == 0;
        t = collecting();
        t.settle(5, 4588, 2);
        assert t.phase == Trade.Phase.REVIEW && !t.recoveryHold();
        var dir = Files.createTempDirectory("hold");
        var journal = new StandaloneFlipperJournal(dir, "Player");
        t = held();
        journal.save(t.snapshot());
        t = new StandaloneFlipperJournal(dir, "Player").startup(new BuyLimits(), NOW + 2000).trades.get(t.id);
        assert t.recoveryHold() && HoldRecovery.floor(t) == 103;
        assert ProfitDashboard.estimate(t) == null;
        var book = new SlotBook(List.of(t));
        assert book.reserved == 412 && book.riskExposure == 600;
        var q = quote(150, NOW + 60000);
        assert !HoldRecovery.ready(t, q, 150, NOW + 59000, 2, 4588);
        assert !HoldRecovery.ready(t, q, 102, NOW + 60000, 2, 4588);
        assert !HoldRecovery.ready(t, q, 150, NOW + 60000, 0, 4588);
        assert !HoldRecovery.ready(t, q, 150, NOW + 60000, 2, Integer.MAX_VALUE);
        assert HoldRecovery.ready(t, q, 150, NOW + 60000, 2, 4588);
        var checkpoint = Trade.read(t.snapshot());
        t.beginSale(2, 150);
        assert t.restoreUnsentSale(checkpoint).recoveryHold();
        assert !t.recoveryHold() && t.reprices == 1 && t.recoveryRelisted;
        t.dispatched = true;
        t.observe(new Trade.Offer(558, 2, 6, 6, 150, 900, "SOLD"));
        t.beginCollection(4588);
        t.settle(0, 5470, 2);
        assert t.phase == Trade.Phase.COMPLETE && t.net() == 470 && t.tax == 30;
        assert new SlotBook(List.of(t)).reserved == 0;
    }
}
