package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.Properties;

public final class TradeTest {
    private static Trade buy() {
        return new Trade(42, "Example", 10, 100, 150, 2);
    }

    private static Trade.Offer offer(int slot, int n, long value, String state) {
        return new Trade.Offer(42, slot, 10, n, 100, value, state);
    }

    private static Trade sale() {
        Trade t = buy();
        t.observe(offer(2, 4, 390, "BUYING"));
        t.observe(offer(2, 4, 390, "BUYING"));
        assert t.cost == 390 && t.purchased == 4;
        t.observe(offer(2, 10, 990, "BOUGHT"));
        t.beginCollection(100);
        t = Trade.read(t.snapshot());
        t.settle(10, 110);
        assert t.phase == Trade.Phase.HELD;
        t.phase = Trade.Phase.SELL_INTENT;
        t.terminal = "";
        t.observe(new Trade.Offer(42, 2, 10, 10, 150, 1500, "SOLD"));
        t.beginCollection(110);
        return t;
    }

    public static void main(String[] args) throws Exception {
        Trade skipped = buy();
        skipped.discardUnsentBuy();
        assert Trade.read(skipped.snapshot()).finished();
        assert new History.Stats(Collections.singleton(skipped), 0).count == 0;
        Trade t = sale();
        try {
            t.discardUnsentBuy();
            throw new AssertionError("Discarded sale");
        } catch (IllegalStateException expected) {
        }
        Path dir = Files.createTempDirectory("trade");
        StandaloneFlipperJournal journal = new StandaloneFlipperJournal(dir, "test");
        journal.save(t.snapshot(), new Properties());
        StandaloneFlipperJournal restarted = new StandaloneFlipperJournal(dir, "TEST");
        Properties old = restarted.load();
        t = Trade.read(old);
        t.settle(0, 1580);
        assert t.phase == Trade.Phase.COMPLETE && t.net() == 480 && t.tax == 30;
        restarted.save(t.snapshot(), old);
        try {
            journal.save(buy().snapshot(), old);
            throw new AssertionError("stale writer");
        } catch (java.io.IOException expected) {
        }
        History.Stats stats = new History.Stats(journal.history().values(), 0);
        assert stats.count == 1
                && stats.wins == 1
                && stats.net == 480
                && stats.perHour(1800) == 960;
        assert stats.perHour(0) == 0;
        assert new History.Stats(journal.history().values(), t.updated + 1).count == 0;
        t = sale();
        t.settle(0, 1610);
        assert t.net() == 510 && t.tax == -1;
        t = sale();
        t.settle(0, 110);
        assert t.phase == Trade.Phase.REVIEW;
        t = buy();
        t.observe(offer(1, 5, 500, "BUYING"));
        assert t.phase == Trade.Phase.REVIEW;
        t = buy();
        t.observe(offer(2, 5, 500, "BUYING"));
        t.observe(offer(2, 4, 400, "BUYING"));
        assert t.phase == Trade.Phase.REVIEW;
        t = buy();
        t.observe(offer(2, 0, 0, "CANCELLED_BUY"));
        t.beginCollection(0);
        t.settle(0, 1000);
        assert t.phase == Trade.Phase.CANCELLED;
        t = buy();
        t.observe(offer(2, 5, 500, "CANCELLED_BUY"));
        t.beginCollection(0);
        t.settle(5, 500);
        assert t.phase == Trade.Phase.HELD && t.outstanding() == 5;
        t.phase = Trade.Phase.SELL_INTENT;
        t.terminal = "";
        t.observe(new Trade.Offer(42, 2, 5, 2, 150, 300, "CANCELLED_SELL"));
        t.beginCollection(500);
        t.settle(3, 794);
        assert t.phase == Trade.Phase.REVIEW && t.outstanding() == 3 && t.proceeds == 294;
        assert new History.Stats(Collections.singleton(t), 0).count == 0;
        assert !t.archive("unrelated", false, false, 0, 0);
        assert !t.archive(t.id, true, false, 0, 0);
        assert !t.archive(t.id, false, true, 0, 0);
        assert !t.archive(t.id, false, false, 1, 0);
        assert !t.archive(t.id, false, false, 0, 1);
        assert t.archive(t.id, false, false, 0, 0);
        assert Trade.read(t.snapshot()).finished();
        assert new History.Stats(Collections.singleton(t), 0).count == 0;
        assert History.csv(new Object[] {"=cmd", "a,b"}).equals("\"'=cmd\",\"a,b\"\r\n");
        assert StandaloneFlipperStrategy.tax(49) == 0 && StandaloneFlipperStrategy.tax(50) == 1;
        assert StandaloneFlipperStrategy.tax(Integer.MAX_VALUE) == 5000000;
        assert StandaloneFlipperStrategy.fresh(100, 1000, 900);
        assert !StandaloneFlipperStrategy.fresh(99, 1000, 900);
        assert !StandaloneFlipperStrategy.fresh(1001, 1000, 900);
        assert StandaloneFlipperStrategy.quantity(1000, 800, 100, 5, 10, 100) == 5;
        System.out.println("Trade, restart, accounting, CSV and strategy regressions passed");
    }
}
