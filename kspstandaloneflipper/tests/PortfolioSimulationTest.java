package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.MarketTape.*;

public final class PortfolioSimulationTest {
    public static void main(String[] args) {
        long now = 1800000000000L;
        Window window = new Window();
        window.series.put(1, List.of(new Point(now,100,150,500,10),
                new Point(now+HOUR,100,150,500,10), new Point(now+2*HOUR,100,150,500,10)));
        window.series.put(2, List.of(new Point(now,10,20,500,50), new Point(now+HOUR,10,20,500,50)));
        var sim = new PaperPortfolio(ResearchPanel.parse("1, 2,3", 30002), 30002);
        sim.replay(window);
        sim.check();
        Object[][] analytics = sim.performanceRows();
        assert analytics.length == sim.books.length;
        for (int k = 0; k < analytics.length; k++) {
            Object[] row = analytics[k];
            PaperStrategy[] group = sim.books[k];
            assert row.length == 12;
            assert row[1].equals(30002L);
            assert row[2].equals(Arrays.stream(group).mapToLong(p -> p.cash).sum());
            assert row[3].equals(Arrays.stream(group).mapToLong(p -> (long) p.requested * p.bid).sum());
            assert row[4].equals(Arrays.stream(group).mapToLong(p -> (long) p.held * p.bid).sum());
            assert row[5].equals(Arrays.stream(group).mapToLong(p -> p.realized).sum());
            assert row[6].equals(Arrays.stream(group).mapToLong(p -> p.fees).sum());
            assert row[7].equals(1L);
            assert (Long) row[2] + (Long) row[4] == 30002L + (Long) row[5];
            assert (Long) row[3] <= (Long) row[2];
            assert Math.abs((Double) row[10] - 100.0 * (Long) row[5] / 30002L) < 0.000001;
            assert row[11].equals(sim.drops[k]);
        }
        var empty = new PaperPortfolio(new int[]{1}, 10000);
        assert empty.performanceRows()[0][9] == null;
        assert empty.performanceRows()[0][10].equals(0.0);
        for (PaperStrategy[] group : sim.books) {
            assert group[0].count == 1 && group[1].held == 25 && group[2].last == 0;
            assert group[2].cash == 10000;
            assert Arrays.stream(group).mapToLong(p -> p.cash + (long)p.held*p.bid - p.realized).sum() == 30002;
        }
        for (String bad : List.of("1,1", "1,", "-1", "0", "1,2,3,4,5,6,7,8,9", "1,2,3,4")) {
            try { ResearchPanel.parse(bad, 3); throw new AssertionError(bad); }
            catch (IllegalArgumentException expected) { }
        }
        var state = new PaperPortfolio(new int[]{1}, 10000);
        long stamp = now / 1000;
        var q = new StandaloneFlipperMarket.Quote(1,"Test",true,100,10,20,1000,stamp,stamp,0,1,1);
        assert !state.observe(0,q,false,now);
        assert state.observe(0,q,true,now);
        var half = new StandaloneFlipperMarket.Quote(1,"Test",true,100,10,20,1000,stamp+60,stamp,0,1,1);
        assert !state.observe(0,half,true,now+60000);
        assert !state.observe(0,q,true,now+60000);
    }
}
