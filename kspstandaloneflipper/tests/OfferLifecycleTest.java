package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public final class OfferLifecycleTest {
    private static final long NOW = 1800000000000L;

    private static StandaloneFlipperMarket.Quote quote(int baseline, long lowTime) {
        return new StandaloneFlipperMarket.Quote(
                42,
                "Item",
                false,
                100,
                102,
                150,
                500,
                lowTime,
                NOW / 1000,
                0,
                45,
                45,
                new MarketAnalysis(102, 150, baseline, 150, 102, 150, 500, 500, -1, -1));
    }

    private static Trade cancel() {
        Trade t = new Trade(42, "Item", 10, 100, 150, 0);
        t.created = t.updated = NOW - 1000000;
        t.dispatched = true;
        t.submissionCoins = 5000;
        t.observe(new Trade.Offer(42, 0, 10, 0, 100, 0, "BUYING"));
        assert SessionPolicy.decide(t, NOW, NOW, true, 15, false, 5) == SessionPolicy.Action.ABORT;
        t.abortAt = NOW - 5000;
        t.abortSent = true;
        t.observe(new Trade.Offer(42, 0, 10, 0, 100, 0, "CANCELLED_BUY"));
        t.beginCollection(4000);
        t.settle(0, 5000);
        t.updated = NOW;
        return Trade.read(t.snapshot());
    }

    private static void guards() {
        StandaloneFlipperMarket.Quote q = quote(102, NOW / 1000);
        Trade t = cancel();
        assert t.canRebid(q, 102, 5000, 2, NOW);
        assert !t.canRebid(q, 100, 5000, 2, NOW);
        assert !t.canRebid(q, 102, 4999, 2, NOW);
        assert !t.canRebid(q, 102, 5000, 0, NOW);
        assert !t.canRebid(q, 102, 5000, 2, NOW + 30000);
        assert !t.canRebid(quote(120, NOW / 1000), 102, 5000, 2, NOW);
        assert !t.canRebid(quote(102, t.created / 1000), 102, 5000, 2, NOW);
        t.buyReprices = 2;
        assert !t.refundedBuy(5000, 2);
        t.buyReprices = 0;
        t.abortSent = false;
        assert !t.refundedBuy(5000, 2);
        t.abortSent = true;
        t.coinsBefore++;
        assert !t.refundedBuy(5000, 2);
        t = cancel();
        t.purchased = 1;
        assert !t.refundedBuy(5000, 2);
    }

    public static void main(String[] args) throws Exception {
        guards();
        Path dir = Files.createTempDirectory("offer-cycle");
        StandaloneFlipperJournal journal = new StandaloneFlipperJournal(dir, "Test");
        Trade first = cancel();
        journal.save(first.snapshot());
        Trade t = new Trade(42, "Item", 8, 102, 150, 1);
        t.buyReprices = first.buyReprices + 1;
        t.priorBuyId = first.id;
        t.submissionCoins = 5000;
        t.created = t.updated = NOW + 1000;
        t.dispatched = true;
        journal.save(t.snapshot());
        Trade.Offer buy = new Trade.Offer(42, 1, 8, 8, 102, 800, "BOUGHT");
        t.observe(buy);
        t.boughtAt = t.updated = NOW + 10000;
        t.beginCollection(4184);
        journal.save(t.snapshot());
        t = Trade.read(journal.load());
        assert t.sameCollection(buy);
        assert !t.sameCollection(new Trade.Offer(42, 2, 8, 8, 102, 800, "BOUGHT"));
        assert !t.sameCollection(new Trade.Offer(42, 1, 8, 8, 102, 801, "BOUGHT"));
        t.settle(8, 4200);
        assert t.phase == Trade.Phase.HELD;
        t.beginSale(2, 150);
        t.dispatched = true;
        Trade.Offer sale = new Trade.Offer(42, 2, 8, 8, 150, 1200, "SOLD");
        t.observe(sale);
        t.beginCollection(4200);
        assert t.sameCollection(sale);
        journal.save(t.snapshot());
        t = Trade.read(journal.load());
        t.settle(0, 5376);
        t.updated = NOW + 61000;
        journal.save(t.snapshot());
        assert t.phase == Trade.Phase.COMPLETE && t.tax == 24 && t.net() == 376;
        assert t.priorBuyId.equals(first.id) && t.buyReprices == 1 && t.reprices == 0;
        BuyLimits limits = new BuyLimits();
        var rows = new StandaloneFlipperJournal(dir, "Test").history(limits, t.updated);
        assert rows.size() == 2 && rows.get(first.id).phase == Trade.Phase.CANCELLED;
        assert limits.remaining(42, 100, t.updated) == 92;
        assert new History.Stats(rows.values(), 0).net == 376;
        Ranking fast = new Ranking(rows.values());
        t.updated += 3600000;
        Ranking slow = new Ranking(List.of(t));
        StandaloneFlipperMarket.Quote q = quote(102, NOW / 1000);
        assert fast.hourly(q, 45, 8) > slow.hourly(q, 45, 8);
        System.out.println(
                "Refunded rebid, slot evidence, collection replay and realized hourly ranking"
                    + " passed");
    }
}
