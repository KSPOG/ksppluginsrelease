package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

/** Relative score only. No ranking adjustment is booked as profit. */
final class Ranking {
    private final Map<Integer, long[]> results = new HashMap<>();

    Ranking(Collection<Trade> trades) {
        for (Trade trade : trades) {
            if (trade.phase != Trade.Phase.COMPLETE) continue;
            long[] totals = results.computeIfAbsent(trade.item, key -> new long[2]);
            totals[0] += trade.net();
            totals[1] += trade.sold;
        }
    }

    long historicalUnitNet(int item) {
        long[] totals = results.get(item);
        return totals == null ? Long.MIN_VALUE : totals[0] / totals[1];
    }

    static double support(long margin, long reference) {
        if (reference == Long.MIN_VALUE) return 0.5;
        return Math.max(0, Math.min(1, (double) reference / margin));
    }

    double score(StandaloneFlipperMarket.Quote q, long margin, int quantity) {
        if (margin <= 0 || quantity <= 0) return 0;
        double evidence =
                0.5
                        + 0.2 * support(margin, q.fastMargin)
                        + 0.2 * support(margin, q.hourMargin)
                        + 0.1 * support(margin, historicalUnitNet(q.id));
        double stability = q.deviation == Integer.MAX_VALUE ? 0.8 : 100.0 / (100.0 + q.deviation);
        return margin * (double) quantity * evidence * stability;
    }

    double hourly(StandaloneFlipperMarket.Quote q, long margin, int quantity) {
        return score(q, margin, quantity) / q.analysis.cycleHours(quantity);
    }

    private static String value(long n) {
        return n == Long.MIN_VALUE ? "?" : Long.toString(n);
    }

    String explain(StandaloneFlipperMarket.Quote q) {
        return "5m / 1h margin "
                + value(q.fastMargin)
                + " / "
                + value(q.hourMargin)
                + " GP | past net "
                + value(historicalUnitNet(q.id))
                + " GP/unit";
    }
}
