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
        double timedNet, timedHours;
        long timedCount, forecasts, forecastNet, actualNet, forecastMinutes, actualMinutes;

        void add(Trade t) {
            name = t.name;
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
                actualMinutes += Math.max(1, (t.updated - t.created + 59999) / 60000);
            }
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

        int allocationPercent() {
            if (lossStreak > 0 || net < 0) return 50;
            if (count >= 3 && net > 0 && wins * 2 > count) return 100;
            return 75;
        }

        // Two neutral observations reduce the influence of a single outcome.
        double weight() {
            return 1.0 + 0.25 * (wins - losses) / (count + 2.0);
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
    private long latestLoss, latestWin;

    boolean defensive() {
        return latestLoss > latestWin;
    }

    int performance(int item) {
        Performance p = results.get(item);
        return p == null ? 75 : p.allocationPercent();
    }

    // The account ledger supplies one latest snapshot per trade in submission order.
    Ranking(Collection<Trade> trades) {
        Trade first = firstFunded(trades);
        if (first != null) baseline = first.openingCapital;
        for (Trade trade : trades) {
            if (trade.phase != Trade.Phase.COMPLETE) continue;
            if (trade.net() < 0) latestLoss = Math.max(latestLoss, trade.updated);
            if (trade.net() > 0) latestWin = Math.max(latestWin, trade.updated);
            results.computeIfAbsent(trade.item, key -> new Performance()).add(trade);
            if (first != null && SETTLEMENT_ORDER.compare(trade, first) >= 0)
                growth += trade.net();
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

    Object[][] itemRows() {
        return results.entrySet().stream()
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
                                p.forecasts == 0 ? null : p.actualMinutes
                            };
                        })
                .toArray(Object[][]::new);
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

    double hourly(StandaloneFlipperMarket.Quote q, long margin, int quantity) {
        Performance p = results.get(q.id);
        double estimate =
                score(q, margin, quantity)
                        * (p == null ? 1.0 : p.weight())
                        / q.analysis.cycleHours(quantity);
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
                + " GP/unit"
                + (p == null || p.timedCount == 0
                        ? ""
                        : " | realized "
                                + Math.round(p.timedNet / p.timedHours)
                                + " GP/h ("
                                + p.timedCount
                                + ")");
    }
}
