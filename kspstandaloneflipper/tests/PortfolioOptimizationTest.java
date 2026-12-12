package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.PortfolioHistoryTest.*;

public final class PortfolioOptimizationTest {
    static MarketScan.Entry item(int id, String name, int flow, int score, boolean members) {
        var q = new StandaloneFlipperMarket.Quote(id, name, members, 1000, 100, 110, flow,
                NOW/1000, NOW/1000, 0, 8, 8);
        return new MarketScan.Entry(q, new MarketAnalysis.Prices(100, 110), 100, 1000, 800, score);
    }

    static MarketScan plan(PortfolioHistory h, SlotBook book, int cash, int slots, int group,
            boolean automatic, MarketScan.Entry... entries) {
        var top = new MarketScan.Top();
        for (var entry : entries) top.add(entry);
        return new PortfolioPlan(top.snapshot(NOW, entries.length, entries.length, ""), cash, slots,
                8, new Ranking(List.of()), book,
                new Concentration.Remaining(new Concentration(0, group), 10000, book), h, automatic).build();
    }

    public static void main(String[] args) throws Exception {
        var h = history();
        var a = item(1, "Mind rune", 20000, 300, false);
        var b = item(2, "Fire rune", 20000, 250, false);
        var c = item(3, "Iron ore", 20000, 200, false);
        var diverse = plan(h, SlotBook.EMPTY, 10000, 2, 0, true, a,b,c);
        assert diverse.entries.stream().noneMatch(e -> e.quote.id == 2);
        var manual = plan(h, SlotBook.EMPTY, 10000, 2, 0, false, a,b,c);
        assert manual.entries.stream().anyMatch(e -> e.quote.id == 2);
        Trade live = new Trade(1, "Mind rune", 100, 100, 110, 0);
        live.phase = Trade.Phase.BUYING;
        var open = new SlotBook(List.of(live));
        var one = plan(h, open, 10000, 1, 0, true, b,c);
        assert one.best().quote.id == 3;
        assert one.entries.get(1).quantity == 50;
        assert plan(h, open, 10000, 1, 0, true,
                item(2, "Fire rune", 20000, 1, true), c).best().quote.members;
        var thin = item(6, "Coal", 1000, 300, false);
        assert plan(h, SlotBook.EMPTY, 10000, 1, 0, true, thin).best().quantity == 60;
        var capped = plan(h, SlotBook.EMPTY, 10000, 3, 40, true, a,b,c);
        assert capped.entries.size() == 3;
        assert capped.entries.stream().filter(e -> e.quote.id != 3).mapToInt(e -> e.quantity).sum() == 40;
        assert capped.entries.stream().mapToInt(e -> e.quantity).sum() == 80;
        live.phase = Trade.Phase.SELLING;
        live.cost = 10000;
        live.purchased = 100;
        live.sold = 70;
        live.proceeds = 10500;
        open = new SlotBook(List.of(live));
        assert open.reserved == 0 && open.riskExposure == 3000;
        assert open.available(10000, 10000, 0) == 7000;
        assert plan(PortfolioHistory.EMPTY, open, 7000, 1, 40, true, b).best().quantity == 10;
        // Exposure is 3,000 of the 7,000 GP target. Apply the 3/14 correlation cut to ten units.
        assert plan(h, open, 7000, 1, 40, true, b).best().quantity == 7;
    }
}
