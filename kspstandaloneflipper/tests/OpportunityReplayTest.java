package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.HotUnloadIntegrationTest.set;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperMarket.Quote;

public final class OpportunityReplayTest {
    static final long NOW = 1800000000000L;
    static final RiskModel HALF = new RiskModel(Map.of(), new RiskModel.Gate(50, 0, NOW), NOW, "Restricted");

    static SlotBook earth() {
        var t = new Trade(557, "Earth rune", 2028, 5, 6, 0);
        t.purchased = 982;
        t.cost = 4910;
        t.phase = Trade.Phase.SELLING;
        t.holdAt = t.abortAt = NOW - 964000;
        t.dispatched = t.abortSent = true;
        t.observe(new Trade.Offer(557, 0, 982, 0, 6, 0, "CANCELLED_SELL"));
        t.beginCollection(479632);
        t.settle(982, 479632, 2);
        assert t.recoveryHold();
        return new SlotBook(List.of(Trade.read(t.snapshot())));
    }

    static MarketScan scan(StandaloneFlipperConfig config, Map<Integer, Quote> quotes, int slots,
            RiskModel risk, Research research) throws Exception {
        return scan(config, quotes, slots, risk, research, earth(), 479632);
    }

    static MarketScan scan(StandaloneFlipperConfig config, Map<Integer, Quote> quotes, int slots,
            RiskModel risk, Research research, SlotBook book, int coins) throws Exception {
        var script = new StandaloneFlipperScript(null, config);
        try (var feed = new StandaloneFlipperMarket(path -> { throw new AssertionError(); }, () -> NOW)) {
            set(feed, "updated", NOW);
            set(feed, "volumeExpiry", NOW / 1000 + 300);
            set(feed, "quotes", quotes);
            feed.risk = risk;
            set(script, "research", research);
            set(script, "market", feed);
            set(script, "availableCoins", coins);
            set(script, "freeSlots", slots);
            set(script, "inventoryIds", Set.of(557, 995));
            script.capacity = 3;
            script.book = book;
            var choose = script.getClass().getDeclaredMethod("choose", long.class);
            choose.setAccessible(true);
            choose.invoke(script, NOW);
            return script.scan;
        }
    }

    static Quote item(int id, boolean members, int high, int flow, int age) {
        return new Quote(id, "Item " + id, members, 10000, 100, high, flow,
                NOW / 1000 - age, NOW / 1000, 0, 1, 1);
    }

    public static void main(String[] args) throws Exception {
        // Replay the observed aggregate counts. The old log did not record individual prices
        // or the split for the 429 omitted rejections. Use synthetic low flow for that group.
        var quotes = new LinkedHashMap<Integer, Quote>();
        quotes.put(557, item(557, false, 150, 100000, 0));
        for (int i = 1; i < 1733; i++) {
            int id = 10000 + i;
            quotes.put(id, item(id, i <= 1296, i >= 1727 && i <= 1730 ? 101 : 110,
                    i >= 1297 && i <= 1725 ? 100 : 1000, i == 1726 ? 301 : 0));
        }
        var c = new IntelligenceTest.Settings();
        c.mask = 17;
        var book = earth();
        assert book.entrySlots(3, 3) == 3 && book.reserved == 4910;
        var p = new AdaptivePolicy(c, book, 479632, new Ranking(List.of()), NOW, HALF);
        assert p.total == 484542 && p.budget == 218043 && p.cash == 213133;
        var result = scan(c, quotes, 3, HALF, new Research());
        assert result.scanned == 1733 && result.eligible == 0 && result.best() == null;
        for (String part : List.of("MANAGED=1 ", "MEMBERS=1296 ", "FLOW=429 ", "STALE_LOW=1 ",
                "MARGIN=4 ", "MIN_NET=2 ", "rejected=1733"))
            assert result.filters.contains(part) : result.filters;
        c.mask = 1;
        p = new AdaptivePolicy(c, book, 479632, new Ranking(List.of()), NOW, HALF);
        assert p.cash == 431177 && p.exposurePercent == 100 && p.ceilingSource().contains("applied=off");
    }
}
