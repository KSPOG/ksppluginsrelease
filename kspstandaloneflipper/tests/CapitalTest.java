package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Properties;

public final class CapitalTest {
    private static final long NOW = 1800000000000L;

    private static Trade settled(int item, long net, long time) {
        Trade t = new Trade(item, "Item " + item, 10, 100, 110, 0);
        t.purchased = t.sold = 10;
        t.cost = 1000;
        t.saleValue = t.proceeds = 1000 + net;
        t.openingCapital = 2000;
        t.updated = time;
        t.phase = Trade.Phase.COMPLETE;
        return t;
    }

    private static void replay() throws Exception {
        Path dir = Files.createTempDirectory("limits");
        StandaloneFlipperJournal journal = new StandaloneFlipperJournal(dir, "account");
        Trade t = new Trade(42, "Item 42", 10, 100, 110, 0);
        t.updated = NOW - 200;
        journal.save(t.snapshot(), new Properties());
        t.observe(new Trade.Offer(42, 0, 10, 3, 100, 300, "BUYING"));
        t.updated = NOW - 100;
        journal.save(t.snapshot());
        t.dispatched = true;
        t.updated++;
        journal.save(t.snapshot());
        t.observe(new Trade.Offer(42, 0, 10, 7, 100, 700, "CANCELLED_BUY"));
        t.updated = NOW;
        journal.save(t.snapshot());
        t.beginCollection(0);
        t.settle(7, 300);
        journal.save(t.snapshot());
        Trade other = settled(42, 60, NOW + 10);
        journal.save(other.snapshot());
        journal.save(settled(43, -10, NOW + 20).snapshot());
        journal.save(settled(43, -20, NOW + 30).snapshot());
        BuyLimits limits = new BuyLimits();
        Ranking r =
                new Ranking(
                        new StandaloneFlipperJournal(dir, "ACCOUNT")
                                .history(limits, NOW + 30)
                                .values());
        assert limits.remaining(42, 20, NOW + 30) == 3;
        assert limits.remaining(42, 15, NOW + 30) == 0;
        assert limits.remaining(43, 25, NOW + 30) == 5;
        assert limits.remaining(44, 25, NOW + 30) == 25;
        assert limits.remaining(42, 20, NOW + BuyLimits.WINDOW - 100) == 6;
        assert limits.remaining(42, 20, NOW + BuyLimits.WINDOW) == 10;
        assert limits.remaining(42, 20, NOW + BuyLimits.WINDOW + 10) == 20;
        assert r.excluded(43, NOW + 30) && !r.excluded(42, NOW + 30);
        assert r.growthLabel().equals("+30 GP (+1.50%)") : r.growthLabel();
        assert r.itemRows().length == 2;
        assert r.itemRows()[0][2].equals(1L);
        assert r.itemRows()[1][4].equals(2L);
        assert r.itemRows()[1][6].equals(-30L);
        assert r.itemRows()[1][7].equals(-1.5);
        assert new StandaloneFlipperJournal(dir, "different").history().isEmpty();
    }

    private static StandaloneFlipperMarket.Quote quote(int id) {
        return new StandaloneFlipperMarket.Quote(
                id, "Item", false, 100, 100, 150, 500, 10, 10, 0, 47, 47);
    }

    public static void main(String[] args) throws Exception {
        replay();
        Trade legacy = settled(10, 1000, NOW - 1000);
        legacy.openingCapital = 0;
        Trade review = settled(42, 500, NOW);
        review.phase = Trade.Phase.REVIEW;
        Ranking r =
                new Ranking(
                        Arrays.asList(
                                legacy,
                                settled(42, -30, NOW - 200),
                                settled(42, -10, NOW),
                                review,
                                settled(43, 10, NOW),
                                settled(43, 20, NOW),
                                settled(43, 40, NOW)));
        assert r.growthLabel().equals("+30 GP (+1.50%)");
        assert r.allocation(42, 1000) == 500 && r.allocation(43, 1000) == 1000;
        assert r.allocation(44, 1000) == 750 && r.allocation(42, -1) == 0;
        assert r.allocation(43, Integer.MAX_VALUE) == Integer.MAX_VALUE;
        assert r.excluded(42, NOW + 3599999) && !r.excluded(42, NOW + 3600000);
        assert !r.excluded(43, NOW);
        assert r.hourly(quote(43), 47, 10) > r.hourly(quote(44), 47, 10);
        assert r.hourly(quote(42), 47, 10) < r.hourly(quote(44), 47, 10);
        Ranking recovered =
                new Ranking(
                        Arrays.asList(
                                settled(42, -20, NOW),
                                settled(42, -30, NOW),
                                settled(42, 1, NOW + 3600000)));
        assert !recovered.excluded(42, NOW + 3600001);
        assert recovered.allocation(42, 1000) == 500;
        System.out.println(
                "Journal fill replay, limit expiry, capital growth, performance and exclusion"
                    + " passed");
    }
}
