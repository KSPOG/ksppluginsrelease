package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperMarket.Quote;

/** Public observations only. Published as a single immutable snapshot with the quotes. */
final class RiskModel {
    static final int LIMIT = 20000;
    static final long STEP = 300, DAY = 86400;
    static final RiskModel EMPTY = new RiskModel(Map.of(), Gate.OPEN, 0, "Waiting for evidence");

    /** Restrictions apply immediately. Each upward step requires three clean observations. */
    static final class Gate {
        static final Gate OPEN = new Gate(100, 0, 0);
        final int percent, clean;
        final long stamp;

        Gate(int percent, int clean, long stamp) {
            if (percent < 0 || percent > 100 || percent % 25 != 0 || clean < 0 || clean > 2 || stamp < 0)
                throw new IllegalArgumentException("Invalid risk gate");
            this.percent = percent;
            this.clean = clean;
            this.stamp = stamp;
        }

        // A broad pause can recover towards a still-restricted ceiling. Never lift an
        // individual item restriction on partial recovery or exceed current breadth.
        Gate marketStep(int target, long now, int healthy) {
            if (target <= percent) return update(target, now, false);
            Gate progress = update(100, now, healthy >= 20);
            return progress.percent <= target ? progress : new Gate(target, 0, now);
        }

        Gate update(int target, long time, boolean independent) {
            if (target < 100) return new Gate(Math.min(percent, target), 0, Math.max(time, stamp));
            if (!independent || time - stamp < STEP) return this;
            int progress = time - stamp > 3 * STEP ? 1 : clean + 1;
            if (percent == 100 || progress == 3) return new Gate(Math.min(100, percent + 25), 0, time);
            return new Gate(percent, progress, time);
        }
    }

    static final class Item {
        final long lowTime, highTime;
        final int reference, flow;
        final Gate gate;
        final String reason;

        Item(long lowTime, long highTime, int reference, int flow, Gate gate, String reason) {
            if (lowTime <= 0 || highTime <= 0 || reference <= 0 || flow <= 0 || reason.length() > 80)
                throw new IllegalArgumentException("Invalid risk observation");
            this.lowTime = lowTime;
            this.highTime = highTime;
            this.reference = reference;
            this.flow = flow;
            this.gate = gate;
            this.reason = reason;
        }
    }

    final Map<Integer, Item> items;
    final Gate market;
    final long time;
    final String status;

    RiskModel(Map<Integer, Item> items, Gate market, long time, String status) {
        this.items = Map.copyOf(items);
        this.market = market;
        this.time = time;
        this.status = status;
    }

    int percent(int id) {
        Item item = items.get(id);
        return item == null ? 100 : item.gate.percent;
    }

    private static int smooth(int previous, int current) {
        return (int) ((7L * previous + current + 4) / 8);
    }

    RiskModel observe(Collection<Quote> quotes, long now) {
        long seconds = now / 1000;
        if (seconds < time) throw new IllegalArgumentException("Risk clock reversed");
        Map<Integer, Item> next = new HashMap<>(items);
        next.values().removeIf(i -> seconds - Math.min(i.lowTime, i.highTime) > 30 * DAY);
        int liquid = 0, distressed = 0, independent = 0;
        for (Quote q : quotes) {
            if (MarketTape.Point.fresh(q, now) == null) continue;
            Item old = next.get(q.id);
            if (old != null && (q.lowTime < old.lowTime || q.highTime < old.highTime)) continue;
            long stamp = Math.min(q.lowTime, q.highTime);
            boolean reset = old == null || stamp - Math.min(old.lowTime, old.highTime) > DAY;
            int current = q.analysis.liquidity;
            int price = reset ? q.low : old.reference;
            int flow = reset ? current : old.flow;
            Gate prior = old == null ? Gate.OPEN : old.gate;
            boolean advanced = old != null && q.lowTime > old.lowTime && q.highTime > old.highTime
                    && stamp - Math.min(old.lowTime, old.highTime) >= STEP;
            long drop = Math.max(q.analysis.drawdownBps, 10000L * (price - q.low) / price);
            long lost = 100L * (flow - current) / flow;
            int target = 100;
            String reason = "Stable";
            if (drop >= 1000 || lost >= 75) {
                target = 0;
                reason = drop >= 1000 ? "Crash" : "Liquidity collapse";
            } else if (drop >= 500 || lost >= 50) {
                target = 50;
                reason = drop >= 500 ? "Price drop" : "Liquidity deterioration";
            } else if (ExecutionModel.regime(q, now) == ExecutionModel.Regime.STRESSED
                    || q.analysis.trend == MarketAnalysis.Trend.FALLING || lost >= 30) {
                target = 75;
                reason = lost >= 30 ? "Thinning flow" : "Weak market";
            } else if (q.analysis.trend == MarketAnalysis.Trend.UNKNOWN) {
                continue;
            }
            if (flow >= 500 && price >= 10) {
                liquid++;
                if (target <= 50) distressed++;
                // Count fresh, two-sided observations since the last market step.
                // Per-item clocks advance asynchronously across the minute polls.
                // A clean observation remains evidence while its item ceiling recovers.
                // Count it once per market step and only while both sides are still fresh.
                if (old != null && target == 100 && stamp > market.stamp
                        && (advanced || old.gate.stamp > market.stamp
                                && old.gate.stamp == Math.min(old.lowTime, old.highTime)
                                && (old.gate.percent == 100 || "Recovering".equals(old.reason))))
                    independent++;
            }
            long evidence = target < 100 ? Math.max(q.lowTime, q.highTime) : stamp;
            Gate gate = prior.update(target, evidence, old == null || advanced);
            if (gate.percent < 100 && target == 100) reason = "Recovering";
            // Do not let a single plunge immediately redefine the normal price or flow.
            if (advanced) {
                price = smooth(price, q.low);
                flow = smooth(flow, current);
            }
            if (old != null && !advanced && target == 100 && gate == prior) continue;
            next.put(q.id, new Item(old == null || advanced ? q.lowTime : old.lowTime,
                    old == null || advanced ? q.highTime : old.highTime, price, flow, gate, reason));
        }
        if (next.size() > LIMIT) throw new IllegalStateException("Risk archive full");
        Gate breadth = market;
        if (liquid >= 20) {
            int target = distressed * 100 >= liquid * 40 ? 0
                    : distressed * 100 >= liquid * 20 ? 50 : distressed * 100 >= liquid * 10 ? 75 : 100;
            breadth = market.marketStep(target, seconds, independent);
        }
        return new RiskModel(next, breadth, seconds, distressed + "/" + liquid + " liquid items under stress • " + independent + " fresh healthy");
    }
}
