package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.HotUnloadIntegrationTest.set;

public final class ProtectedSaleTest {
    public static void main(String[] args) throws Exception {
        long now = System.currentTimeMillis();
        Trade t = FireRuneCapitalTest.sale(now);
        var original = t.snapshot();
        var v = new StandaloneFlipperScript.View();
        v.capacity = 3;
        v.coins = 441762;
        v.spaces = 27;
        v.offers.put(2, new Trade.Offer(554, 2, 3658, 1500, 6, 9000, "SELLING"));
        var book = new SlotBook(List.of(t));
        assert book.stable(v);
        var config = new StandaloneFlipperConfig() {
            public boolean abortStale() { return true; }
            public boolean repriceStale() { return true; }
        };
        var script = new StandaloneFlipperScript(null, config);
        var q = new StandaloneFlipperMarket.Quote(554, "Fire rune", false, 50000, 5, 6,
                100000, now/1000, now/1000, 25, 1, 1,
                new MarketAnalysis(5, 6, 4, 5, 5, 6, 100000, 100000, -1, -1));
        try (var feed = new StandaloneFlipperMarket(path -> { throw new AssertionError(); })) {
            set(feed, "updated", now);
            set(feed, "volumeExpiry", now/1000 + 300);
            set(feed, "quotes", Map.of(554, q));
            set(script, "market", feed);
            set(script, "availableCoins", 441762);
            script.book = book;
            var guard = script.getClass().getDeclaredMethod("protectedSale", Trade.class);
            guard.setAccessible(true);
            boolean held = (boolean) guard.invoke(script, t);
            assert held && script.capital() == 395756;
            for (int i = 0; i < 60; i++) {
                assert book.next(v, now + i*1000, x -> 7, true, 0, Map.of(), x -> held) == null;
                assert book.safeForEntry(v);
            }
            assert book.next(v, now, x -> 7, true, 0, Map.of(), x -> false) == t;
            var wait = script.getClass().getDeclaredMethod("marketWait", long.class);
            wait.setAccessible(true);
            var result = (SessionPolicy.Wait) wait.invoke(script, now);
            assert result.millis == 60000 : result.reason;
            assert SessionPolicy.waitFor(t, q, now, 300, 500, 10, 7, 5, false, true, false).millis == 0;
            assert SessionPolicy.waitFor(t, q, now + 400000, 300, 500, 10, 7, 5, false, true, true).millis == 0;
            for (int filled : new int[]{1501, 3658}) {
                v.offers.put(2, new Trade.Offer(554, 2, 3658, filled, 6, 6L * filled,
                        filled == 3658 ? "SOLD" : "SELLING"));
                assert !book.stable(v);
                assert book.next(v, now, x -> 7, true, 0, Map.of(), x -> true) == t;
            }
            assert t.snapshot().equals(original);
        } finally {
            script.disposeForUnload();
        }
    }
}
