package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.nio.file.Files;
import java.util.*;

public final class IndependentRecoveryTest {
    private static final long NOW = 1800000000000L;

    private static Trade buy(int slot, long coins) {
        Trade t = new Trade(100 + slot, "Item " + slot, 10, 100, 150, slot);
        t.created = t.updated = NOW - 90000;
        t.dispatched = true;
        t.submissionCoins = coins;
        t.observe(new Trade.Offer(t.item, slot, 10, 0, 100, 0, "BUYING"));
        return t;
    }

    private static void replay() throws Exception {
        var dir = Files.createTempDirectory("rebid-checkpoint");
        var journal = new StandaloneFlipperJournal(dir, "Player");
        Trade a = buy(0, 6000), b = buy(1, 5000);
        RebidLedger r = new RebidLedger();
        r.observe(SlotBook.EMPTY, 301, 6000, NOW, 2);
        r.debit(a, 5000);
        Properties first = a.snapshot();
        r.checkpoint(first);
        journal.save(first);
        RebidLedger staged = r.copy();
        staged.debit(b, 4000);
        Properties second = b.snapshot();
        staged.checkpoint(second);
        journal.save(second, first);
        var restart = new StandaloneFlipperJournal(dir, "PLAYER").restore(new BuyLimits(), NOW);
        SlotBook positions = new SlotBook(restart.trades.values());
        RebidLedger restored = new RebidLedger();
        assert !restored.restore(restart.last, positions, 302, 4000);
        assert !restored.restore(restart.last, positions, 301, 4001);
        assert !restored.restore(b.snapshot(), positions, 301, 4000);
        assert restored.restore(restart.last, positions, 301, 4000);
        a = restart.trades.get(a.id);
        a.abortAt = NOW - 5000;
        a.abortSent = true;
        a.observe(new Trade.Offer(a.item, 0, 10, 0, 100, 0, "CANCELLED_BUY"));
        a.beginCollection(4000);
        Properties pending = a.snapshot();
        restored.checkpoint(pending);
        journal.save(pending, second);
        var after = journal.restore(new BuyLimits(), NOW);
        var replay = new RebidLedger();
        assert replay.restore(after.last, new SlotBook(after.trades.values()), 301, 5000);
        Trade receipt = Trade.read(after.last);
        receipt.settle(0, 5000);
        receipt.updated = NOW;
        assert !receipt.refundedBuy(5000, 2);
        assert replay.settled(receipt, 5000, 2);
        Properties finalRow = receipt.snapshot();
        replay.checkpoint(finalRow);
        journal.save(finalRow, pending);
        assert "5000".equals(finalRow.getProperty("gpBalance"));
        assert b.id.equals(finalRow.getProperty("gpDebits"));
        assert journal.history().size() == 2;
        assert restored.restore(finalRow, new SlotBook(journal.history().values()), 301, 5000);
        assert restored.get(a.item) == null;
    }

    private static Trade sale() {
        Trade t = buy(0, 6000);
        t.observe(new Trade.Offer(t.item, 0, 10, 10, 100, 1000, "BOUGHT"));
        t.beginCollection(5000);
        t.settle(10, 5000);
        t.beginSale(0, 150);
        t.dispatched = true;
        return t;
    }

    private static void delayed() {
        Trade t = sale();
        Trade.Offer sold = new Trade.Offer(t.item, 0, 10, 10, 150, 1500, "SOLD");
        t.observe(sold);
        t.receiptStarted = NOW - 16000;
        t.receiptWorld = 301;
        t.beginCollection(5000);
        t.review("Collection unconfirmed");
        Properties row = t.snapshot();
        t = Trade.read(row);
        var v = new StandaloneFlipperScript.View();
        v.capacity = 3;
        v.world = 301;
        v.coins = 6470;
        assert SlotBook.canCollect(sold, v);
        v.coins = Integer.MAX_VALUE - 100;
        assert !SlotBook.canCollect(sold, v);
        v.coins = 6470;
        var proof = new ReceiptRecovery();
        proof.replay(null, t, row);
        SlotBook pending = new SlotBook(List.of(t));
        assert proof.observe(pending, v, NOW, 2) == null && proof.sampling();
        v.offers.put(0, sold);
        assert proof.observe(pending, v, NOW + 1000, 2) == null && !proof.sampling();
        v.offers.clear();
        v.coins = 6469;
        assert proof.observe(pending, v, NOW + 2000, 2) == null && !proof.sampling();
        v.coins = 6470;
        assert proof.observe(new SlotBook(List.of(buy(1, 5000))), v, NOW + 3000, 2) == null
                && !proof.sampling();
        v.world = 302;
        assert proof.observe(pending, v, NOW + 4000, 2) == null && !proof.sampling();
        v.world = 301;
        assert proof.observe(pending, v, NOW + 5000, 2) == null;
        Trade recovered = proof.observe(pending, v, NOW + 6000, 2);
        assert recovered.phase == Trade.Phase.COMPLETE && recovered.net() == 470;
        assert t.phase == Trade.Phase.REVIEW && t.proceeds == 0;
        assert proof.observe(new SlotBook(List.of(recovered)), v, NOW + 7000, 2) == null
                && !proof.sampling();
        assert proof.observe(pending, v, NOW + 60000, 2) == null && proof.sampling();
        assert proof.observe(pending, v, NOW + 61000, 2).net() == 470;
    }

    private static void isolate() {
        Trade t = sale();
        t.observe(new Trade.Offer(t.item, 0, 10, 3, 150, 450, "CANCELLED_SELL"));
        t.beginCollection(5000);
        t.settle(7, 5441);
        assert t.stockReview();
        RebidLedger r = new RebidLedger();
        r.observe(SlotBook.EMPTY, 301, 6000, NOW, 2);
        Trade other = buy(1, 6000);
        r.debit(other, 5000);
        assert !r.settled(t, 5441, 2);
        Properties checkpoint = t.snapshot();
        r.checkpoint(checkpoint);
        assert other.id.equals(checkpoint.getProperty("gpDebits"));
        assert "5441".equals(checkpoint.getProperty("gpBalance"));
        var v = new StandaloneFlipperScript.View();
        v.capacity = 3;
        v.inventory.put(t.item, 7);
        SlotBook book = new SlotBook(List.of(t));
        assert book.reserved == 559 && book.entrySlots(3, 3) == 2;
        assert book.safeForEntry(v) && !book.stable(v);
        assert book.next(v, NOW, 15, true, 0) == null;
        assert book.canOpen(v, 1, 999) && !book.canOpen(v, 1, t.item);
        v.inventory.put(t.item, 6);
        assert !book.safeForEntry(v);
        v.inventory.put(t.item, 7);
        v.occupied.add(t.item);
        assert !book.safeForEntry(v);
        v.occupied.clear();
        t.review("Sale dispatch uncertain");
        assert !book.safeForEntry(v);
    }

    private static void capital() {
        var top = new MarketScan.Top();
        for (int i = 1; i <= 4; i++) {
            int price = i == 1 ? 900 : 300;
            var quote =
                    new StandaloneFlipperMarket.Quote(
                            i, "item", false, 100, price, price + 100, 500, 10, 10, 0, 50, 50);
            top.add(
                    new MarketScan.Entry(
                            quote,
                            new MarketAnalysis.Prices(price, price + 100),
                            1,
                            100,
                            50,
                            1000 / i));
        }
        var result =
                SlotBook.allocate(top.snapshot(NOW, 4, 4, ""), 1000, 3, 50, new Ranking(List.of()));
        assert result.entries.size() == 3;
        assert result.entries.stream().mapToInt(e -> e.prices.buy * e.quantity).sum() == 900;
    }

    public static void main(String[] args) throws Exception {
        replay();
        delayed();
        isolate();
        capital();
        System.out.println(
                "Durable GP checkpoints, delayed collection, review isolation and affordable slot"
                        + " planning passed");
    }
}
