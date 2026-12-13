package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperStrategy.*;
import net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperConfig.Pricing;

/** Single-item virtual wallet. No client, journal, or GE action references. */
final class PaperStrategy {
    final Pricing profile;
    // Fixed seed for standalone trials. For pooled wallets this tracks net transfers
    // from the shared balance, preserving cash + held cost = transfers + realized.
    long initial;
    long cash, fees, realized, forecast, peak, drawdown, last, bought, pending, limitStart;
    int count, wins, held, requested, bid, ask, used;
    private double participation;

    PaperStrategy(Pricing profile, int capital) {
        if (capital <= 0) throw new IllegalArgumentException("Positive virtual capital required");
        this.profile = profile;
        initial = cash = capital;
    }

    void step(MarketTape.Point p) {
        step(p, 100);
    }

    // Only the walk-forward replay varies this percentage. Preserve the existing
    // profile's wallet, participation, fees, four-hour limit and fill rules.
    void step(MarketTape.Point p, int offsetPercent) {
        step(p, offsetPercent, -1);
    }

    void stepShared(MarketTape.Point point, long allowance) {
        step(point, 100, allowance);
        if (held == 0) {
            // Return idle funds to the pool. Only the posted bid needs local backing.
            cash = (long) requested * bid;
            initial = Math.subtractExact(cash, realized);
        }
    }

    // Shared account budgets constrain new orders only. Outstanding bids were
    // already funded at submission and fills must retain their original price.
    private void step(MarketTape.Point p, int offsetPercent, long allowance) {
        if (offsetPercent != 75 && offsetPercent != 100 && offsetPercent != 125)
            throw new IllegalArgumentException("Invalid strategy offset");
        if (p.time <= last) return;
        long elapsed = Math.min(MarketTape.HOUR, p.time - last);
        last = p.time;
        if (p.time - limitStart >= 4 * MarketTape.HOUR) {
            limitStart = 0;
            used = 0;
        }
        // A posted order can only fill on a subsequent observation.
        if (held > 0) {
            boolean exit = p.time - bought >= 4 * MarketTape.HOUR;
            if (!exit && p.high < ask) return;
            int price = exit ? p.low : ask;
            int units = Math.min(held, capacity(p.flow, elapsed));
            if (units == 0) return;
            long fee = tax(price) * units;
            fees += fee;
            cash += (long) units * price - fee;
            realized += margin(bid, price) * units;
            forecast += margin(bid, ask) * units;
            peak = Math.max(peak, realized);
            drawdown = Math.max(drawdown, peak - realized);
            held -= units;
            if (held == 0) {
                count++;
                if (cash > before) wins++;
                participation = 0;
            }
            return;
        }
        if (requested > 0 && p.time - pending <= 2 * MarketTape.HOUR && p.low <= bid) {
            int units = Math.min(requested, Math.min(p.limit - used, capacity(p.flow, elapsed)));
            if (units > 0) {
                held = units;
                if (used == 0) limitStart = p.time;
                used += units;
                before = cash;
                cash -= (long) bid * held;
                bought = p.time;
                requested = 0;
                participation = 0;
                return;
            }
        }
        int risk = profile == Pricing.CONSERVATIVE ? 0 : profile == Pricing.BALANCED ? 1 : 2;
        long room = Math.max(0, margin(p.low, p.high) - 1);
        int step = (int) Math.round((room * risk / 10) * offsetPercent / 100.0);
        bid = p.low + step;
        ask = p.high - step;
        pending = p.time;
        long spend = allowance < 0 ? cash * (30 + risk * 10) / 100 : allowance;
        requested = margin(bid, ask) <= 0 ? 0 : (int) Math.max(0, Math.min(p.limit - used,
                Math.min(p.flow / 20, spend / bid)));
    }

    private long before;

    boolean validState() {
        return Double.isFinite(participation) && participation >= 0 && participation < 1
                && bought >= 0 && bought <= last && pending >= 0 && pending <= last
                && limitStart >= 0 && limitStart <= last && peak >= 0 && drawdown >= 0
                && (held == 0 || bought > pending && pending > 0 && before >= (long) held * bid)
                && (requested == 0 || pending == last && pending > 0)
                && (requested == 0 && held == 0 || bid > 0 && ask > bid);
    }

    private int capacity(int flow, long elapsed) {
        participation += flow * (double) elapsed / (20 * MarketTape.HOUR);
        int units = (int) participation;
        participation -= units;
        return units;
    }

    @Override public String toString() {
        return profile + "   " + count + " closed / " + wins + " wins   net " + realized
                + " GP   fees " + fees + "   forecast on sold units " + forecast
                + "   max drop " + drawdown + "   cash " + cash + "   held " + held;
    }
}
