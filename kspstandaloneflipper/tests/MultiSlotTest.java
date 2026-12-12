package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public final class MultiSlotTest {
    private static final long NOW = 1800000000000L;

    private static Trade buy(int slot) {
        Trade t = new Trade(100 + slot, "Item " + slot, 10, 100, 150, slot);
        t.created = t.updated = NOW;
        t.dispatched = true;
        t.observe(offer(t, 0));
        return t;
    }

    private static Trade.Offer offer(Trade t, int filled) {
        return new Trade.Offer(
                t.item, t.slot, 10, filled, 100, 100L * filled, filled == 10 ? "BOUGHT" : "BUYING");
    }

    private static StandaloneFlipperScript.View view(int capacity) {
        StandaloneFlipperScript.View v = new StandaloneFlipperScript.View();
        v.capacity = capacity;
        v.spaces = 20;
        v.coins = 12000;
        return v;
    }

    private static void capacity(int n) {
        var v = view(n);
        List<Trade> trades = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            SlotBook book = new SlotBook(trades);
            assert book.canOpen(v, i, 100 + i);
            Trade t = buy(i);
            trades.add(t);
            v.offers.put(i, offer(t, 0));
            v.occupied.add(t.item);
            v.coins -= 1000;
        }
        SlotBook book = new SlotBook(trades);
        assert book.owned(v) == n && book.stable(v);
        assert !book.canOpen(v, n, 999) && !book.canOpen(v, 0, 999);
        assert book.next(v, NOW, 15, true, 0) == null;
        assert book.reserved == n * 1000L;
        assert book.available(v.coins, 10000, 500) == 10000 - n * 1000;
        assert book.available(v.coins, 15000, 500) == v.coins - 500;
        assert book.available(v.coins, 100, 500) == 0;
        assert book.shortestWait(t -> (n - t.slot) * 60000L) == 60000;
        assert book.shortestWait(t -> t.slot == 1 ? 0 : 60000) == 0;
        assert book.next(v, NOW + 900000, 15, true, 1).slot == 1;
        assert book.next(v, NOW + 900000, 15, true, 2).slot == 2;
        v.offers.put(0, offer(trades.get(0), 3));
        assert !book.stable(v);
        assert book.next(v, NOW, 15, true, 1) == trades.get(0);
        v.offers.put(1, offer(trades.get(1), 10));
        assert book.next(v, NOW, 15, true, 1) == trades.get(1);
        Trade receipt = trades.get(1);
        receipt.observe(v.offers.get(1));
        receipt.beginCollection(v.coins);
        assert book.next(v, NOW, 15, true, 0) == receipt;
        v.offers.remove(1);
        assert book.next(v, NOW, 15, true, 0) == receipt;
        receipt.settle(10, v.coins);
        v.spaces = 1;
        assert book.next(v, NOW, 15, true, 0) == receipt;
        assert History.position(receipt)[0].equals("-");
    }

    private static void manual() {
        var v = view(3);
        Trade ours = buy(1);
        SlotBook book = new SlotBook(List.of(ours));
        Trade.Offer manual = offer(buy(0), 10);
        v.offers.put(0, manual);
        v.occupied.add(manual.item);
        v.offers.put(1, offer(ours, 0));
        assert book.owned(v) == 1 && book.next(v, NOW, 1, true, 1) == null;
        assert !book.canOpen(v, 0, 999) && !book.canOpen(v, 2, manual.item);
        assert !book.canOpen(v, 2, ours.item) && book.canOpen(v, 2, 999);
        v.offers.remove(1);
        assert !book.vacant(v, 1) && book.vacant(v, 2);
        assert !book.canOpen(v, 1, 999);
        v.offers.put(1, manual);
        assert book.owned(v) == 0 && !book.stable(v);
        assert !book.canOpen(v, 2, 999);
        try {
            Trade duplicate = buy(0);
            duplicate.slot = 1;
            new SlotBook(List.of(ours, duplicate));
            throw new AssertionError("Conflicting slots accepted");
        } catch (IllegalStateException expected) {
        }
    }

    private static void replay() throws Exception {
        Path dir = Files.createTempDirectory("multi-ge");
        var journal = new StandaloneFlipperJournal(dir, "Account");
        Properties single = new Properties();
        try (var in = Files.newInputStream(Path.of("tests/buy-v214.properties"))) {
            single.load(in);
        }
        Trade a = Trade.read(single), b = buy(1), c = buy(2);
        journal.save(single);
        assert new SlotBook(journal.history().values()).open.size() == 1;
        journal.save(b.snapshot());
        journal.save(c.snapshot());
        a.observe(offer(a, 4));
        journal.save(a.snapshot());
        b.observe(offer(b, 10));
        b.beginCollection(5000);
        journal.save(b.snapshot());
        b.settle(10, 5000);
        b.beginSale(1, 150);
        journal.save(b.snapshot());
        b.observe(new Trade.Offer(b.item, 1, 10, 10, 150, 1500, "SOLD"));
        b.beginCollection(5000);
        journal.save(b.snapshot());
        var restart = new StandaloneFlipperJournal(dir, "ACCOUNT");
        var pending = restart.restore(new BuyLimits(), NOW);
        assert new SlotBook(pending.trades.values())
                .next(view(3), NOW, 15, true, 0)
                .id
                .equals(b.id);
        b = Trade.read(pending.last);
        b.settle(0, 6470);
        restart.save(b.snapshot(), pending.last);
        try {
            journal.save(a.snapshot(), pending.last);
            throw new AssertionError("Stale journal write accepted");
        } catch (java.io.IOException expected) {
        }
        BuyLimits limits = new BuyLimits();
        var rows = restart.restore(limits, NOW);
        SlotBook book = new SlotBook(rows.trades.values());
        assert Trade.read(rows.last).finished();
        assert book.open.size() == 2 && book.items.equals(Set.of(a.item, c.item));
        assert book.reserved == 2000;
        assert limits.remaining(a.item, 100, NOW) == 96 && limits.remaining(b.item, 100, NOW) == 90;
        assert new History.Stats(rows.trades.values(), 0).net == 470;
        Properties legacy = new Properties();
        try (var in = Files.newInputStream(Path.of("tests/steel-v201.properties"))) {
            legacy.load(in);
        }
        Trade old = Trade.read(legacy);
        assert OrphanRecovery.legacy(new SlotBook(List.of(old)).open.get(0));
    }

    private static void allocation() {
        MarketScan.Top top = new MarketScan.Top();
        for (int i = 1; i <= 8; i++) {
            var q =
                    new StandaloneFlipperMarket.Quote(
                            i, "item", false, 200, 100, 150, i * 1000, 10, 10, 0, 47, 47);
            top.add(
                    new MarketScan.Entry(
                            q, new MarketAnalysis.Prices(100, 150), 100, 200, 4700, i * 1000));
        }
        MarketScan pool = top.snapshot(NOW, 8, 8, "");
        MarketScan allocated = SlotBook.allocate(pool, 10000, 8, 100, new Ranking(List.of()));
        int cost = allocated.entries.stream().mapToInt(e -> e.quantity * e.prices.buy).sum();
        MarketScan tight = SlotBook.allocate(pool, 2450, 8, 100, new Ranking(List.of()));
        assert tight.entries.size() == 8 && tight.entries.stream().allMatch(e -> e.quantity == 3);
        assert cost <= 10000 && allocated.entries.size() == 8;
        assert allocated.entries.stream().allMatch(e -> e.quantity > 0 && e.profit >= 100);
        assert allocated.entries.stream().map(e -> e.quantity).distinct().count() > 1;
        assert SlotBook.allocate(pool, 10000, 1, 100, new Ranking(List.of())).best().quantity
                == 100;
    }

    private static void concurrentWriters() throws Exception {
        Path dir = Files.createTempDirectory("multi-writers");
        var gate = new java.util.concurrent.CyclicBarrier(2);
        var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            List<java.util.concurrent.Future<Boolean>> writes = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                Trade t = buy(i);
                writes.add(
                        pool.submit(
                                () -> {
                                    var j = new StandaloneFlipperJournal(dir, "Account");
                                    Properties expected = j.load();
                                    gate.await(5, java.util.concurrent.TimeUnit.SECONDS);
                                    try {
                                        j.save(t.snapshot(), expected);
                                        return true;
                                    } catch (java.io.IOException
                                            | java.nio.channels.OverlappingFileLockException
                                                    refused) {
                                        return false;
                                    }
                                }));
            }
            assert writes.get(0).get() != writes.get(1).get();
            assert new StandaloneFlipperJournal(dir, "Account").history().size() == 1;
        } finally {
            pool.shutdownNow();
        }
    }

    public static void main(String[] args) throws Exception {
        concurrentWriters();
        capacity(3);
        capacity(8);
        manual();
        replay();
        allocation();
        System.out.println(
                "Multi-slot scheduling, migration, receipt isolation, limits, allocation and"
                        + " accounting passed");
    }
}
