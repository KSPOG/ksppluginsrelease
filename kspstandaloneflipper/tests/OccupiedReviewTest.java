package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.OrphanRecovery.Action.*;

public final class OccupiedReviewTest {
    private static final long NOW = 1800000000000L;

    private static Trade buy(int id, int slot, int qty) {
        Trade t = new Trade(id, "Item " + id, qty, 10, 12, slot);
        t.dispatched = true;
        t.offerWorld = 301;
        t.created = t.updated = NOW - 20000;
        t.phase = Trade.Phase.BUYING;
        t.submissionCoins = 1000;
        return t;
    }

    private static void run(int conflict) {
        Trade missing = buy(558, 0, 10);
        missing.review(OrphanRecovery.MISSING);
        Trade live = buy(554, 1, conflict == 3 ? 10 : 20);
        live.submissionCoins = 900;
        SlotBook book = new SlotBook(List.of(missing, live));
        var v = new StandaloneFlipperScript.View();
        v.capacity = 3;
        v.name = "Test";
        v.world = 301;
        v.coins = 1000 - 10 * live.requested;
        v.bank = 5000;
        v.offers.put(0, new Trade.Offer(999, 0, 1, 0, 5, 0, "BUYING"));
        v.offers.put(1, new Trade.Offer(554, 1, live.requested, 0, 10, 0, "BUYING"));
        v.offers.put(2, new Trade.Offer(777, 2, 1, 1, 4, 4, "SOLD"));
        v.occupied.addAll(List.of(999, 554, 777));
        Properties p = new Properties();
        p.setProperty("reviewBalance", Long.toString(v.coins - 100));
        p.setProperty("reviewWorld", "301");
        p.setProperty("reviewDebits", String.join(",", new TreeSet<>(List.of(missing.id, live.id))));
        var proof = new OrphanRecovery(missing, v.name, v.world, NOW, 0, 1000);
        proof.monitor(book, v.coins, p);
        assert proof.observe(missing, v, NOW, true, false, false) == WAIT;
        if (conflict == 1) v.offers.put(2, new Trade.Offer(558, 2, 10, 0, 10, 0, "BUYING"));
        assert proof.observe(missing, v, NOW + 1000, true, false, false) == WAIT;
        v.offers.remove(2);
        assert proof.observe(missing, v, NOW + 3000, true, false, false) == CLOSE_GE;
        if (conflict == 2) {
            v.offers.put(1, new Trade.Offer(554, 1, 20, 20, 10, 200, "BOUGHT"));
            assert book.next(v, NOW + 3500, 15, false, 0) == live;
        }
        assert proof.observe(missing, v, NOW + 4000, false, true, true) == WAIT;
        assert proof.observe(missing, v, NOW + 5000, false, true, true) == WAIT;
        if (conflict == 4) v.coins++;
        assert proof.observe(missing, v, NOW + 7000, false, true, true)
                == (conflict == 0 ? ARCHIVE : MANUAL);
        if (conflict == 0) {
            proof.archive(missing);
            assert new SlotBook(List.of(missing, live)).reserved == 200;
        }
        assert v.offers.get(0).item == 999 && live.phase == Trade.Phase.BUYING;
    }

    public static void main(String[] args) {
        for (int conflict = 0; conflict <= 4; conflict++) run(conflict);
    }
}
