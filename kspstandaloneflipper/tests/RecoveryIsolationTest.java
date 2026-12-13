package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.List;
import java.util.Map;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.HoldRecoveryTest.*;

public final class RecoveryIsolationTest {
    public static void main(String[] args) {
        Trade a = held(), b = held();
        b.item = 554;
        b.slot = 7; // A prior members slot is irrelevant to stock on a free world.
        var v = new StandaloneFlipperScript.View();
        v.capacity = 3;
        v.spaces = 24;
        v.inventory.put(a.item, 6);
        v.inventory.put(b.item, 6);
        var book = new SlotBook(List.of(a, b));
        v.offers.put(0, new Trade.Offer(900, 0, 1, 0, 10, 0, "SELLING"));
        assert book.entrySlots(v) == 2 && book.safeForEntry(v);
        assert !book.canOpen(v, 1, 900);
        v.name = "Player";
        v.world = 302;
        v.freshBank = true;
        v.bank = 10000;
        v.bankEpoch = 5;
        v.bankItems.put(800, 12L);
        var row = new BankSale(v, 800, "Other", null, 150, NOW);
        assert row.valid(v, book, 10, NOW);
        var intent = row.intent(10, NOW);
        var pending = new SlotBook(List.of(a, b, intent));
        assert new BankSale(v, 800, "Other", intent, 150, NOW).valid(v, pending, 10, NOW);
        assert !row.valid(v, pending, 10, NOW);
        v.freshBank = false;
        assert !book.canOpen(v, 0, 800) && book.canOpen(v, 1, 800);
        assert !book.canOpen(v, 1, b.item);
        v.inventory.put(a.item, 5);
        assert !book.canOpen(v, 1, 800) && !book.stable(v);
        v.inventory.put(a.item, 6);
        v.offers.put(0, new Trade.Offer(a.item, 0, 1, 0, 10, 0, "SELLING"));
        assert !book.safeForEntry(v);
        v.offers.clear();
        assert book.next(v, NOW, t -> 1, true, 0, Map.of(a.id, NOW + 1000),
                t -> false, t -> true) == b;
        var ordinary = new Trade(23, "Purchased", 10, 100, 120, 1);
        ordinary.phase = Trade.Phase.HELD;
        ordinary.cost = 1000;
        ordinary.purchased = 10;
        v.inventory.put(23, 10);
        book = new SlotBook(List.of(a, b, ordinary));
        assert book.entrySlots(v) == 2;
        v.offers.put(1, new Trade.Offer(901, 1, 1, 0, 10, 0, "BUYING"));
        v.offers.put(2, new Trade.Offer(902, 2, 1, 0, 10, 0, "BUYING"));
        assert book.entrySlots(v) == 0;
        assert book.next(v, NOW, t -> 1, true, 0, Map.of(), t -> false, t -> true) == ordinary;
        v.offers.remove(2);
        assert book.entrySlots(v) == 1;
        assert book.next(v, NOW, t -> 1, true, 0, Map.of(ordinary.id, NOW + 1000),
                t -> false, t -> t == b) == b;
    }
}
