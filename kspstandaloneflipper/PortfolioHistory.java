package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.MarketTape.HOUR;

/** Built by the market worker. A scan reads one immutable window, without file I/O. */
final class PortfolioHistory {
    static final int HOURS = 48;
    static final PortfolioHistory EMPTY = new PortfolioHistory(new MarketTape.Window(), 0);
    final long time;
    private final Map<Integer, double[]> changes = new HashMap<>();

    PortfolioHistory(MarketTape.Window window, long now) {
        time = now;
        long start = now / HOUR - HOURS;
        window.series.forEach((id, series) -> {
            if (series.size() < 13) return;
            double[] values = new double[HOURS];
            Arrays.fill(values, Double.NaN);
            MarketTape.Point last = null;
            for (MarketTape.Point point : series) {
                long hour = point.time / HOUR;
                if (last != null && hour > start && hour <= start + HOURS && point.time <= now
                        && last.time / HOUR + 1 == hour)
                    values[(int) (hour - start - 1)] = point.mid() / last.mid() - 1;
                last = point;
            }
            changes.put(id, values);
        });
    }

    Double correlation(int a, int b, long now) {
        if (now < time || now - time >= 2 * HOUR || a == b) return null;
        double[] x = changes.get(a), y = changes.get(b);
        if (x == null || y == null) return null;
        int n = 0;
        long latest = -1;
        double mx = 0, my = 0, xx = 0, yy = 0, xy = 0;
        for (int i = 0; i < HOURS; i++) {
            if (!Double.isFinite(x[i]) || !Double.isFinite(y[i])) continue;
            latest = time / HOUR - HOURS + i + 1;
            double dx = x[i] - mx, dy = y[i] - my;
            mx += dx / ++n;
            my += dy / n;
            xx += dx * (x[i] - mx);
            yy += dy * (y[i] - my);
            xy += dx * (y[i] - my);
        }
        if (n < 12 || now / HOUR - latest > 1 || xx <= 1e-12 || yy <= 1e-12) return null;
        return Math.max(-1, Math.min(1, xy / Math.sqrt(xx * yy)));
    }
}
