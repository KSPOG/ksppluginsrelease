package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import static net.runelite.client.plugins.microbot.kspstandaloneflipper.SessionPolicy.*;

public final class SessionPolicyTest {
    private static void funding() {
        assert topUp(100, 1000, 900, 0, 50) == 850;
        assert topUp(100, 1000, 900, 400, 50) == 350;
        assert topUp(100, 30, 900, 0, 50) == 30;
        assert topUp(100, -1, 900, 0, 50) == 0;
        assert topUp(100, 1000, 0, 0, 200) == 0;
        assert topUp(100, 1000, 90, 0, 10) == 0;
        assert topUp(Integer.MAX_VALUE - 1, 500, Integer.MAX_VALUE, 0, 100) == 1;
        Withdrawal w = new Withdrawal(100, 1000, 350, 500);
        assert w.check(100, 1000, 1000) == Receipt.PENDING;
        assert w.check(450, 1000, 1000) == Receipt.PENDING;
        assert w.check(100, 650, 1000) == Receipt.PENDING;
        assert w.check(450, 650, 1000) == Receipt.CONFIRMED;
        assert w.check(451, 650, 1000) == Receipt.MISMATCH;
        assert w.check(100, -1, 12500) == Receipt.MISMATCH;
        try {
            new Withdrawal(0, 5, 6, 0);
            throw new AssertionError();
        } catch (IllegalArgumentException expected) {
        }
    }

    private static void waiting() {
        Rest rest = new Rest();
        rest.start("profile", 301, 100);
        rest.offline(200, 2);
        assert rest.world == 301;
        assert !rest.canReturn("profile", 120199);
        assert rest.canReturn("profile", 120200);
        assert !rest.canReturn("other", 120200);
        assert !rest.canReturn("profile", 180200);
        rest.clear();
        assert !rest.canReturn("profile", 120200);
        rest.start("profile", 302, 0);
        rest.offline(16000, 1);
        assert rest.phase == Rest.Phase.ONLINE;
        assert minutes(-1) == 60000 && minutes(Integer.MAX_VALUE) == 86400000L;
    }

    private static void offers() {
        Trade t = new Trade(42, "Item", 10, 50, 100, 3);
        Trade.Offer pending = new Trade.Offer(42, 3, 10, 2, 50, 100, "BUYING");
        t.observe(pending);
        t.updated = 0;
        assert same(t, pending);
        assert !same(t, null);
        assert !same(t, new Trade.Offer(42, 2, 10, 2, 50, 100, "BUYING"));
        assert !same(t, new Trade.Offer(42, 3, 10, 3, 50, 150, "BUYING"));
        assert !same(t, new Trade.Offer(42, 3, 10, 2, 50, 100, "SELLING"));
        assert decide(t, 300000, 0, false, 15, true, 5) == Action.LOGOUT;
        assert decide(t, 300000, 299999, false, 15, true, 5) == Action.MONITOR;
        assert decide(t, 900000, 0, false, 15, true, 5) == Action.STALE;
        assert decide(t, 900000, 0, true, 15, true, 5) == Action.ABORT;
        t.abortAt = 900000;
        t = Trade.read(t.snapshot());
        assert decide(t, 914999, 0, true, 15, true, 5) == Action.CONFIRM_ABORT;
        assert decide(t, 915000, 0, true, 15, true, 5) == Action.REVIEW;
        t.observe(new Trade.Offer(42, 3, 10, 3, 50, 150, "CANCELLED_BUY"));
        assert !same(t, pending);
        assert decide(t, 915000, 0, true, 15, true, 5) == Action.MONITOR;
        t.beginCollection(0);
        t.settle(3, 350);
        assert t.phase == Trade.Phase.HELD;
        t.phase = Trade.Phase.SELL_INTENT;
        t.terminal = "";
        t.abortAt = 0;
        Trade.Offer sale = new Trade.Offer(42, 3, 3, 0, 100, 0, "SELLING");
        t.observe(sale);
        assert same(t, sale);
        t.observe(new Trade.Offer(42, 3, 3, 3, 100, 300, "SOLD"));
        assert !same(t, sale);
        assert decide(t, 9999999, 0, true, 15, true, 5) == Action.MONITOR;
    }

    public static void main(String[] args) {
        funding();
        waiting();
        offers();
        System.out.println(
                "Funding receipts, profile-bound waiting, stale actions and restart passed");
    }
}
