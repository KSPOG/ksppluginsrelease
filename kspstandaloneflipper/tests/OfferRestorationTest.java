package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.nio.file.Files;
import java.util.List;

public final class OfferRestorationTest {
    private static Trade.Offer offer(int slot, int quantity, int fill, int price, String state) {
        return new Trade.Offer(558, slot, quantity, fill, price, (long) fill * price, state);
    }

    private static void spreadCapital() {
        MarketScan.Top top = new MarketScan.Top();
        for (int id = 1; id <= 8; id++) {
            var q = new StandaloneFlipperMarket.Quote(id, "Item", true, 1000, 100, 150,
                    1000, 900, 900, 1, 47, 47);
            top.add(new MarketScan.Entry(q, new MarketAnalysis.Prices(100, 150), 800, 1000,
                    37600, id == 1 ? 1_000_000_000 : 100));
        }
        var plan = SlotBook.allocate(top.snapshot(1, 8, 8, ""), 80000, 8, 47, new Ranking(List.of()));
        assert plan.entries.size() == 8;
        assert plan.entries.stream().mapToInt(e -> e.quantity).sum() == 800;
        assert plan.entries.stream().allMatch(e -> e.quantity > 0 && e.quantity <= 180);
    }

    public static void main(String[] args) throws Exception {
        spreadCapital();
        Trade buy = new Trade(558, "Mind rune", 100, 2, 4, 0);
        buy.dispatched = true;
        buy.submissionCoins = 5000;
        buy.offerWorld = 302;
        buy.observe(offer(0, 100, 25, 2, "BUYING"));
        buy.review(OrphanRecovery.MISSING);
        var journal = new StandaloneFlipperJournal(Files.createTempDirectory("restore"), "Player");
        journal.save(buy.snapshot());
        var saved = journal.history().get(buy.id);
        var book = new SlotBook(List.of(saved));
        assert book.reserved == 200 && book.managedExposure == 50;
        var v = new StandaloneFlipperScript.View();
        v.capacity = 8;
        v.world = 302;
        v.occupied.add(558);
        var recovery = new OfferRecovery();
        for (var bad : List.of(offer(0, 100, 24, 2, "BUYING"), offer(0, 100, 25, 3, "BUYING"),
                offer(0, 101, 25, 2, "BUYING"), offer(0, 100, 25, 2, "SELLING"))) {
            v.offers.put(0, bad);
            assert recovery.observe(saved, book, v, 1000) == null && !recovery.sampling();
        }
        v.offers.put(0, offer(0, 100, 40, 2, "CANCELLED_BUY"));
        v.offers.put(1, offer(1, 100, 40, 2, "BUYING"));
        assert recovery.observe(saved, book, v, 1000) == null && !recovery.sampling();
        v.offers.remove(1);
        v.world++;
        assert recovery.observe(saved, book, v, 1000) == null && !recovery.sampling();
        v.world--;
        Trade legacy = Trade.read(saved.snapshot());
        legacy.phase = Trade.Phase.BUYING;
        legacy.reason = "";
        legacy.offerWorld = 0;
        legacy.reviewSide = null;
        var old = legacy.snapshot();
        old.setProperty("gpWorld", "302");
        legacy.phase = Trade.Phase.REVIEW;
        legacy.reason = OrphanRecovery.MISSING;
        assert recovery.observe(legacy, book, v, 1000) == null && !recovery.sampling();
        recovery.replay(Trade.read(old), old);
        recovery.replay(legacy, legacy.snapshot());
        assert recovery.observe(legacy, book, v, 1000) == null && recovery.sampling();
        assert recovery.observe(legacy, book, v, 2000).purchased == 40;
        saved.dispatched = false;
        assert recovery.observe(saved, book, v, 1000) == null && !recovery.sampling();
        saved.dispatched = true;
        assert recovery.observe(saved, book, v, 1000) == null && recovery.sampling();
        Trade partial = recovery.observe(saved, book, v, 2000);
        assert partial.purchased == 40 && partial.cost == 80 && partial.phase == Trade.Phase.BUYING;
        assert saved.phase == Trade.Phase.REVIEW && saved.purchased == 25;
        partial.beginCollection(4800);
        partial.settle(40, 4920);
        partial.beginSale(1, 4);
        partial.dispatched = true;
        partial.offerWorld = 302;
        partial.observe(offer(1, 40, 5, 4, "SELLING"));
        partial.review(OrphanRecovery.MISSING);
        book = new SlotBook(List.of(partial));
        v.offers.clear();
        v.offers.put(1, offer(1, 40, 20, 4, "SELLING"));
        assert recovery.observe(partial, book, v, 3000) == null;
        v.offers.put(1, offer(1, 40, 40, 4, "SOLD"));
        assert recovery.observe(partial, book, v, 4000) == null;
        Trade sale = recovery.observe(partial, book, v, 5000);
        assert sale.sold == 40 && sale.proceeds == 0 && sale.phase == Trade.Phase.SELLING;
        sale.beginCollection(4920);
        sale.settle(0, 5080);
        assert sale.phase == Trade.Phase.COMPLETE && sale.net() == 80;
        System.out.println("Partial buys, sales, ownership, two-sample restoration and receipts passed");
    }
}
