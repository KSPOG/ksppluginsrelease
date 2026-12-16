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
        // Logged regression: thin and expired quotes must allow a bounded session
        // without masking a real pending cancellation or an immediate fill.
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
        returns();
        System.out.println("Smart timing, multi-slot blockers, single return and idle diagnostics passed");
    }
}
