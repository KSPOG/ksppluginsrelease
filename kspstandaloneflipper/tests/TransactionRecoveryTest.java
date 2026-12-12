package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

public final class TransactionRecoveryTest {
    private static Trade restart(Trade t) {
        return Trade.read(t.snapshot());
    }

    private static Trade interruptedSale() {
        Trade t = new Trade(42, "Example", 10, 100, 150, 2);
        assert restart(t).uncertainIntent();
        t.dispatched = true;
        t = restart(t);
        assert !t.uncertainIntent();
        t.observe(new Trade.Offer(42, 2, 10, 10, 100, 1000, "BOUGHT"));
        t.beginCollection(50);
        t = restart(t);
        t.settle(10, 50);
        t.beginSale(1, 150);
        assert restart(t).uncertainIntent();
        t.dispatched = true;
        t = restart(t);
        t.observe(new Trade.Offer(42, 1, 10, 4, 150, 600, "SELLING"));
        t.abortAt = 123;
        t.abortSent = true;
        t = restart(t);
        t.observe(new Trade.Offer(42, 1, 10, 4, 150, 600, "CANCELLED_SELL"));
        t.beginCollection(50);
        return restart(t);
    }

    private static void replacements() {
        Trade t = interruptedSale();
        t.settle(6, 638, 2);
        t = restart(t);
        assert t.retrySale() && t.proceeds == 588 && t.outstanding() == 6;
        assert t.replacement(200, 0) == 149;
        assert t.replacement(50, 0) == 70;
        assert t.replacement(50, -1) == 70;
        assert t.replacement(50, 10) == 68;
        assert !t.permits(67, 10) && t.permits(68, 10);
        t.beginSale(2, 68);
        assert !t.abortSent && t.abortAt == 0 && t.reprices == 1;
        Trade.Offer live = new Trade.Offer(42, 2, 6, 2, 68, 136, "SELLING");
        t.dispatched = true;
        t = restart(t);
        t.observe(live);
        t = restart(t);
        t.observe(live);
        assert t.sold == 6 && t.saleValue == 736 && SessionPolicy.same(t, live);
        assert !SessionPolicy.same(t, new Trade.Offer(42, 1, 6, 2, 68, 136, "SELLING"));
        assert !SessionPolicy.same(t, new Trade.Offer(41, 2, 6, 2, 68, 136, "SELLING"));
        Trade mismatch = restart(t);
        mismatch.observe(new Trade.Offer(42, 2, 10, 6, 68, 736, "SELLING"));
        assert mismatch.phase == Trade.Phase.REVIEW;
        t.observe(new Trade.Offer(42, 2, 6, 6, 68, 408, "SOLD"));
        t.beginCollection(638);
        t = restart(t);
        t.settle(0, 1040, 2);
        t = restart(t);
        assert t.phase == Trade.Phase.COMPLETE && t.sold == 10;
        assert t.tax == 18 && t.proceeds == 990 && t.net() == -10;
        assert new History.Stats(java.util.Collections.singleton(t), 0).losses == 1;
    }

    private static void guards() {
        Trade t = interruptedSale();
        t.abortSent = false;
        t.settle(6, 638, 2);
        assert t.phase == Trade.Phase.REVIEW;
        t = interruptedSale();
        t.settle(6, 638, 0);
        assert t.phase == Trade.Phase.REVIEW;
        t = interruptedSale();
        t.settle(5, 638, 2);
        assert t.phase == Trade.Phase.REVIEW && t.proceeds == 0;
        t = interruptedSale();
        t.settle(6, 637, 2);
        assert t.phase == Trade.Phase.REVIEW && t.proceeds == 0;
        t = interruptedSale();
        t.settle(6, 638, 1);
        t.beginSale(0, 70);
        t.abortAt = 456;
        t.abortSent = true;
        t.observe(new Trade.Offer(42, 0, 6, 0, 70, 0, "CANCELLED_SELL"));
        t.beginCollection(638);
        t.settle(6, 638, 1);
        assert t.phase == Trade.Phase.REVIEW && t.proceeds == 588 && t.tax == 12;
    }

    private static void withdrawal() throws Exception {
        Path dir = Files.createTempDirectory("funding");
        StandaloneFlipperJournal journal = new StandaloneFlipperJournal(dir, "test");
        SessionPolicy.Withdrawal w = new SessionPolicy.Withdrawal(50, 500, 200, 100);
        journal.save(w.snapshot("BANK_PENDING"), new Properties());
        StandaloneFlipperJournal resumed = new StandaloneFlipperJournal(dir, "TEST");
        Properties last = resumed.load();
        w = SessionPolicy.Withdrawal.restore(last);
        assert w.deadline == 12100;
        assert w.check(250, 500, 20000) == SessionPolicy.Receipt.MISMATCH;
        assert w.check(250, 300, 20000) == SessionPolicy.Receipt.CONFIRMED;
        resumed.save(w.snapshot("BANK_CONFIRMED"), last);
        assert journal.history().isEmpty();
        assert "BANK_CONFIRMED".equals(journal.load().getProperty("state"));
    }

    public static void main(String[] args) throws Exception {
        replacements();
        guards();
        withdrawal();
        System.out.println(
                "Interrupted submissions, partial sales, loss bounds and bank restart passed");
    }
}
