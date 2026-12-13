package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.List;

public final class OfflineRestTest {
    // Logged wall-clock offsets with synthetic quote ages crossing the freshness boundary.
    static final long START = java.time.Instant.parse("2026-12-13T10:06:34Z").toEpochMilli();
    static Trade order(int slot) {
        Trade t = new Trade(1655 + slot, "Test", 272, 100, 150, slot);
        t.phase = Trade.Phase.BUYING;
        t.updated = START - 120000;
        return t;
    }
    static SessionPolicy.Wait check(Trade t, long now, boolean offline) {
        long low = START / 1000 - (t.slot == 1 ? 114 : 0);
        var q = new StandaloneFlipperMarket.Quote(t.item, "Test", false, 1000, 100, 150,
                3000, low, START / 1000, 0, 47, 47);
        return SessionPolicy.waitFor(t, q, now, 120, 500, 10, 10, 5, offline);
    }
    public static void main(String[] args) {
        var book = new SlotBook(List.of(order(1), order(0), order(2)));
        var rest = new SessionPolicy.Rest();
        var plan = SessionPolicy.Wait.shortest(book, t -> check(t, START, false));
        assert plan.millis == 300000;
        rest.start(1L, 308, START, START + plan.millis);
        rest.offline(START + 1000, 5);
        long now = START + 7000;
        var wait = SessionPolicy.Wait.shortest(book, t -> check(t, now, true));
        assert wait.reason.equals("Slot 2 - stale price");
        assert !rest.monitor(now, wait);
        assert rest.diagnosticDue(now, wait);
        assert !rest.diagnosticDue(now + 1000, wait);
        assert SessionPolicy.countdown(rest.deadline, now).equals("04:53");
        // No return at the former login, GE reopening or verification timestamps.
        for (int seconds : new int[]{7, 13, 15, 19, 20, 67, 299}) {
            long tick = START + seconds * 1000L;
            assert !rest.monitor(tick, SessionPolicy.Wait.shortest(book, t -> check(t, tick, true)));
            if (seconds == 67) assert rest.diagnosticDue(tick, wait);
            assert !rest.beginReturn(1L, tick, 0);
        }
        assert rest.deadline == START + 300000;
        assert !rest.beginReturn(2L, rest.deadline, 0);
        assert rest.beginReturn(1L, rest.deadline, 0);
        assert !rest.beginReturn(1L, rest.deadline, 0);
    }
}
