package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.PortfolioHistoryTest.NOW;

public final class PortfolioReturnsTest {
    private static Trade settled(int gain, int i) {
        Trade t = new Trade(42, "Example", 100, 100, 110, 0);
        t.created = NOW - 100000;
        t.updated = NOW - 10000 + i;
        t.phase = Trade.Phase.COMPLETE;
        t.dispatched = true;
        t.purchased = t.sold = 100;
        t.cost = 10000;
        t.proceeds = t.saleValue = t.cost + gain;
        return t;
    }

    public static void main(String[] args) {
        List<Trade> steady = new ArrayList<>(), variable = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            steady.add(settled(100, i));
            variable.add(settled(i % 2 == 0 ? 900 : -700, i));
        }
        var good = new Ranking(steady);
        var risky = new Ranking(variable);
        assert good.settledProfit(42).equals(risky.settledProfit(42));
        assert good.riskWeight(42, NOW) > 1 && risky.riskWeight(42, NOW) < 1;
        assert good.riskWeight(42, NOW + 30 * Research.DAY) == 1;
        assert risky.riskWeight(42, NOW - 20000) == 1;
        assert new Ranking(steady.subList(0, 3)).riskWeight(42, NOW) == 1;
        steady.get(0).phase = Trade.Phase.REVIEW;
        steady.get(1).recovered = true;
        steady.get(2).dispatched = false;
        steady.get(3).bankUnits = 100;
        steady.get(4).sold = 50;
        assert new Ranking(steady).riskWeight(42, NOW) == 1;
        for (int i = 8; i < 40; i++) variable.add(settled(100, i));
        Collections.reverse(variable);
        // Last 32 returns are all +1%, with confidence 32 / (32 + 8).
        assert Math.abs(new Ranking(variable).riskWeight(42, NOW) - 1.04) < 1e-10;
    }
}
