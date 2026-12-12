package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.PortfolioHistoryTest.NOW;

/** Property checks across prices, rounding, free slots, caps and mixed market shortlists. */
public final class PortfolioBudgetTest {
    public static void main(String[] args) {
        var random = new Random(410);
        var ranking = new Ranking(List.of());
        for (int i = 0; i < 1000; i++) {
            int cash = i == 0 ? Integer.MAX_VALUE : 100 + random.nextInt(100000);
            int slots = 2 + random.nextInt(7);
            int floor = 1 + random.nextInt(100);
            int size = 1 + random.nextInt(25);
            var caps = new Concentration.Remaining(
                    new Concentration(10 + random.nextInt(91), 10 + random.nextInt(91)),
                    cash, SlotBook.EMPTY);
            var top = new MarketScan.Top();
            boolean eligibleMember = false;
            for (int id = 1; id <= size; id++) {
                int price = 1 + random.nextInt(2000);
                String name = id % 3 == 0 ? "Iron ore" : id % 3 == 1 ? "Mind rune" : "Oak logs";
                int units = 1 + random.nextInt(500);
                boolean member = random.nextBoolean();
                var q = new StandaloneFlipperMarket.Quote(id, name, member, 500, price, price+110,
                        100 + random.nextInt(10000), NOW/1000, NOW/1000, 0, 0, 0);
                top.add(new MarketScan.Entry(q, new MarketAnalysis.Prices(price, price+110), units,
                        500, 60L*units, 1 + random.nextInt(10000)));
                if (member && Math.min(units, caps.cash(name) / price) * 60L >= floor) eligibleMember = true;
            }
            var pool = top.snapshot(NOW, size, size, "");
            var result = new PortfolioPlan(pool, cash, slots, floor, ranking, SlotBook.EMPTY,
                    caps, PortfolioHistory.EMPTY, true).build();
            assert result.entries.size() <= slots;
            if (eligibleMember) assert result.best() != null && result.best().quote.members;
            Map<String, Long> totals = new HashMap<>();
            long used = 0;
            for (var e : result.entries) {
                long cost = (long) e.prices.buy * e.quantity;
                assert cost > 0 && cost <= caps.itemBudget && e.profit >= floor;
                assert totals.merge(Research.category(e.quote.name), cost, Long::sum) <= caps.groupBudget;
                used += cost;
            }
            assert used <= cash;
        }
    }
}
