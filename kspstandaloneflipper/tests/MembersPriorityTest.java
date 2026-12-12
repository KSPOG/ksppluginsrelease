package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.List;

public final class MembersPriorityTest {
    private static MarketScan.Entry item(int id, boolean members, int price, double hourly) {
        var quote = new StandaloneFlipperMarket.Quote(
                id, "Test", members, 1000, price, price + 10, 500, 900, 900, 1, 8, 8);
        return new MarketScan.Entry(quote, new MarketAnalysis.Prices(price, price + 10),
                10, 100, 80, hourly);
    }

    public static void main(String[] args) {
        MarketScan.Top top = new MarketScan.Top();
        for (int i = 1; i <= 30; i++) top.add(item(i, false, 10, 10000 + i));
        assert top.snapshot(1, 30, 30, "").best().quote.id == 30;
        top.add(item(31, true, 100, 1));
        top.add(item(32, true, 100, 2));
        MarketScan pool = top.snapshot(1, 32, 32, "");
        assert pool.entries.size() == 25 && pool.best().quote.id == 32;
        assert pool.entries.get(1).quote.id == 31 && pool.entries.get(2).quote.id == 30;
        for (int cash : new int[] {100, 110, 500, 1000}) {
            MarketScan plan = SlotBook.allocate(pool, cash, 3, 8, new Ranking(List.of()));
            assert plan.best().quote.members;
        }
        assert !StandaloneFlipperStrategy.eligible(true, false, 0, 0);
        assert !StandaloneFlipperStrategy.eligible(true, true, 50, 5);
        System.out.println("Members-first shortlist, allocation and F2P fallback passed");
    }
}
