package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.List;
import net.runelite.api.GameState;
import net.runelite.client.plugins.microbot.util.security.LoginIndex;
import net.runelite.client.plugins.microbot.util.security.LoginLockout;
import net.runelite.client.plugins.microbot.util.security.LoginManager;

public final class SmartSessionTest {
    private static final long NOW = 1800000000000L;

    private static StandaloneFlipperMarket.Quote quote(int id, int volume) {
        return new StandaloneFlipperMarket.Quote(id, "Item", false, 1000, 100, 150,
                volume, NOW / 1000, NOW / 1000, 0, 47, 47);
    }

    private static AdaptivePolicy policy(StandaloneFlipperConfig c) {
        return new AdaptivePolicy(c, SlotBook.EMPTY, 500000, new Ranking(List.of()));
    }

    private static void slots() {
        AdaptivePolicy p = policy(new StandaloneFlipperConfig() {});
        assert p.waitMinutes == 2 && p.restMinutes == 5;
        assert policy(new StandaloneFlipperConfig() {
            public boolean manualTiming() { return true; }
            public int waitMinutes() { return 11; }
        }).waitMinutes == 11;
        Trade buy = new Trade(42, "A", 10, 100, 150, 0);
        buy.phase = Trade.Phase.BUYING;
        buy.updated = NOW - 120000;
        Trade sell = new Trade(43, "B", 5, 100, 150, 1);
        sell.phase = Trade.Phase.SELLING;
        sell.purchased = 5;
        sell.updated = buy.updated;
        SlotBook book = new SlotBook(List.of(buy, sell));
        // New offers and partial fills must not move the online deadline.
        long started = NOW - 300000;
        long deadline = SessionPolicy.checkAt(book, started, 5);
        assert deadline == NOW;
        sell.updated = NOW - 1000;
        assert SessionPolicy.checkAt(new SlotBook(List.of(buy, sell)), started, 5) == deadline;
        assert SessionPolicy.decideAt(sell, NOW, false, 15, true, deadline)
                == SessionPolicy.Action.LOGOUT;
        assert SessionPolicy.checkAt(book, 0, 5) == Long.MAX_VALUE;
        assert SessionPolicy.checkAt(book, NOW, 5) == NOW + 300000;
        sell.updated = buy.updated;
        assert SessionPolicy.decide(buy, NOW, NOW - 200000, false, 5, true, p.waitMinutes)
                == SessionPolicy.Action.LOGOUT;
        assert SessionPolicy.decide(buy, NOW, NOW - 20000, false, 5, true, p.waitMinutes)
                == SessionPolicy.Action.MONITOR;
        SessionPolicy.Wait result = SessionPolicy.Wait.shortest(book, t ->
                SessionPolicy.waitFor(t, quote(t.item, 3000), NOW, 120, 500, 10, 10, 5, false));
        assert result.millis == 120000 && result.reason.equals("Slot 2");
        sell.sold = 4;
        result = SessionPolicy.Wait.shortest(book, t ->
                SessionPolicy.waitFor(t, quote(t.item, 3000), NOW, 120, 500, 10, 10, 5, false));
        assert result.millis == 0 && result.reason.contains("Slot 2");
        buy.updated = NOW - 250000;
        assert SessionPolicy.waitFor(buy, quote(42, 3000), NOW, 120, 500, 10, 5, 5, false)
                .millis == 0;
        assert SessionPolicy.waitFor(buy, quote(42, 3000), NOW, 120, 500, 10, 5, 5, true)
                .millis == 35000;
        assert SessionPolicy.waitFor(buy, null, NOW, 120, 500, 10, 5, 5, true)
                .reason.contains("no current quote");
        assert SessionPolicy.waitFor(buy, quote(42, 100), NOW, 120, 500, 10, 5, 5, true)
                .reason.contains("low liquidity");
        // Low liquidity permits a bounded session; expired prices and pending
        // cancellations must still prevent an unverified departure.
        buy.updated = NOW - 120000;
        SessionPolicy.Wait thin = SessionPolicy.waitFor(buy, quote(42, 100), NOW,
                120, 500, 10, 10, 5, false);
        assert thin.millis == 60000 && thin.reason.contains("low liquidity recheck");
        // An expired quote cannot safely predict a fill, so remain online.
        StandaloneFlipperMarket.Quote stale = new StandaloneFlipperMarket.Quote(
                42, "Item", false, 1000, 100, 150, 3000,
                NOW / 1000 - 3600, NOW / 1000 - 3600, 0, 47, 47);
        SessionPolicy.Wait expired = SessionPolicy.waitFor(buy, stale, NOW,
                120, 500, 10, 10, 5, false);
        assert expired.millis == 0 && expired.reason.contains("stale price");
        buy.abortAt = NOW - 1000;
        assert SessionPolicy.waitFor(buy, stale, NOW,
                120, 500, 10, 10, 5, false).urgent;
        buy.abortAt = 0;
        buy.updated = NOW - 10 * 60000;
        assert SessionPolicy.waitFor(buy, quote(42, 100), NOW,
                120, 500, 10, 10, 5, false).millis == 0;
        assert SessionPolicy.waitFor(buy, stale, NOW,
                120, 500, 10, 10, 5, false).millis == 0;
    }

    private static void departureRegression() {
        Trade first = new Trade(1655, "A", 272, 100, 150, 0);
        first.phase = Trade.Phase.BUYING;
        first.updated = NOW - 12 * 60000L;
        Trade second = new Trade(1656, "B", 272, 100, 150, 1);
        second.phase = Trade.Phase.BUYING;
        second.updated = NOW - 120000;
        var book = new SlotBook(List.of(first, second));
        var both = SessionPolicy.Wait.shortest(book, t ->
                SessionPolicy.departure(t, t == first ? quote(t.item, 100) : null,
                        NOW, 120, 500, 10, 5, 5, false, false, false));
        assert both.millis == 60000 : both.reason;
        assert both.reason.contains("Slot 1") || both.reason.contains("Slot 2");
        assert SessionPolicy.departure(first, null, NOW, 120, 500, 10, 5, 5,
                false, false, false).millis == 60000;
        assert SessionPolicy.departure(first, quote(first.item, 0), NOW,
                120, 500, 10, 5, 5, false, false, false).millis == 60000;
        assert SessionPolicy.departure(first, quote(first.item, 0), NOW,
                120, 500, 10, 5, 5, false, true, false).millis == 0;
        assert SessionPolicy.decideAt(first, NOW, false, 5, true, NOW - 1000)
                == SessionPolicy.Action.STALE;
        assert SessionPolicy.decideAt(first, NOW, true, 5, true, NOW - 1000)
                == SessionPolicy.Action.ABORT;
        assert SessionPolicy.departure(first, quote(first.item, 100), NOW,
                120, 500, 10, 5, 5, true, false, false).millis == 0;
        Trade protectedSale = new Trade(1657, "Protected sale", 10, 100, 150, 3);
        protectedSale.phase = Trade.Phase.SELLING;
        protectedSale.purchased = 10;
        protectedSale.updated = NOW - 12 * 60000L;
        assert SessionPolicy.departure(protectedSale, quote(protectedSale.item, 100),
                NOW, 120, 500, 10, 5, 5, true, true, true).millis == 60000;
        assert SessionPolicy.departure(protectedSale, null,
                NOW, 120, 500, 10, 5, 5, true, true, true).millis == 60000;
        var bad = new StandaloneFlipperMarket.Quote(first.item, "A", false, 1000, 100, 150,
                100, NOW / 1000 - 7200, NOW / 1000 - 7200, 0, 47, 47);
        assert SessionPolicy.departure(first, bad, NOW, 120, 500, 10, 5, 5,
                false, false, false).millis == 60000;
        first.abortAt = NOW - 1000;
        assert SessionPolicy.departure(first, null, NOW, 120, 500, 10, 5, 5,
                false, false, false).urgent;
        first.abortAt = 0;
        Trade sale = new Trade(2000, "Sale", 10, 100, 150, 2);
        sale.phase = Trade.Phase.SELLING;
        sale.purchased = 10;
        sale.bankUnits = 10;
        assert SessionPolicy.departure(sale, null, NOW, 120, 500, 10, 5, 5,
                false, false, false).millis == 0;
        assert SessionPolicy.departure(first, quote(first.item, 100), NOW,
                120, 500, 10, 5, 5, true, false, false).reason.contains("cancellation");
        // Approaching cancellation can shorten a rest, but a truly due cancellation wins.
        first.updated = NOW - 240000;
        assert SessionPolicy.departure(first, null, NOW, 120, 500, 10, 5, 5,
                true, false, false).millis == 45000;
        first.updated = NOW - 300000;
        assert SessionPolicy.departure(first, null, NOW, 120, 500, 10, 5, 5,
                true, false, false).millis == 0;
        // The confirmed offer and buy/sell accounting never mutate during a departure check.
        String snapshot = first.snapshot().toString();
        SessionPolicy.departure(first, quote(first.item, 100), NOW,
                120, 500, 10, 5, 5, false, false, false);
        assert first.snapshot().toString().equals(snapshot);
    }

    private static void returns() {
        SessionPolicy.Rest rest = new SessionPolicy.Rest();
        assert !rest.beginReturn(1L, NOW, 0);
        rest.start(1L, 301, NOW, NOW + 180000);
        assert !rest.beginReturn(1L, NOW, 0);
        rest.offline(NOW + 1000, 5);
        assert !rest.shorten(NOW + 2000, 300000);
        assert rest.shorten(NOW + 3000, 60000);
        long due = NOW + 63000;
        assert rest.deadline == due;
        assert !rest.beginReturn(1L, due - 1, 0);
        assert !rest.beginReturn(2L, due, 0);
        for (int index : new int[] {-1, 1, 2, 3, 4, 14, 24, 33, 34, 999})
            assert !rest.beginReturn(1L, due, index);
        assert rest.beginReturn(1L, due, 10);
        assert rest.phase == SessionPolicy.Rest.Phase.RETURNING;
        assert !rest.beginReturn(1L, due + 60000, 10);
        rest.clear();
        assert rest.world == 0 && rest.profile == null && rest.deadline == 0;
        rest.start(1L, 301, NOW, due);
        rest.offline(NOW, 5);
        assert !rest.beginReturn(1L, due + 60000, 0);
        rest.clear();
        assert !rest.beginReturn(1L, due, 0);
        assert SessionPolicy.nearIdle(990, 900, 1000);
        assert !SessionPolicy.nearIdle(500, 999, 1000);
        assert !SessionPolicy.nearIdle(1, 1, 0);
        assert SessionPolicy.unplanned(GameState.LOGIN_SCREEN, true).contains("Possible idle");
        assert SessionPolicy.unplanned(GameState.LOGIN_SCREEN, false).contains("manual login");
        assert SessionPolicy.unplanned(GameState.CONNECTION_LOST, true).contains("Connection");
        assert SessionPolicy.unplanned(GameState.LOGIN_SCREEN_AUTHENTICATOR, true)
                .contains("Authentication");
        assert SessionPolicy.unplanned(GameState.LOADING, true).contains("transitioning");
    }

    public static void main(String[] args) throws Exception {
        assert LoginManager.class.getMethod("login", net.runelite.client.config.ConfigProfile.class,
                int.class).getReturnType() == boolean.class;
        LoginManager.class.getMethod("latchedForActiveProfile");
        LoginManager.class.getMethod("inputHeld");
        LoginManager.class.getMethod("lastRefusal");
        LoginLockout.class.getMethod("isActive");
        assert LoginIndex.of(33) == LoginIndex.TOO_MANY_ATTEMPTS;
        assert SessionPolicy.returnScreen(0) && SessionPolicy.returnScreen(10);
        slots();
        departureRegression();
        returns();
        System.out.println("Smart timing, multi-slot blockers, single return and idle diagnostics passed");
    }
}
