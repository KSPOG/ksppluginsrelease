package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.List;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.PortfolioOptimizationTest.item;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.OpportunityReplayTest.NOW;

public final class AllocationCoverageTest {
    public static void main(String[] args) {
        var pool = new MarketScan.Top(3, 80);
        for (int i = 1; i <= 30; i++) pool.add(item(i, "Item " + i + " rune", 20000, 500 - i, false));
        pool.add(item(31, "Copper ore", 20000, 20, false));
        pool.add(item(32, "Oak logs", 20000, 10, false));
        var all = pool.snapshot(NOW, 32, 32, "");
        var ranking = new Ranking(List.of());
        var caps = new Concentration.Remaining(new Concentration(0, 10), 10000, SlotBook.EMPTY);
        var plan = new PortfolioPlan(all, 10000, 3, 80, ranking, SlotBook.EMPTY, caps,
                PortfolioHistory.EMPTY, true).build();
        assert plan.entries.size() == 3 && plan.entries.stream().mapToInt(e -> e.quantity).sum() == 30;
        assert plan.entries.stream().map(e -> Research.category(e.quote.name)).distinct().count() == 3;
        var mixed = new MarketScan.Top();
        mixed.add(item(41, "Mind rune", 20000, 200, false));
        mixed.add(item(42, "Coal", 20000, 100, false));
        mixed.add(item(43, "Member", 20000, 10, true));
        var available = new Concentration.Remaining(Concentration.OFF, 10000, SlotBook.EMPTY);
        for (int room : new int[]{0, 999, 1000, 1900, 2500, 7000}) {
            var result = new PortfolioPlan(mixed.snapshot(NOW, 3, 3, ""), 10000, 3, 80, ranking,
                    SlotBook.EMPTY, available, PortfolioHistory.EMPTY, true, null, room).build();
            assert result.best().quote.members;
            assert result.entries.stream().filter(e -> !e.quote.members)
                    .mapToInt(e -> e.quantity * e.prices.buy).sum() <= room;
            assert result.entries.stream().mapToInt(e -> e.quantity * e.prices.buy).sum() == 10000;
            assert result.entries.size() == Math.min(3, 1 + room / 1000);
        }
    }
}
