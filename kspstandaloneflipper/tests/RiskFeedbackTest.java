package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.nio.file.Files;
import java.util.List;

public final class RiskFeedbackTest {
    private static final long NOW = 1800000000000L;
    private static final StandaloneFlipperConfig AUTO = new StandaloneFlipperConfig() {};

    private static Trade settled(int item, long net, long time) {
        Trade t = new Trade(item, "Item", 10, 100, 110, 0);
        t.created = time - 600000;
        t.updated = time;
        t.openingCapital = 10000;
        t.cost = 1000;
        t.proceeds = t.saleValue = t.cost + net;
        t.purchased = t.sold = 10;
        t.phase = Trade.Phase.COMPLETE;
        t.estimatedMinutes = 10;
        t.estimatedNet = 100;
        return t;
    }

    private static void drawdown() {
        Trade first = settled(1, 100, NOW - 3);
        Trade loss = settled(1, -404, NOW - 2);
        Trade later = settled(1, -404, NOW - 1);
        Trade review = settled(1, 500, NOW);
        review.phase = Trade.Phase.REVIEW;
        Trade old = settled(1, 500, NOW - 4);
        old.openingCapital = 0;
        Ranking r = new Ranking(List.of(loss, review, first, old));
        assert r.peakCapital() == 10100 && r.drawdown() == 404 && r.drawdownPct() == 4;
        assert r.defensive();
        var p = new AdaptivePolicy(AUTO, SlotBook.EMPTY, 10000, r, NOW);
        var good = new StandaloneFlipperMarket.Quote(7, "Item", false, 100, 100, 150,
                8000, NOW / 1000, NOW / 1000, 0, 47, 47);
        var weak = new StandaloneFlipperMarket.Quote(7, "Item", false, 100, 100, 150,
                8000, NOW / 1000, NOW / 1000, Integer.MAX_VALUE, 47, 47);
        assert good.confidence >= 50 && weak.confidence < 50;
        assert p.rules(weak).allocation == p.rules(good).allocation * 3 / 4;
        assert p.exposurePercent == 75 && p.budget == 6375 && p.cap == 2625;
        var conservative = new StandaloneFlipperConfig() {
            public Pricing riskProfile() { return Pricing.CONSERVATIVE; }
        };
        var aggressive = new StandaloneFlipperConfig() {
            public Pricing riskProfile() { return Pricing.AGGRESSIVE; }
        };
        assert new AdaptivePolicy(conservative, SlotBook.EMPTY, 10000, r, NOW).exposurePercent == 50;
        assert new AdaptivePolicy(aggressive, SlotBook.EMPTY, 10000, r, NOW).exposurePercent == 100;
        r = new Ranking(List.of(later, first, review, loss));
        assert r.excluded(1, NOW);
        Trade open = new Trade(4, "Bid", 50, 100, 110, 0);
        open.phase = Trade.Phase.BUYING;
        SlotBook positions = new SlotBook(List.of(open));
        p = new AdaptivePolicy(AUTO, positions, 5000, r, NOW);
        assert p.exposurePercent == 50 && p.budget == 4250 && p.cash == 0;
        assert positions.reserved == 5000 && open.phase == Trade.Phase.BUYING;
        r = new Ranking(List.of(settled(2, 808, NOW), later, first, loss));
        assert r.drawdown() == 0 && r.maximumDrawdown() == 808;
        assert new AdaptivePolicy(AUTO, SlotBook.EMPTY, 10000, r, NOW).exposurePercent == 100;
        assert new Ranking(List.of(old)).peakCapital() == 0;
    }

    private static void replay() throws Exception {
        var dir = Files.createTempDirectory("risk-replay");
        var journal = new StandaloneFlipperJournal(dir, "Test");
        for (int i = 3; i >= 1; i--) journal.save(settled(i, -10, NOW + i - 3).snapshot());
        var r = new Ranking(new StandaloneFlipperJournal(dir, "Test").history().values());
        var p = new AdaptivePolicy(AUTO, SlotBook.EMPTY, 10000, r, NOW);
        assert p.pauseSeconds == 1800 && p.cash == 0 && p.cap == 0;
        assert r.pauseSeconds(NOW + 1799999) == 1;
        assert new AdaptivePolicy(AUTO, SlotBook.EMPTY, 10000, r, NOW + 1800000).cash == 8500;
        assert p.decisions(MarketScan.EMPTY, 0).stream()
                .anyMatch(row -> row[2].toString().contains("1800 s"));
        var manual = new StandaloneFlipperConfig() {
            public boolean manualCapital() { return true; }
        };
        var m = new AdaptivePolicy(manual, SlotBook.EMPTY, 10000, r, NOW);
        assert m.pauseSeconds == 0 && m.budget == manual.budget() && m.cap == manual.itemCap();
    }

    private static void feedback() {
        var rows = new java.util.ArrayList<Trade>();
        for (int i = 0; i < 6; i++) {
            rows.add(settled(1, 100, NOW + i));
            Trade miss = settled(2, 100, NOW + i);
            miss.estimatedNet = 1000;
            miss.estimatedMinutes = 5;
            rows.add(miss);
        }
        Trade legacy = settled(3, 10, NOW);
        legacy.estimatedMinutes = legacy.estimatedNet = 0;
        rows.add(legacy);
        Ranking r = new Ranking(rows);
        Object[][] table = r.itemRows();
        assert table[0][16].equals(100) && table[0][17].equals(100);
        assert table[1][16].equals(10) && table[1][17].equals(0);
        assert table[2][16] == null && table[2][17] == null;
        assert r.itemScore(1) > r.itemScore(2) && r.itemScore(99) == 50;
        assert r.allocation(1, 10000) > r.allocation(2, 10000);
        assert r.itemScore(1) <= 100 && r.itemScore(2) >= 0;
        assert r.drawdown() == 0 && r.peakCapital() == 11210;
        Trade early = settled(1, 100, NOW - 1);
        Trade late = settled(1, -100, NOW);
        assert new Ranking(List.of(late, early)).itemScore(1)
                < new Ranking(List.of(settled(1, -100, NOW - 1), settled(1, 100, NOW))).itemScore(1);
    }

    public static void main(String[] args) throws Exception {
        drawdown();
        replay();
        feedback();
        System.out.println("Drawdown, multi-slot protection, replay, forecast accuracy and recency passed");
    }
}
