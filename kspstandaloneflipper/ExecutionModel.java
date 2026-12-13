package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperMarket.Quote;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperConfig.Pricing;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.Trade.Phase.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperStrategy.fresh;

/** Rebuildable account-local statistics. No GE actions or market-worker dependencies. */
final class ExecutionModel {
    static final int MIN = 8, LIMIT = 32;
    static final long WINDOW = 30 * Research.DAY;
    enum Regime { UNKNOWN, STRESSED, RISING, FALLING, STABLE }

    static Regime regime(Quote q, long now) {
        if (q == null || q.analysis.fiveMinuteOnly || q.analysis.liquidity <= 0
                || !fresh(q.lowTime, now / 1000, 300) || !fresh(q.highTime, now / 1000, 300)
                || q.analysis.trend == MarketAnalysis.Trend.UNKNOWN) return Regime.UNKNOWN;
        if (q.analysis.materialDropBps >= 300) return Regime.STRESSED;
        // A missing short-term quote is uncertainty, not a directional signal.
        if (q.deviation == Integer.MAX_VALUE && q.history.samples < 3) return Regime.UNKNOWN;
        if (q.history.weak() || (q.confidence < 50 && q.analysis.drawdownBps == 0))
            return Regime.STRESSED;
        switch (q.analysis.trend) {
            case FALLING: return Regime.FALLING;
            case RISING: return Regime.RISING;
            default: return Regime.STABLE;
        }
    }

    /** Optional journal metadata. A prediction stays unscored until a direct receipt. */
    static final class Forecast {
        Regime regime;
        Pricing profile;
        int saleTarget, target, units, price, probabilityBps, samples, filled;
        long start, verified;
        boolean manual;

        boolean valid() {
            return regime != null && regime != Regime.UNKNOWN && profile != null
                    && (target == 100 || !manual && (target == 75 || target == 125))
                    && samples >= 0 && samples <= LIMIT && probabilityBps >= 0 && probabilityBps <= 10000
                    && start > 0 && units > 0 && price > 0;
        }
    }

    static void confirm(Trade previous, Trade next) {
        if (previous == null || !previous.collecting() || !previous.dispatched
                || previous.recovered || next.recovered || next.bankUnits != 0
                || !previous.id.equals(next.id) || previous.item != next.item) return;
        boolean buy = previous.phase == COLLECT_BUY;
        Forecast f = buy ? next.buyForecast : next.sellForecast;
        if (f == null || !f.valid() || f.verified != 0 || f.start > next.updated
                || f.price != (buy ? previous.buy : previous.sell)) return;
        int filled = buy ? next.purchased : next.sold;
        if (buy) {
            if (next.phase != (filled == 0 ? CANCELLED : HELD) || f.units != next.requested
                    || next.buyReprices != 0 || previous.purchased != filled
                    || (filled == 0 ? next.cost != 0 : next.cost <= 0)) return;
        } else if (next.phase != (filled == f.units ? COMPLETE : HELD)
                || next.reprices != 0 || previous.soldBefore != 0 || f.units != next.purchased
                || previous.sold != filled || (filled == 0 ? next.proceeds != 0 : next.proceeds <= 0)) return;
        String terminal = filled == f.units ? (buy ? "BOUGHT" : "SOLD")
                : (buy ? "CANCELLED_BUY" : "CANCELLED_SELL");
        if (filled < 0 || filled > f.units || !terminal.equals(previous.terminal)) return;
        f.filled = filled;
        f.verified = next.updated;
    }

    private static String key(int item, boolean buy, Regime regime, Pricing profile, boolean manual, int target) {
        return item + " " + (buy ? "Buy" : "Sell") + " " + regime + " " + profile
                + (manual ? " manual" : "") + " " + target + "%";
    }

    static final class Stats {
        int n, full, settled, losses;
        long net;
        double error, expected;
        void add(Observation observation) {
            Forecast f = observation.forecast;
            if (observation.net != null) {
                settled++;
                net += observation.net;
                if (observation.net < 0) losses++;
            }
            n++;
            int hit = f.units == f.filled ? 1 : 0;
            full += hit;
            double prior = f.probabilityBps / 10000.0;
            expected += prior;
            error += (prior - hit) * (prior - hit);
        }
        // Beta(2,2) prior. No extreme predictions from a short run of identical outcomes.
        int probability() { return (int) Math.round(10000.0 * (full + 2) / (n + 4)); }
        double brier() { return n == 0 ? Double.NaN : error / n; }
    }

    private static final class Observation {
        final Forecast forecast;
        final Long net;

        Observation(Forecast forecast, Trade t) {
            this.forecast = forecast;
            // Do not attribute rescue sales or replacement exits to the original price.
            net = t.phase == COMPLETE && !t.recovered && t.reprices == 0 && t.dispatched
                    && t.cost > 0 && t.proceeds > 0 && t.sold == t.purchased ? t.net() : null;
        }
    }

    private final Map<String, List<Observation>> groups = new TreeMap<>();
    private final Map<String, String> controls = new HashMap<>();

    ExecutionModel(Collection<Trade> trades, long now) {
        Set<String> seen = new HashSet<>();
        for (Trade t : trades) {
            if (t.bankUnits != 0 || (t.buyForecast == null && t.sellForecast == null)
                    || now - t.updated >= WINDOW || !seen.add(t.id)) continue;
            add(t, t.buyForecast, true, now);
            add(t, t.sellForecast, false, now);
        }
    }

    private void add(Trade t, Forecast f, boolean buy, long now) {
        if (f == null || !f.valid() || f.start < t.created || f.verified < f.start
                || f.verified > t.updated || f.verified > now || now - f.verified >= WINDOW
                || f.filled < 0 || f.filled > f.units) return;
        if (buy) {
            if (t.buyReprices != 0 || f.units != t.requested || f.filled != t.purchased
                    || f.price != t.buy || (f.filled == 0 ? t.phase != CANCELLED || t.cost != 0
                    : t.cost <= 0 || t.buySettledAt != f.verified)) return;
        } else if (f.units != t.purchased || f.filled > t.sold
                || (t.reprices == 0 && (t.sell != f.price || f.filled != t.sold))
                || (f.filled == f.units && (t.phase != COMPLETE || t.proceeds <= 0))) return;
        String id = key(t.item, buy, f.regime, f.profile, f.manual, f.target);
        List<Observation> list = groups.computeIfAbsent(id, k -> new ArrayList<>());
        Observation row = new Observation(f, t);
        int at = Collections.binarySearch(list, row, Comparator.comparingLong(x -> x.forecast.verified));
        list.add(at < 0 ? -at - 1 : at, row);
        if (list.size() > LIMIT) list.remove(0);
        if (f.target != 100) controls.put(id, key(t.item, buy, f.regime, f.profile, false, 100));
    }

    Stats stats(String id, long now) {
        Stats result = new Stats();
        for (Observation row : groups.getOrDefault(id, List.of())) {
            long verified = row.forecast.verified;
            if (now >= verified && now - verified < WINDOW) result.add(row);
        }
        return result;
    }

    Forecast predict(Quote q, boolean buy, Pricing profile, boolean manual, int target,
            int units, int price, long now) {
        Regime regime = regime(q, now);
        if (regime == Regime.UNKNOWN) return null;
        Stats s = stats(key(q.id, buy, regime, profile, manual, target), now);
        Forecast f = new Forecast();
        f.regime = regime;
        f.profile = profile;
        f.manual = manual;
        f.target = target;
        f.units = units;
        f.price = price;
        f.start = now;
        f.samples = s.n;
        f.probabilityBps = s.probability();
        return f;
    }

    // Rank only. Do not veto orders, increase size or infer fills from an open offer.
    double completionWeight(Quote q, Pricing profile, int buyTarget, int sellTarget, long now) {
        Regime regime = regime(q, now);
        if (regime == Regime.UNKNOWN || groups.isEmpty()) return 1;
        double weight = 1;
        for (int side = 0; side < 2; side++) {
            boolean buy = side == 0;
            Stats s = stats(key(q.id, buy, regime, profile, false, buy ? buyTarget : sellTarget), now);
            if (s.n >= MIN) weight = Math.min(weight, .75 + .25 * s.probability() / 10000.0);
        }
        return weight;
    }

    private boolean rollback(String id, long now) {
        String control = controls.get(id);
        if (control == null) return false;
        Stats tuned = stats(id, now);
        if (tuned.n < MIN) return false;
        Stats normal = stats(control, now);
        return tuned.settled >= MIN && tuned.losses * 2 > tuned.settled && tuned.net < 0
                || tuned.probability() <= 3500 || normal.n >= MIN
                && tuned.probability() + 1500 <= normal.probability();
    }

    boolean rollback(Quote q, Pricing profile, int target, long now) {
        Regime r = regime(q, now);
        return target != 100 && (r != Regime.STABLE
                || rollback(key(q.id, true, r, profile, false, target), now)
                || rollback(key(q.id, false, r, profile, false, target), now));
    }

    int timing(Trade t, Quote q, long now, AdaptivePolicy policy, int minutes, boolean better) {
        boolean buy = t.phase == BUYING;
        Forecast f = buy ? t.buyForecast : t.sellForecast;
        if (!policy.timingAuto || policy.defensive || better || f == null || !f.valid()
                || f.verified != 0 || f.samples < MIN || now < f.start || now - f.start >= WINDOW
                || f.price != (buy ? t.buy : t.sell) || f.units != (buy ? t.requested : t.purchased)
                || t.buyReprices != 0 || t.reprices != 0
                || !t.dispatched || t.recovered || t.abortSent || !t.terminal.isEmpty()
                || (!buy && t.phase != SELLING) || (buy ? t.purchased : t.sold) != 0
                || q == null || q.id != t.item || f.regime != Regime.STABLE || regime(q, now) != f.regime
                || OfferTiming.exposure(t, now) >= 3L * policy.baseStale) return minutes;
        if (stats(key(t.item, buy, f.regime, f.profile, f.manual, f.target), now).n < MIN)
            return minutes;
        int change = f.probabilityBps >= 7500 ? 1 : f.probabilityBps <= 3500 ? -1 : 0;
        return Math.max(3, Math.min(2 * policy.baseStale, minutes + change));
    }

    static String active(Collection<Trade> trades) {
        StringBuilder text = new StringBuilder();
        for (Trade t : trades) {
            if (t.phase != BUYING && t.phase != SELLING) continue;
            Forecast f = t.phase == BUYING ? t.buyForecast : t.sellForecast;
            if (f == null || !f.valid() || f.verified != 0 || !t.dispatched) continue;
            String forecast = f.samples == 0 ? "No verified samples (n=0)"
                    : String.format(Locale.ROOT, "%.1f%% estimated full fill (n=%d)",
                            f.probabilityBps / 100.0, f.samples);
            text.append(t.name).append(" #").append(t.item).append(" ").append(t.phase)
                    .append(" • ").append(f.regime).append(" • ").append(forecast)
                    .append(f.samples < MIN ? " • informational only" : "")
                    .append(" • ").append(f.target).append("% target\n");
        }
        return text.toString();
    }

    String report(long now) {
        StringBuilder text = new StringBuilder("Full fill before cancellation • last 32 verified receipts per group over 30 days\n"
                + "Group (item ID, side, regime, profile, target)   Full   Forecast mean   Next estimate   Brier   Settled / losses / net GP   Status\n");
        int rows = 0;
        for (String id : groups.keySet()) {
            Stats s = stats(id, now);
            if (s.n == 0) continue;
            text.append(String.format(Locale.ROOT, "%s   %d/%d   %.1f%%   %.1f%%   %.3f   %d / %d / %d   %s%n",
                    id, s.full, s.n, 100 * s.expected / s.n, s.probability() / 100.0, s.brier(),
                    s.settled, s.losses, s.net,
                    s.n < MIN ? "Learning" : rollback(id, now) ? "Rollback" : "Ready"));
            if (++rows == 200) {
                text.append("Display limited to 200 groups.");
                break;
            }
        }
        if (rows == 0) text.append("Waiting for verified receipts from new offers.");
        return text.toString();
    }
}
