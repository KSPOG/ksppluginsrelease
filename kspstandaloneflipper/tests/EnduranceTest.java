package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.nio.file.Files;
import java.util.*;

public final class EnduranceTest {
    private static final long NOW = 1800000000000L;

    private static void disconnects(int slots) throws Exception {
        var dir = Files.createTempDirectory("disconnect");
        var journal = new StandaloneFlipperJournal(dir, "Test");
        var v = new StandaloneFlipperScript.View();
        v.capacity = slots;
        v.world = slots == 3 ? 301 : 302;
        v.coins = 400000;
        for (int i = 0; i < slots; i++) {
            Trade t = new Trade(500 + i, "Item " + i, 100, 5, 7, i);
            t.created = t.updated = NOW;
            t.dispatched = true;
            t.observe(new Trade.Offer(t.item, i, 100, 100, 5, 500, "BOUGHT"));
            t.receiptStarted = NOW;
            t.receiptWorld = v.world;
            t.beginCollection(v.coins);
            t.review("Collection unconfirmed");
            journal.save(t.snapshot());
        }
        for (int i = 0; i < slots; i++) {
            long now = NOW + (i + 1) * 86400000L;
            var state = new StandaloneFlipperJournal(dir, "Test").startup(new BuyLimits(), now);
            var positions = new SlotBook(state.trades.values());
            assert positions.reserved == slots * 500 && positions.open.size() == slots;
            assert state.receipts.observe(positions, v, now, 2) == null;
            v.inventory.put(500 + i, 100);
            assert state.receipts.observe(positions, v, now + 1000, 2) == null;
            state.receipts.clear();
            assert state.receipts.observe(positions, v, now + 2000, 2) == null;
            Trade next = state.receipts.observe(positions, v, now + 3000, 2);
            assert next != null && next.item == 500 + i && next.phase == Trade.Phase.HELD;
            var row = next.snapshot();
            state.receipts.stage(state.trades.get(next.id), next, row);
            journal.save(row, state.last);
        }
        var result = journal.startup(new BuyLimits(), NOW + 10 * 86400000L);
        assert result.trades.values().stream().allMatch(t -> t.phase == Trade.Phase.HELD);
        assert new History.Stats(result.trades.values(), 0).net == 0;
    }

    public static void main(String[] args) throws Exception {
        disconnects(3);
        disconnects(8);
        PriceHistory history = PriceHistory.EMPTY;
        for (int tick = 0; tick < 604800; tick += 60) {
            long now = NOW / 1000 + tick;
            history = history.update(now, now / 300 * 300 - 300, 100, 110, 150);
            assert history.samples <= 12;
        }
        assert history.samples == 12;
        List<Trade> trades = new ArrayList<>();
        long expected = 0;
        for (int i = 0; i < 25000; i++) {
            Trade t = new Trade(100 + i % 100, "Item", 10, 100, 120, i % 8);
            t.created = NOW + i * 60000L;
            t.updated = t.created + 30000;
            t.openingCapital = 500000;
            t.phase = Trade.Phase.COMPLETE;
            t.purchased = t.sold = 10;
            t.cost = 1000;
            t.proceeds = t.saleValue = i % 7 == 0 ? 980 : 1050;
            trades.add(t);
            expected += t.net();
        }
        var data = new ProfitDashboard.Snapshot(trades);
        assert new History.Stats(trades, 0).net == expected;
        assert data.profit[25000] == expected && data.capital[25000] == 500000 + expected;
        assert new Ranking(trades).itemRows().length == 100;
        assert new ProfitDashboard.Snapshot(trades, data).profit == data.profit;
        long[] points = data.profit.clone();
        points[117] = -9999999;
        points[118] = 9999999;
        int[] selected = ProfitDashboard.chartIndices(points, 1024);
        assert selected.length <= 2050 && selected[0] == 0 && selected[selected.length - 1] == 25000;
        assert Arrays.binarySearch(selected, 117) >= 0 && Arrays.binarySearch(selected, 118) >= 0;
        for (int i = 1; i < selected.length; i++) assert selected[i] > selected[i-1];
        System.out.println("3/8-slot reconnects, seven simulated days and 25,000 settlements passed");
    }
}
