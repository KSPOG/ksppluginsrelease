package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.*;

public final class SlotFairnessTest {
    private static final long NOW = 1800000000000L;

    private static Trade buy(int slot, long gp) {
        Trade t = new Trade(100 + slot, "Item " + slot, 10, 100, 150, slot);
        t.created = t.updated = NOW - 900000;
        t.submissionCoins = gp;
        t.dispatched = true;
        t.observe(offer(t, "BUYING"));
        return t;
    }

    private static Trade.Offer offer(Trade t, String state) {
        boolean done = state.equals("BOUGHT");
        return new Trade.Offer(t.item, t.slot, 10, done ? 10 : 0, 100, done ? 1000 : 0, state);
    }

    private static void priority() {
        var v = new StandaloneFlipperScript.View();
        v.capacity = 3;
        v.spaces = 8;
        Trade missing = buy(0, 6000), stale = buy(1, 5000), ready = buy(2, 4000);
        v.offers.put(1, offer(stale, "BUYING"));
        v.offers.put(2, offer(ready, "BOUGHT"));
        SlotBook book = new SlotBook(List.of(missing, stale, ready));
        for (int cursor = 0; cursor < 3; cursor++)
            assert book.next(v, NOW, 15, true, cursor) == ready;
        ready.observe(v.offers.get(2));
        ready.beginCollection(3000);
        assert book.next(v, NOW, 15, true, 0, Map.of(ready.id, NOW + 10000)) == ready;
        v.offers.remove(2);
        ready.settle(10, 3000);
        v.inventory.put(ready.item, 10);
        missing.review("Missing offer or unexpected stock");
        assert book.next(v, NOW, 15, true, 0, Map.of(ready.id, NOW + 4000)) == stale;
        assert book.next(v, NOW, 15, true, 0, Map.of(stale.id, NOW + 4000)) == ready;
        assert !book.safeForEntry(v);
        v.offers.put(1, offer(stale, "BOUGHT"));
        assert book.next(v, NOW, 15, true, 0, Map.of(stale.id, NOW + 4000)) == stale;
        v.offers.put(1, offer(stale, "BUYING"));
        book = new SlotBook(List.of(stale, ready));
        assert !book.stable(v) && book.safeForEntry(v);
        assert book.entrySlots(2, 3) == 1 && book.canOpen(v, 0, 77);
        v.offers.put(0, new Trade.Offer(99, 0, 1, 1, 50, 50, "BOUGHT"));
        assert !book.canOpen(v, 2, 77);
        v.inventory.clear();
        assert !book.safeForEntry(v);
    }

    private static void cancellation(Trade t, long gp) {
        t.abortSent = true;
        t.abortAt = NOW - 5000;
        t.observe(offer(t, "CANCELLED_BUY"));
        t.beginCollection(gp);
        t.settle(0, gp + 1000);
        t.updated = NOW;
    }

    private static void refunds() {
        RebidLedger r = new RebidLedger();
        r.observe(SlotBook.EMPTY, 301, 6000, NOW, 2);
        Trade a = buy(0, 6000), b = buy(1, 5000);
        r.debit(a, 5000);
        r.debit(b, 4000);
        cancellation(a, 4000);
        assert !a.refundedBuy(5000, 2);
        assert r.settled(a, 5000, 2);
        cancellation(b, 5000);
        assert r.settled(b, 6000, 2);
        r.observe(SlotBook.EMPTY, 301, 6000, NOW + 1, 2);
        assert r.get(a.item) == a && r.get(b.item) == b;
        assert a.submissionCoins == 6000 && a.coinsBefore == 4000;
        r.remove(b.item);
        assert r.get(a.item) == a;
        r.observe(SlotBook.EMPTY, 301, 5999, NOW + 2, 2);
        assert r.get(a.item) == null;
        Trade c = buy(0, 6000);
        r.debit(c, 5000);
        cancellation(c, 4500);
        assert !r.settled(c, 5500, 2);
        assert !new RebidLedger().settled(a, 5000, 2);
        Trade d = buy(0, 6000);
        r.debit(d, 5000);
        cancellation(d, 5000);
        assert !r.settled(d, 5999, 2);
    }

    private static void saleCheckpoint() {
        Trade held = buy(0, 6000);
        held.observe(offer(held, "BOUGHT"));
        held.beginCollection(5000);
        held.settle(10, 5000);
        held.beginSale(1, 150);
        held.abortAt = NOW - 1000;
        held.abortSent = true;
        held.observe(new Trade.Offer(100, 1, 10, 3, 150, 450, "CANCELLED_SELL"));
        held.beginCollection(5000);
        held.settle(7, 5441, 2);
        Trade intent = Trade.read(held.snapshot());
        intent.beginSale(2, 149);
        assert intent.reprices == 1;
        Trade restored = intent.restoreUnsentSale(held);
        assert restored.snapshot().equals(held.snapshot());
        assert restored.retrySale() && restored.reprices == 0 && restored.outstanding() == 7;
        assert SlotBook.exposure(restored) == 559;
        intent.dispatched = true;
        try {
            intent.restoreUnsentSale(held);
            throw new AssertionError("Dispatched sale restored");
        } catch (IllegalStateException expected) {
        }
    }

    private static void redistribution() {
        MarketScan.Top top = new MarketScan.Top();
        for (int i = 1; i <= 3; i++) {
            int qty = i == 1 ? 1 : 100;
            var quote =
                    new StandaloneFlipperMarket.Quote(
                            i, "Item", false, 100, 100, 150, 500, 10, 10, 0, 47, 47);
            top.add(
                    new MarketScan.Entry(
                            quote,
                            new MarketAnalysis.Prices(100, 150),
                            qty,
                            100,
                            47L * qty,
                            i == 1 ? 1000000 : 100));
        }
        var pool = top.snapshot(NOW, 3, 3, "");
        for (int cash = 300; cash <= 10000; cash += 37) {
            var result = SlotBook.allocate(pool, cash, 3, 1, new Ranking(List.of()));
            assert result.entries.size() == 3;
            assert result.entries.stream().mapToInt(e -> e.quantity).sum() == cash / 100;
            assert result.entries.stream().allMatch(e -> e.quote.id != 1 || e.quantity == 1);
        }
    }

    public static void main(String[] args) {
        priority();
        refunds();
        saleCheckpoint();
        redistribution();
        System.out.println(
                "Blocked slots, receipt priority, reserved resale slots, independent refunds and"
                        + " redistribution passed");
    }
}
