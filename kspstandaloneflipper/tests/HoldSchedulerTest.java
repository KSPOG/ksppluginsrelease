package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.HoldRecoveryTest.*;

public final class HoldSchedulerTest {
    public static void main(String[] args) {
        Trade t = held();
        var v = new StandaloneFlipperScript.View();
        v.capacity = 3;
        v.spaces = 20;
        v.inventory.put(t.item, 6);
        var book = new SlotBook(List.of(t));
        assert book.entrySlots(3, 3) == 3 && book.stable(v);
        assert !book.canOpen(v, 0, t.item) && book.canOpen(v, 0, 123);
        assert book.next(v, NOW, 1, true, 0) == null;
        assert SessionPolicy.decideAt(t, NOW, true, 1, true, NOW) == SessionPolicy.Action.LOGOUT;
        assert SmartLogoutTitle.reason(book).contains("recovery");
        var orders = new ArrayList<>(book.open);
        for (int i = 0; i < 8; i++) {
            var buy = new Trade(1000 + i, "Other", 5, 100, 120, i);
            buy.phase = Trade.Phase.BUYING;
            buy.updated = NOW;
            orders.add(buy);
            v.offers.put(i, new Trade.Offer(buy.item, i, 5, 0, 100, 0, "BUYING"));
            v.occupied.add(buy.item);
            v.capacity = i < 3 ? 3 : 8;
            book = new SlotBook(orders);
            assert book.entrySlots(v.capacity - i - 1, v.capacity) == v.capacity - i - 1;
            assert book.stable(v);
        }
        var wait = SessionPolicy.Wait.shortest(book, x -> {
            assert x != t;
            return new SessionPolicy.Wait(300000, "Live");
        });
        assert wait.millis == 300000;
        v.offers.put(0, new Trade.Offer(1000, 0, 5, 5, 100, 500, "BOUGHT"));
        assert book.next(v, NOW, x -> 1, true, 0, Map.of(), x -> false, x -> true) == orders.get(1);
        v.offers.remove(0);
        orders.remove(1);
        book = new SlotBook(orders);
        assert book.next(v, NOW, x -> 1, true, 0, Map.of(), x -> false, x -> true) == t;
        v.inventory.clear();
        assert !book.stable(v) && !book.safeForEntry(v);
        assert book.next(v, NOW, 1, true, 0) == t;
    }
}
