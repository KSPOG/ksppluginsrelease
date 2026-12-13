package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.OpportunityReplayTest.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperMarket.Quote;

public final class LiveSelectionTest {
    public static void main(String[] args) throws Exception {
        var c = new IntelligenceTest.Settings();
        c.mask = 17;
        var death = new Trade(560, "Death rune", 222, 211, 219, 0);
        death.purchased = 222;
        death.cost = 46842;
        death.phase = Trade.Phase.SELLING;
        death.dispatched = true;
        var book = new SlotBook(List.of(earth().open.get(0), death));
        assert book.parked() == 1 && book.entrySlots(2, 3) == 2 && book.reserved == 51752;
        // The export has no Death rune mark and only one managed quote.
        // Match counts with synthetic prices and reasons, not a reconstruction of individual quotes.
        Map<Integer, Quote> quotes = new LinkedHashMap<>();
        Map<Integer, RiskModel.Item> items = new HashMap<>();
        quotes.put(557, item(557, false, 150, 100000, 0));
        for (int i = 1; i <= 1726; i++) {
            int id = 10000 + i;
            quotes.put(id, item(id, i <= 1289, i >= 1720 && i < 1723 ? 101 : 110,
                    i > 1532 && i <= 1719 ? 100 : 1000, 0));
            if (i > 1289 && i <= 1532)
                items.put(id, new RiskModel.Item(NOW/1000, NOW/1000, 100, 5000,
                        new RiskModel.Gate(0, 0, NOW/1000), "Recovering", 0, 0));
        }
        var risk = new RiskModel(items, HALF.market, NOW/1000, "Restricted");
        var p = new AdaptivePolicy(c, book, 433888, new Ranking(List.of()), NOW, risk);
        assert p.total == 485640 && p.cash == 166786;
        var result = scan(c, quotes, 2, risk, new Research(), book, 433888);
        assert result.scanned == 1727 && result.eligible == 0;
        for (String part : List.of("MEMBERS=1289 ", "ITEM_RISK=243 ", "FLOW=187 ", "MARGIN=3 ",
                "MIN_NET=4 ", "MANAGED=1 ", "Recovering=243", "Retry skipped"))
            assert result.filters.contains(part) : result.filters;
        c.mask = 1;
        result = scan(c, quotes, 2, risk, new Research(), book, 433888);
        assert !result.filters.contains("ITEM_RISK") && result.filters.contains("MIN_NET=247 ");
    }
}
