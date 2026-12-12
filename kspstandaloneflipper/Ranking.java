package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

/** Relative score only. No ranking adjustment is booked as profit. */
final class Ranking {
    static final class Performance {
        String name;
        long count, wins, losses, cost, net, units, lastSettlement;
        int lossStreak;
        double recentReturn, profitError, timeError, shortfall;
        double timedNet, timedHours;
        long timedCount, forecasts, forecastNet, actualNet, forecastMinutes, actualMinutes;

        // Populated in settlement order during journal replay.
        private final double[] returns = new double[32];
        private final long[] settledAt = new long[32];
        private int nextReturn;

        // Equal weight per closed position. Shrink the downside-adjusted mean toward neutral.
        double riskWeight(long now) {
            int n = 0;
            double sum = 0, downside = 0;
            for (int i = 0; i < returns.length; i++) {
                if (settledAt[i] <= 0 || settledAt[i] > now || now - settledAt[i] >= 30 * Research.DAY)
                    continue;
                n++;
                sum += returns[i];
                if (returns[i] < 0) downside += returns[i] * returns[i];
            }
            if (n < 4) return 1;
            double adjusted = sum / n - Math.sqrt(downside / n);
            return 1 + Math.max(-.35, Math.min(.15, adjusted * 5)) * n / (n + 8.0);
        }

        private final double[] recentCycles = new double[32];
        private int index, size;
        private double factor = Double.NaN;

        double cycleFactor() {
            if (size < 3) return 1;
            if (Double.isNaN(factor)) {
                double[] sorted = java.util.Arrays.copyOf(recentCycles, size);
                java.util.Arrays.sort(sorted);
                double median = (sorted[(size - 1) / 2] + sorted[size / 2]) / 2;
                factor = 1 + (median - 1) * size / (size + 10.0);
            }
            return factor;
        }

        void add(Trade t) {
            name = t.name;
            if (t.phase == Trade.Phase.COMPLETE && t.bankUnits == 0 && !t.recovered
                    && t.dispatched && t.purchased > 0 && t.purchased == t.sold && t.cost > 0
                    && t.proceeds > 0 && t.created > 0 && t.updated > t.created) {
                returns[nextReturn] = Math.max(-.25, Math.min(.25, t.net() / (double) t.cost));
                settledAt[nextReturn] = t.updated;
                nextReturn = (nextReturn + 1) % returns.length;
            }
            if (t.created > 0 && t.updated > t.created) {
                timedHours += Math.max(60000L, t.updated - t.created) / 3600000.0;
                timedNet += t.net();
                timedCount++;
            }
            if (t.estimatedMinutes > 0 && t.estimatedNet > 0 && t.created > 0 && t.updated >= t.created) {
                forecasts++;
                forecastNet += t.estimatedNet;
                actualNet += t.net();
                forecastMinutes += t.estimatedMinutes;
                long elapsed = Math.max(1, (t.updated - t.created + 59999) / 60000);
                actualMinutes += elapsed;
                double profitRatio = (double) t.net() / t.estimatedNet;
                double timeRatio = (double) elapsed / t.estimatedMinutes;
                if (!t.recovered && t.bankUnits == 0 && t.purchased > 0 && t.sold == t.purchased
                        && t.cost > 0 && t.buySettledAt > t.created && t.buySettledAt <= t.updated) {
                    recentCycles[index] = Math.max(.5, Math.min(2, timeRatio));
                    index = (index + 1) % recentCycles.length;
                    size = Math.min(size + 1, recentCycles.length);
                    factor = Double.NaN;
                }
                profitError += Math.min(1, Math.abs(1 - profitRatio));
                timeError += Math.min(1, Math.abs(1 - timeRatio));
                // Penalize missed targets only. Beating a forecast is not a risk signal.
                shortfall += 0.6 * Math.min(1, Math.max(0, 1 - profitRatio))
                        + 0.4 * Math.min(1, Math.max(0, timeRatio - 1));
            }
            double outcome = t.cost <= 0 ? 0 : Math.max(-1, Math.min(1, 50.0 * t.net() / t.cost));
            recentReturn = 0.75 * recentReturn + 0.25 * outcome;
            count++;
            cost += t.cost;
            net += t.net();
            units += t.sold;
            if (t.net() > 0) wins++;
            if (t.net() < 0) losses++;
            lossStreak = t.net() < 0 ? lossStreak + 1 : 0;
            lastSettlement = t.updated;
        }

        double adjust(double estimate) {
            if (timedCount == 0 || estimate <= 0 || !Double.isFinite(estimate)) return estimate;
            double realized = timedNet / timedHours;
            double bounded = Math.max(0, Math.min(estimate * 2, realized));
            double trust = 0.2 * timedCount / (timedCount + 4.0);
            return estimate + trust * (bounded - estimate);
        }

        double roi() {
            return cost == 0 ? 0 : 100.0 * net / cost;
        }

        boolean excluded(long now) {
            return lossStreak >= 2 && lastSettlement > now - 3600000L;
        }

        int score() {
            double record = (wins - losses) / (count + 2.0);
            double result = 50 + 25 * record + 25 * recentReturn - 30 * shortfall / (forecasts + 3);
            return (int) Math.round(Math.max(0, Math.min(100, result)));
        }

        Integer accuracy(double error) {
            return forecasts == 0 ? null : (int) Math.round(100 * (1 - error / forecasts));
        }

        int allocationPercent() {
            int base = basePercent();
            if (count < 3) return base;
            // Keep the existing tier as a ceiling. Three neutral samples temper early misses.
            int ceiling = Math.min(base, 50 + score());
            return (int) Math.round(ceiling * (1 - 0.25 * shortfall / (forecasts + 3)));
        }

        private int basePercent() {
            if (lossStreak > 0 || net < 0) return 50;
            if (count >= 3 && net > 0 && wins * 2 > count) return 100;
            return 75;
        }

        // Two neutral observations reduce the influence of a single outcome.
        double weight() {
            double history = 0.25 * (wins - losses) / (count + 2.0);
            return 1.0 + history + (score() - 50) / 500.0;
        }
    }

    private final Map<Integer, Performance> results = new HashMap<>();
    static final java.util.Comparator<Trade> SETTLEMENT_ORDER =
            java.util.Comparator.comparingLong((Trade t) -> t.updated).thenComparing(t -> t.id);

    static Trade firstFunded(Collection<Trade> trades) {
        return trades.stream()
                .filter(t -> t.phase == Trade.Phase.COMPLETE && t.openingCapital > 0)
                .min(SETTLEMENT_ORDER)
                .orElse(null);
    }

    private long baseline, growth;
    private long peak, worstDrop, pauseUntil;
    private boolean lastLoss;

    long peakCapital() {
        return baseline + peak;
    }

    long drawdown() {
        return peak - growth;
    }

    long maximumDrawdown() {
        return worstDrop;
    }

    double drawdownPct() {
        return baseline == 0 ? 0 : 100.0 * drawdown() / peakCapital();
    }

    long pauseSeconds(long now) {
        return Math.max(0, pauseUntil - now + 999) / 1000;
    }

    String drawdownLabel() {
        return baseline == 0 ? "Awaiting baseline"
                : String.format(java.util.Locale.ROOT, "%,d GP (%.2f%%)", drawdown(), drawdownPct());
    }

    double riskWeight(int item, long now) {
        Performance p = results.get(item);
        return p == null ? 1 : p.riskWeight(now);
    }

    long settlements(int item) {
        Performance p = results.get(item);
        return p == null ? 0 : p.count;
    }

    Long settledProfit(int item) {
        Performance p = results.get(item);
        return p == null ? null : p.net;
    }

    int itemScore(int item) {
        Performance p = results.get(item);
        return p == null ? 50 : p.score();
    }

    boolean defensive() {
        return lastLoss;
    }

    int performance(int item) {
        Performance p = results.get(item);
        return p == null ? 75 : p.allocationPercent();
    }

    // The account ledger supplies one latest snapshot per trade in submission order.
    Ranking(Collection<Trade> trades) {
        Trade[] settled = trades.stream().filter(t -> t.phase == Trade.Phase.COMPLETE)
                .sorted(SETTLEMENT_ORDER).toArray(Trade[]::new);
        int consecutiveLosses = 0;
        for (Trade trade : settled) {
            if (trade.net() != 0) lastLoss = trade.net() < 0;
            consecutiveLosses = trade.net() < 0 ? consecutiveLosses + 1 : 0;
            if (consecutiveLosses >= 3) pauseUntil = trade.updated + 1800000L;
            results.computeIfAbsent(trade.item, key -> new Performance()).add(trade);
            if (baseline == 0 && trade.openingCapital > 0) baseline = trade.openingCapital;
            if (baseline == 0) continue;
            growth += trade.net();
            peak = Math.max(peak, growth);
            worstDrop = Math.max(worstDrop, drawdown());
        }
    }

    String growthLabel() {
        return baseline == 0
                ? "Awaiting settlement"
                : String.format(
                        java.util.Locale.ROOT,
                        "%+,d GP (%+.2f%%)",
                        growth,
                        100.0 * growth / baseline);
    }

    boolean excluded(int item, long now) {
        Performance p = results.get(item);
        return p != null && p.excluded(now);
    }

    int allocation(int item, int capital) {
        Performance p = results.get(item);
        return (int) (Math.max(0, capital) * (long) (p == null ? 75 : p.allocationPercent()) / 100);
    }

    long historicalUnitNet(int item) {
        Performance p = results.get(item);
        return p == null ? Long.MIN_VALUE : p.net / p.units;
    }

    // A ranking is replaced on settlement. Reuse its read-only dashboard rows between fills.
    private Object[][] dashboardRows;

    synchronized Object[][] itemRows() {
        if (dashboardRows != null) return dashboardRows;
        dashboardRows = results.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(
                        entry -> {
                            Performance p = entry.getValue();
                            return new Object[] {
                                entry.getKey(),
                                p.name,
                                p.count,
                                p.wins,
                                p.losses,
                                p.units,
                                p.net,
                                p.roi(),
                                p.allocationPercent(),
                                p.lossStreak >= 2
                                        ? java.time.Instant.ofEpochMilli(
                                                        p.lastSettlement + 3600000L)
                                                .toString()
                                        : "",
                                p.forecasts,
                                p.forecasts == 0 ? null : p.forecastNet,
                                p.forecasts == 0 ? null : p.actualNet,
                                p.forecasts == 0 ? null : p.forecastMinutes,
                                p.forecasts == 0 ? null : p.actualMinutes,
                                p.score(),
                                p.accuracy(p.profitError),
                                p.accuracy(p.timeError)
                            };
                        })
                .toArray(Object[][]::new);
        return dashboardRows;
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
        double confidence = 0.65 + 0.35 * q.confidence / 100.0;
        return margin * (double) quantity * evidence * stability * confidence;
    }

    // Shrink the realized / predicted duration ratio toward 1 for small samples.
    // Cap the influence of offline gaps and unusually fast settlements.
    double cycleFactor(int id) {
        Performance p = results.get(id);
        return p == null ? 1 : p.cycleFactor();
    }

    double hourly(StandaloneFlipperMarket.Quote q, long margin, int quantity) {
        Performance p = results.get(q.id);
        double estimate =
                score(q, margin, quantity)
                        * (p == null ? 1.0 : p.weight())
                        / (q.analysis.cycleHours(quantity) * cycleFactor(q.id));
        return p == null ? estimate : p.adjust(estimate);
    }

    private static String value(long n) {
        return n == Long.MIN_VALUE ? "?" : Long.toString(n);
    }

    String explain(StandaloneFlipperMarket.Quote q) {
        Performance p = results.get(q.id);
        return "5m / 1h margin "
                + value(q.fastMargin)
                + " / "
                + value(q.hourMargin)
                + " GP | past net "
                + value(historicalUnitNet(q.id))
                + " GP/unit | score " + itemScore(q.id) + "/100"
                + (p == null || p.timedCount == 0
                        ? ""
                        : " | realized "
                                + Math.round(p.timedNet / p.timedHours)
                                + " GP/h ("
                                + p.timedCount
                                + ")");
    }
}
