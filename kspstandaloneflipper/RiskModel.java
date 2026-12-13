package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperMarket.Quote;

/** Public observations only. Published as a single immutable snapshot with the quotes. */
final class RiskModel {
    static final int LIMIT = 20000;
    static final long STEP = 300, DAY = 86400;
    static final RiskModel EMPTY = new RiskModel(Map.of(), Gate.OPEN, 0, "Waiting for evidence");
    // Runtime startup state only: never persist this as a market observation.
    static final RiskModel PENDING = new RiskModel(Map.of(), new Gate(0, 0, 0), 0,
            "Awaiting verified market risk evidence");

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

        // Recover in 25-point steps without exceeding the current evidence ceiling.
        Gate marketStep(int target, long now, boolean enough) {
            if (target <= percent) return update(target, now, false);
            Gate progress = update(100, now, enough);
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
        final long stressStart, stressLast;

        Item(long lowTime, long highTime, int reference, int flow, Gate gate, String reason,
                long stressStart, long stressLast) {
            if (stressStart < 0 || stressLast < stressStart || (stressStart == 0) != (stressLast == 0))
                throw new IllegalArgumentException("Invalid stress window");
            this.stressStart = stressStart;
            this.stressLast = stressLast;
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
    final Gate market, freeGate, memberGate;
    final long time;
    final String status, details;
    private final RiskModel memberView;

    RiskModel(Map<Integer, Item> items, Gate market, long time, String status) {
        this(items, market, market, time, status, status, "");
    }

    RiskModel(Map<Integer, Item> items, Gate free, Gate members, long time,
            String freeStatus, String membersStatus, String details) {
        this.items = Map.copyOf(items);
        this.market = freeGate = free;
        this.memberGate = members;
        this.time = time;
        this.status = freeStatus;
        this.details = details;
        memberView = freeStatus.equals(membersStatus) && free == members
                ? this : new RiskModel(this, membersStatus);
    }

    private RiskModel(RiskModel source, String status) {
        items = source.items;
        freeGate = source.freeGate;
        market = memberGate = source.memberGate;
        time = source.time;
        this.status = status;
        details = source.details;
        memberView = this;
    }

    RiskModel forWorld(boolean members) {
        return members ? memberView : this;
    }

    private static final class Breadth {
        final String name;
        final Gate prior;
        int liquid, distressed, independent, pending, totalWeight, stressWeight;

        Breadth(String name, Gate prior) {
            this.name = name;
            this.prior = prior;
        }

        // Prefer a full sample. On quiet F2P markets give staggered updates one
        // extra minute, then require at least 5% of the segment, never fewer than three.
        int required() {
            return "F2P".equals(name) && distressed == 0 ? Math.min(20, Math.max(3, (liquid + 19) / 20)) : 20;
        }

        Gate step(long now) {
            if (liquid < 20) return prior;
            int share = 100 * stressWeight / totalWeight;
            int target = share >= 40 ? 0 : share >= 20 ? 50 : share >= 10 ? 75 : 100;
            boolean full = independent >= 20;
            boolean sparse = independent >= required() && now - prior.stamp >= STEP + 60;
            if (!full && pending > 0) target = Math.min(target, Math.max(prior.percent, 25));
            return prior.marketStep(target, now, full || sparse);
        }

        Gate fallbackStep(long end) {
            if (prior.percent != 0 || end <= prior.stamp) return prior;
            if (distressed > 0) return prior.update(0, end, false);
            return prior.marketStep(25, end, independent >= 20);
        }

        String fallbackStatus() {
            return name + " verified 5m • " + independent + "/20 healthy • " + distressed
                    + " adverse • recovery limited to 25%";
        }

        String summary() {
            return name + " " + distressed + "/" + liquid + " liquid items under stress • "
                    + (totalWeight == 0 ? "no weight" : (100 * stressWeight / totalWeight) + "% weighted")
                    + " • " + pending + " pending • " + independent + " fresh healthy"
                    + (liquid < 20 ? " • need 20 liquid" : " • need " + required()
                    + (required() < 20 ? " after 6m or 20 after 5m" : " after 5m"));
        }
    }

    int percent(int id) {
        Item item = items.get(id);
        return item == null ? 100 : item.gate.percent;
    }

    private static int smooth(int previous, int current) {
        return (int) ((7L * previous + current + 4) / 8);
    }

    // Only the feed can supply a pinned, completed 5m bucket. Keep the hourly item
    // references unchanged. A fallback can reopen the first tranche, never the full budget.
    RiskModel fallback(Collection<Quote> quotes, long now, long bucket) {
        long seconds = now / 1000;
        if (bucket <= 0 || bucket != StandaloneFlipperMarket.completedStart(seconds, 300)) return this;
        Breadth free = new Breadth("F2P", freeGate);
        Breadth members = new Breadth("Members", memberGate);
        Set<Integer> seen = new HashSet<>();
        for (Quote q : quotes) {
            Item old = items.get(q.id);
            if (!q.analysis.fiveMinuteOnly || old == null || !seen.add(q.id)
                    || old.flow < 500 || old.reference < 10
                    || seconds - Math.min(old.lowTime, old.highTime) > 3 * 3600
                    || !StandaloneFlipperStrategy.fresh(q.lowTime, seconds, 120)
                    || !StandaloneFlipperStrategy.fresh(q.highTime, seconds, 120)) continue;
            Breadth side = q.members ? members : free;
            side.liquid++;
            if (q.analysis.blocked(5) || MarketAnalysis.materialDecline(q.low, old.reference) >= 500) {
                side.distressed++;
            } else if (q.deviation <= 5 && q.fastMargin > 0 && q.analysis.liquidity >= 1000
                    && old.stressStart == 0 && old.gate.percent == 100
                    && Math.min(q.lowTime, q.highTime) > side.prior.stamp) side.independent++;
        }
        Gate f = free.fallbackStep(bucket + STEP);
        Gate m = members.fallbackStep(bucket + STEP);
        String fs = free.fallbackStatus(), ms = members.fallbackStatus();
        return new RiskModel(items, f, m, seconds, fs, ms, fs + "\n" + ms + "\n");
    }

    RiskModel observe(Collection<Quote> quotes, long now) {
        long seconds = now / 1000;
        if (seconds < time) throw new IllegalArgumentException("Risk clock reversed");
        Map<Integer, Item> next = new HashMap<>(items);
        next.values().removeIf(i -> seconds - Math.min(i.lowTime, i.highTime) > 30 * DAY);
        Breadth free = new Breadth("F2P", freeGate);
        Breadth members = new Breadth("Members", memberGate);
        StringBuilder report = new StringBuilder();
        Set<Integer> seen = new HashSet<>();
        for (Quote q : quotes) {
            if (MarketTape.Point.fresh(q, now) == null || !seen.add(q.id)) continue;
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
            int drop = Math.max(q.analysis.materialDropBps, MarketAnalysis.materialDecline(q.low, price));
            boolean tickOnly = drop == 0 && (q.analysis.drawdownBps > 0 || price - q.low == 1);
            long lost = 100L * (flow - current) / flow;
            int target = 100;
            String reason = "Stable";
            if (drop >= 1000 || lost >= 75) {
                target = 0;
                reason = drop >= 1000 ? "Crash" : "Liquidity collapse";
            } else if (drop >= 500 || lost >= 50) {
                target = 50;
                reason = drop >= 500 ? "Price drop" : "Liquidity deterioration";
            } else if (lost >= 30 || q.history.weak() || (!tickOnly && (ExecutionModel.regime(q, now) == ExecutionModel.Regime.STRESSED
                    || q.analysis.trend == MarketAnalysis.Trend.FALLING))) {
                target = 75;
                reason = lost >= 30 ? "Thinning flow" : "Weak market";
            } else if (q.analysis.trend == MarketAnalysis.Trend.UNKNOWN) {
                continue;
            }
            // Keep liquid quotes in the segment denominator. Missing price evidence
            // alone cannot tighten the item gate or vote for reopening the market.
            boolean uncertain = target == 100
                    && ExecutionModel.regime(q, now) == ExecutionModel.Regime.UNKNOWN;
            // Item protection is immediate. Require repeated evidence before a transient
            // volume dip or moderate price decline can restrict unrelated trades.
            boolean volume = lost >= 50 && drop < 1000 && (lost >= 75 || drop < 500);
            long observation = volume && q.analysis.flowStamp > 0 ? q.analysis.flowStamp : stamp;
            long maxGap = volume && q.analysis.flowStamp > 0 && current == q.volume ? 3600 : 3 * STEP;
            long start = 0, last = 0;
            if (target <= 50) {
                start = last = observation;
                if (!reset && old.stressStart > 0 && volume == old.reason.startsWith("Liquidity")
                        && observation >= old.stressLast && observation <= old.stressLast + maxGap) {
                    start = old.stressStart;
                    last = observation;
                }
            }
            boolean confirmed = drop >= 1000 || last - start >= STEP;
            // A few trades in a single short bucket can look like a collapse on a
            // thin market. Keep the primary flow check and require a second bucket
            // for a full block when the hourly volume and prices are still sound.
            if (volume && target == 0 && !confirmed && drop == 0 && flow < 240
                    && current < q.volume && q.analysis.flowStamp > 0 && q.volume >= flow
                    && q.analysis.trend == MarketAnalysis.Trend.FLAT && !q.history.weak()) {
                target = 50;
                reason = "Liquidity pending";
            }
            Breadth side = q.members ? members : free;
            if (flow >= 500 && price >= 10) {
                int weight = Math.min(4, (int) Math.sqrt(flow / 500.0));
                side.liquid++;
                side.totalWeight += weight;
                if (confirmed) {
                    side.distressed++;
                    side.stressWeight += weight;
                } else if (target <= 50) side.pending++;
                // Both quote clocks must have advanced past the previous market vote.
                // Keep clean observations across staggered polls, never across steps.
                if (!reset && !uncertain && target == 100 && stamp > side.prior.stamp
                        && (advanced || old.gate.stamp > side.prior.stamp
                                && old.gate.stamp == Math.min(old.lowTime, old.highTime)
                                && (old.gate.percent == 100 || "Recovering".equals(old.reason))))
                    side.independent++;
                if (target <= 50) {
                    report.append(side.name).append(" #").append(q.id).append(" ").append(q.name)
                            .append(" • ").append(reason).append(confirmed ? " counted" : " pending")
                            .append(" • drop ").append(drop).append(" bps • low ").append(price).append(" → ").append(q.low)
                            .append(" • flow ").append(flow)
                            .append(" → ").append(current).append(" • weight ").append(weight)
                            .append(" • evidence ").append(last - start).append("s\n");
                }
            }
            if (uncertain) continue;
            long evidence = target < 100 ? Math.max(q.lowTime, q.highTime) : stamp;
            // A 30–49% flow shortfall used to pin even a recovered price at zero.
            // Require advancing prices AND a new completed short bucket per step.
            boolean improvingFree = !q.members && q.analysis.trend == MarketAnalysis.Trend.RISING
                    && q.low >= price && q.hourMargin > 0 && q.confidence >= 60
                    && q.history.recentRun(seconds) && q.history.stability >= 75;
            boolean rebuilding = target == 75 && lost >= 30 && lost < 50 && prior.percent < target
                    && drop == 0 && (q.analysis.trend == MarketAnalysis.Trend.FLAT || improvingFree)
                    && !q.history.weak() && q.deviation <= 5 && q.fastMargin > 0
                    && current < q.volume && q.analysis.flowStamp > 0
                    && q.analysis.flowStamp == StandaloneFlipperMarket.completedStart(seconds, 300);
            Gate gate = rebuilding
                    ? prior.marketStep(target, q.analysis.flowStamp + STEP, advanced)
                    : prior.update(target, evidence, old == null || advanced);
            if (gate.percent < 100 && target == 100) reason = "Recovering";
            // Do not let a single plunge immediately redefine the normal price or flow.
            if (advanced && (target > 50 || confirmed)) {
                price = smooth(price, q.low);
                if (!rebuilding) flow = smooth(flow, current);
            }
            if (old != null && !advanced && target == 100 && gate == prior && old.stressStart == 0) continue;
            next.put(q.id, new Item(old == null || advanced ? q.lowTime : old.lowTime,
                    old == null || advanced ? q.highTime : old.highTime, price, flow, gate, reason, start, last));
        }
        if (next.size() > LIMIT) throw new IllegalStateException("Risk archive full");
        Gate f = free.step(seconds), m = members.step(seconds);
        String fs = free.summary(), ms = members.summary();
        return new RiskModel(next, f, m, seconds, fs, ms,
                fs + " • ceiling " + f.percent + "%\n" + ms + " • ceiling " + m.percent
                + "%\nWeighted thresholds 10/20/40% • sparse recovery with pending shocks stops at 25%\n" + report);
    }
}
