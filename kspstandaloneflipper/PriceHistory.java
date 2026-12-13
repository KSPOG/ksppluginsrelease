package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.ArrayList;
import java.util.List;

/** Immutable window of independently observed, completed five-minute buckets. */
final class PriceHistory {
    static final PriceHistory EMPTY = new PriceHistory(List.of());

    private static final class Point {
        final long stamp, midpointSum, spread;
        final int flow;

        Point(long stamp, int low, int high, int flow) {
            this.stamp = stamp;
            midpointSum = (long) low + high;
            spread = StandaloneFlipperStrategy.margin(low, high);
            this.flow = flow;
        }
    }

    private final List<Point> points;
    final MarketAnalysis.Trend trend;
    final int samples, stability, typicalFlow;

    private PriceHistory(List<Point> points) {
        this.points = List.copyOf(points);
        samples = points.size();
        if (samples < 3) {
            trend = MarketAnalysis.Trend.UNKNOWN;
            stability = -1;
            typicalFlow = 0;
            return;
        }
        long first = points.get(0).midpointSum;
        long change = (points.get(samples - 1).midpointSum - first) * 10000 / first;
        trend = change <= -100 ? MarketAnalysis.Trend.FALLING
                : change >= 100 ? MarketAnalysis.Trend.RISING : MarketAnalysis.Trend.FLAT;
        long min = Long.MAX_VALUE, max = Long.MIN_VALUE;
        int[] flows = new int[samples];
        for (int i = 0; i < samples; i++) {
            Point p = points.get(i);
            min = Math.min(min, p.spread);
            max = Math.max(max, p.spread);
            flows[i] = p.flow;
        }
        stability = min <= 0 ? 0 : (int) (100L * min / max);
        java.util.Arrays.sort(flows);
        typicalFlow = flows[(samples - 1) / 2];
    }

    PriceHistory update(long now, long stamp, int low, int high, int flow) {
        long latest = samples == 0 ? 0 : points.get(samples - 1).stamp;
        PriceHistory previous = latest > now || now - latest > 900 ? EMPTY : this;
        if (stamp <= 0 || stamp % 300 != 0 || stamp > now - 300 || now - stamp > 900
                || low <= 0 || high <= 0 || flow <= 0 || (previous != EMPTY && stamp < latest))
            return previous;
        List<Point> next = new ArrayList<>(12);
        for (Point p : previous.points)
            if (p.stamp < stamp && stamp - p.stamp < 3600) next.add(p);
        next.add(new Point(stamp, low, high, flow));
        return new PriceHistory(next);
    }

    boolean recentRun(long now) {
        return recentRun(now, 3);
    }

    boolean recentRun(long now, int count) {
        if (count < 1 || samples < count) return false;
        long end = StandaloneFlipperMarket.completedStart(now, 300);
        for (int i = 0; i < count; i++)
            if (points.get(samples - 1 - i).stamp != end - 300L * i) return false;
        return true;
    }

    boolean weak() {
        return samples >= 3 && (stability < 50 || trend == MarketAnalysis.Trend.FALLING);
    }

    int confidence(int deviation, MarketAnalysis analysis) {
        int quality = 55 + Math.min(20, samples * 4);
        if (stability >= 0) quality += stability / 4 - 10;
        if (deviation == Integer.MAX_VALUE) quality -= 15;
        else quality += 10 - Math.min(30, deviation);
        quality -= Math.min(25, analysis.drawdownBps / 40);
        if (stability >= 0 && stability < 50) quality = Math.min(quality, 30 + stability / 2);
        if (analysis.liquidity <= 0) return 0;
        return Math.max(0, Math.min(analysis.fiveMinuteOnly ? 50 : 100, quality));
    }

    int flowFloor(int base) {
        // Do not require more than twice the profile floor or relax it on thin items.
        return (int) Math.min(2L * base, Math.max((long) base, 3L * typicalFlow));
    }
}
