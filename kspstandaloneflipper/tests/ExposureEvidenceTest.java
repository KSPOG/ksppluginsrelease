package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.*;

public final class ExposureEvidenceTest {
    public static void main(String[] args) {
        Trade review = new Trade(558, "Mind rune", 100, 5, 6, 0);
        review.dispatched = true;
        review.review(OrphanRecovery.MISSING);
        Trade live = new Trade(554, "Fire rune", 100, 4, 6, 1);
        live.phase = Trade.Phase.BUYING;
        SlotBook positions = new SlotBook(List.of(review, live));
        var remaining = new Concentration.Remaining(new Concentration(25, 50), 2000, positions);
        assert remaining.cash("Chaos rune") == 100;
        assert remaining.cash("Iron ore") == 500;
        assert new Concentration.Remaining(new Concentration(0, 40), 2000, positions).cash("Earth rune") == 0;
        assert new Concentration.Remaining(Concentration.OFF, 2000, positions).cash("Earth rune") == Integer.MAX_VALUE;
        FillEvidence evidence = new FillEvidence();
        evidence.add(review);
        evidence.add(live);
        assert evidence.bids == 0;
        for (int i = 0; i < 5; i++) {
            Trade t = new Trade(558, "Mind rune", 100, 5, 6, 0);
            t.dispatched = true;
            t.created = 100000;
            t.updated = 200000;
            if (i == 0) {
                t.phase = Trade.Phase.CANCELLED;
                t.terminal = "CANCELLED_BUY";
            } else {
                t.phase = Trade.Phase.HELD;
                t.purchased = i == 1 ? 50 : 100;
                t.cost = 5 * t.purchased;
                t.boughtAt = t.created + 10000*i;
                t.buySettledAt = t.updated;
            }
            evidence.add(t);
            if (i < 4) assert evidence.describe().contains("insufficient");
        }
        assert evidence.bids == 5 && evidence.any == 4 && evidence.full == 3;
        assert evidence.describe().contains("80.0%") && evidence.describe().contains("median 25.0 s / p90 40 s");
        Research.Report report = new Research.Report();
        for (int i = 0; i < 100000; i++) report.drops.add(i == 22222 ? 999999L : (long)i);
        var chart = report.chart(report.drops);
        assert chart == report.chart(report.drops) && chart.indices.length <= 1538;
        assert Arrays.binarySearch(chart.indices, 22222) >= 0;
        assert chart.max == 999999L;
    }
}
