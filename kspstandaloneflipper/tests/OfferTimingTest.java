package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.nio.file.Files;
import java.util.List;

public final class OfferTimingTest {
    private static final long NOW = 1800000000000L;

    private static StandaloneFlipperMarket.Quote quote(int item, long time) {
        return new StandaloneFlipperMarket.Quote(item, "Item", item != 44, 1000, 100, 150, 10000,
                time, time, 0, 47, 47, new MarketAnalysis(100, 150, 100, 150,
                        100, 150, 10000, 10000, -1, -1));
    }

    public static void main(String[] args) throws Exception {
        var q = quote(42, NOW / 1000);
        Trade t = new Trade(42, "Item", 100, 100, 150, 0);
        t.created = t.updated = NOW - 600000;
        t.phase = Trade.Phase.BUYING;
        t.dispatched = true;
        assert OfferTiming.comparable(t, NOW);
        var alternative = new MarketScan.Entry(quote(43, NOW / 1000),
                new MarketAnalysis.Prices(100, 150), 100, 100, 4700, 100000);
        var ranking = new Ranking(List.of());
        var comparison = new OfferTiming.Comparison(NOW, t, q, alternative, ranking);
        var free = new MarketScan.Entry(quote(44, NOW / 1000),
                new MarketAnalysis.Prices(100, 150), 100, 100, 4700, 100000);
        assert !new OfferTiming.Comparison(NOW, t, q, free, ranking).better();
        assert comparison.better() && comparison.currentRate > 0;
        assert !new OfferTiming.Comparison(NOW, t, q, null, ranking).better();
        int normal = OfferTiming.threshold(t, q, 15, NOW, false);
        assert normal == 15 && OfferTiming.threshold(t, q, 15, NOW, true) < normal;
        assert OfferTiming.exposure(t, NOW) == 10;
        assert OfferTiming.threshold(t, q, 15, NOW + 3600000, false) == 7;
        t.purchased = 50;
        assert !OfferTiming.comparable(t, NOW);
        assert OfferTiming.threshold(t, q, 15, NOW, true) == 12;
        assert OfferTiming.threshold(t, q, 15, NOW, false) == 12;
        t.phase = Trade.Phase.SELLING;
        t.sold = 25;
        assert OfferTiming.threshold(t, q, 15, NOW, false) == 9;
        assert OfferTiming.canLower(t, 149, 0);
        assert !OfferTiming.canLower(t, 150, 0);
        assert !OfferTiming.canLower(t, 0, 0);
        t.cost = 5000;
        assert !OfferTiming.canLower(t, 149, 0);
        t.legStarted = NOW - 1000;
        assert OfferTiming.saleEvidence(t, q);
        assert !OfferTiming.saleEvidence(t, quote(42, NOW / 1000 - 1));
        assert !OfferTiming.saleEvidence(t, quote(43, NOW / 1000));
        assert SessionPolicy.decideAt(t, NOW, false, 9, false, 0) == SessionPolicy.Action.STALE;
        var policy = new AdaptivePolicy(new StandaloneFlipperConfig() {
            public boolean manualTiming() { return true; }
            public int staleMinutes() { return 42; }
        }, SlotBook.EMPTY, 100000, ranking);
        assert policy.stale(t, q, NOW, true) == 42;
        t.phase = Trade.Phase.COMPLETE;
        t.partial = true;
        t.cost = 5000;
        t.sold = 50;
        t.terminal = "SOLD";
        t.saleValue = 7500;
        t.proceeds = 7350;
        t.updated = NOW;
        t.estimatedNet = 4700;
        t.estimatedMinutes = 25;
        var journal = new StandaloneFlipperJournal(Files.createTempDirectory("forecast"), "Test");
        journal.save(t.snapshot());
        var legacy = Trade.read(t.snapshot());
        legacy.id = java.util.UUID.randomUUID().toString();
        legacy.estimatedNet = legacy.estimatedMinutes = 0;
        journal.save(legacy.snapshot());
        var row = new Ranking(journal.history().values()).itemRows()[0];
        assert row[6].equals(4700L) && row[10].equals(1L);
        assert row[11].equals(4700L) && row[12].equals(2350L);
        assert row[13].equals(25L) && row[14].equals(10L);
        assert new Ranking(List.of(legacy)).itemRows()[0][11] == null;
        System.out.println("Offer timing, exposure, partial progress, repricing and matched forecasts passed");
    }
}
