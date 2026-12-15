package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.List;

public final class ReviewScheduleTest {
    private static Trade missing(int item, int slot) {
        Trade t = new Trade(item, "Rune", 10, 10, 12, slot);
        t.dispatched = true;
        t.purchased = 10;
        t.cost = 100;
        t.review(OrphanRecovery.MISSING);
        return t;
    }

    public static void main(String[] args) {
        Trade a = missing(554, 0), b = missing(562, 1);
        var book = new SlotBook(List.of(a, b));
        var v = new StandaloneFlipperScript.View();
        v.capacity = v.spaces = 3;
        v.world = 301;
        var scheduler = new AutomaticReview();
        scheduler.refresh(book, v);
        v.offers.put(2, new Trade.Offer(b.item, 2, 1, 0, 5, 0, "BUYING"));
        assert scheduler.needed(book, v, 1000);
        scheduler.finish(1000);
        assert !scheduler.needed(book, v, 2000);
        v.offers.clear();
        assert scheduler.needed(book, v, 2001);
        scheduler.finish(2001);
        assert !scheduler.needed(book, v, 3000);
        assert scheduler.needed(book, v, 61000);
        var delay = new ReviewSchedule();
        delay.defer(a, 301, 1000, "pending");
        assert delay.pending(b, 301, 1001) == null;
        assert delay.pending(a, 301, 1001).equals("pending");
        a.updated++;
        assert delay.pending(a, 301, 1002) == null;
        delay.defer(a, 301, 1003, "pending");
        assert delay.pending(a, 302, 1004) == null;
        Trade live = new Trade(558, "Mind rune", 10, 10, 12, 0);
        live.phase = Trade.Phase.BUYING;
        book = new SlotBook(List.of(a, b, live));
        v.offers.put(0, new Trade.Offer(999, 0, 10, 10, 10, 100, "BOUGHT"));
        assert !book.hasReadyCollection(v);
        v.offers.put(0, new Trade.Offer(live.item, 0, 10, 10, 10, 100, "BOUGHT"));
        assert book.hasReadyCollection(v) && book.next(v, 5000, 10, true, 0) == live;

        // Unchanged REVIEW entries yield without delaying independent receipts.
        delay.deferMatching(a, v, 5000);
        delay.deferMatching(b, v, 5000);
        var pending = delay.schedulingDelays(book, v, 5001, java.util.Map.of());
        assert pending.size() == 2;
        assert pending.get(a.id) == 65000L;
        assert book.next(v, 5001, 10, true, 0, pending) == live;
        var reviews = new SlotBook(List.of(a, b));
        assert reviews.next(v, 5001, 10, true, 0, pending) == null;
        v.offers.put(1, new Trade.Offer(b.item, 1, 10, 0, 12, 0, "SELLING"));
        pending = delay.schedulingDelays(reviews, v, 5002, java.util.Map.of());
        assert pending.containsKey(a.id) && !pending.containsKey(b.id);
        assert reviews.next(v, 5002, 10, true, 0, pending) == b;
        assert delay.schedulingDelays(reviews, v, 65000, java.util.Map.of()).isEmpty();
        delay.deferMatching(a, v, 66000);
        v.world = 302;
        assert delay.schedulingDelays(reviews, v, 66001, java.util.Map.of()).isEmpty();

        // Deferrals must not survive account changes, position updates or lifecycle resets.
        delay.deferMatching(a, v, 67000);
        v.name = "Other account";
        assert delay.schedulingDelays(reviews, v, 67001, java.util.Map.of()).isEmpty();
        delay.deferMatching(a, v, 68000);
        a.updated++;
        assert delay.schedulingDelays(reviews, v, 68001, java.util.Map.of()).isEmpty();
        delay.deferMatching(a, v, 69000);
        delay.clear();
        assert delay.schedulingDelays(reviews, v, 69001, java.util.Map.of()).isEmpty();
        delay.deferMatching(a, v, 70000);
        assert delay.schedulingDelays(reviews, v, 69999, java.util.Map.of()).isEmpty();

        // Removed positions must not retain obsolete scheduling state.
        delay.deferMatching(a, v, 71000);
        delay.retain(new SlotBook(List.of(b)));
        assert delay.schedulingDelays(reviews, v, 71001, java.util.Map.of()).isEmpty();
    }
}
