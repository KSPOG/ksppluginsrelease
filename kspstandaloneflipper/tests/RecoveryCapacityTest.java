package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Map;
import net.runelite.client.plugins.microbot.util.grandexchange.GrandExchangeSlots;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.HoldRecoveryTest.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperScript.buySlot;

public final class RecoveryCapacityTest {
    private static void fill(int capacity, int holds) throws Exception {
        var v = new StandaloneFlipperScript.View();
        v.capacity = capacity;
        v.spaces = 27 - holds;
        v.coins = 500000;
        var rows = new ArrayList<Trade>();
        var dir = Files.createTempDirectory("full-book");
        var journal = new StandaloneFlipperJournal(dir, "Player");
        for (int i = 0; i < holds; i++) {
            var t = held();
            t.item = 500 + i;
            t.slot = i % capacity;
            t.updated = NOW;
            v.inventory.put(t.item, 6);
            rows.add(t);
            journal.save(t.snapshot());
        }
        var slots = GrandExchangeSlots.values();
        for (int i = 0; i < capacity; i++) {
            var book = new SlotBook(rows);
            assert book.parked() == holds && book.active.size() == i;
            assert book.entrySlots(v) == capacity - i && book.owned(v) == i;
            assert book.stable(v);
            assert book.next(v, NOW, 20, true, i) == null;
            assert buySlot(book, v, 500, slots) == null;
            int id = 1000 + i;
            assert buySlot(book, v, id, slots) == slots[i];
            var buy = new Trade(id, "Other", 10, 100, 120, i);
            buy.updated = NOW - 10000;
            buy.dispatched = true;
            var offer = new Trade.Offer(id, i, 10, 0, 100, 0, "BUYING");
            buy.observe(offer);
            rows.add(buy);
            journal.save(buy.snapshot());
            v.offers.put(i, offer);
            v.occupied.add(id);
            v.coins -= 1000;
        }
        var state = new StandaloneFlipperJournal(dir, "Player").startup(new BuyLimits(), NOW);
        var full = new SlotBook(state.trades.values());
        assert full.open.size() == capacity + holds && full.active.size() == capacity;
        assert full.entrySlots(v) == 0 && full.owned(v) == capacity && full.stable(v);
        assert full.riskExposure == 600L * holds + 1000L * capacity;
        assert full.next(v, NOW, t -> 20, true, 0, Map.of(), t -> false, t -> true) == null;
        assert buySlot(full, v, 3000, slots) == null;
        assert SessionPolicy.checkAt(full, NOW - 60000, 2) == NOW + 110000;
        assert full.shortestWait(t -> t.recoveryHold() ? 0 : 1234) == 1234;
        v.offers.put(0, new Trade.Offer(1000, 0, 10, 10, 100, 1000, "BOUGHT"));
        assert full.next(v, NOW, 20, true, 0).item == 1000;
        assert v.inventory.size() == holds && v.inventory.values().stream().allMatch(n -> n == 6);
    }

    public static void main(String[] args) throws Exception {
        fill(3, 2);
        fill(3, 8);
        fill(8, 8);
    }
}
