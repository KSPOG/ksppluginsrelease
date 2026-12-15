package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.*;
import net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperConfig.Pricing;

/** Each profile gets one budget. Unused allocations remain in cash, including during data gaps. */
final class PaperPortfolio {
    final int capital;
    final int[] ids;
    final PaperStrategy[][] books;
    final long[] lows, highs;
    final long[] peaks, drops;
    boolean running = true;

    PaperPortfolio(int[] items, int capital) {
        validate(items, capital);
        this.capital = capital;
        ids = items.clone();
        lows = new long[ids.length];
        highs = new long[ids.length];
        books = new PaperStrategy[Pricing.values().length][ids.length];
        peaks = new long[books.length];
        drops = new long[books.length];
        for (Pricing profile : Pricing.values())
            for (int i = 0; i < ids.length; i++)
                books[profile.ordinal()][i] = new PaperStrategy(profile, allocation(i));
    }

    private int allocation(int i) {
        return capital / ids.length + (i < capital % ids.length ? 1 : 0);
    }

    static void validate(int[] items, int capital) {
        if (items.length < 1 || items.length > 8 || capital < items.length
                || Arrays.stream(items).anyMatch(i -> i <= 0)
                || Arrays.stream(items).distinct().count() != items.length)
            throw new IllegalArgumentException("Use 1–8 distinct positive IDs and at least 1 GP per item");
    }

    void check() {
        validate(ids, capital);
        if (books.length != Pricing.values().length || lows.length != ids.length
                || highs.length != ids.length || peaks.length != books.length || drops.length != books.length)
            throw new IllegalArgumentException("Bad portfolio dimensions");
        for (Pricing profile : Pricing.values()) {
            int k = profile.ordinal();
            if (books[k].length != ids.length || peaks[k] < 0 || drops[k] < 0)
                throw new IllegalArgumentException("Invalid profile");
            for (int i = 0; i < ids.length; i++) {
                PaperStrategy p = books[k][i];
                if (lows[i] < 0 || highs[i] < 0 || p.profile != profile || p.initial != allocation(i)
                        || p.held < 0 || p.requested < 0 || p.cash < 0 || p.used < 0 || p.last < 0
                        || p.wins < 0 || p.count < p.wins || p.fees < 0
                        || p.held > 0 && p.requested > 0 || p.bid < 0 || p.ask < 0
                        || (long) p.requested * p.bid > p.cash
                        || Math.addExact(p.cash, (long) p.held * p.bid) != Math.addExact(p.initial, p.realized))
                    throw new IllegalArgumentException("Invalid virtual balance");
            }
        }
    }

    // Backtests have hourly observations only. A live resume also needs both quote clocks.
    void checkSaved() {
        check();
        for (int i = 0; i < ids.length; i++) {
            long last = books[0][i].last;
            if (last == 0 ? lows[i] != 0 || highs[i] != 0
                    : !StandaloneFlipperStrategy.fresh(lows[i], last / 1000, 300)
                    || !StandaloneFlipperStrategy.fresh(highs[i], last / 1000, 300))
                throw new IllegalArgumentException("Invalid paper quote clock");
            for (PaperStrategy[] profile : books)
                if (profile[i].last != last || !profile[i].validState())
                    throw new IllegalArgumentException("Inconsistent paper execution state");
        }
    }

    boolean observe(int i, StandaloneFlipperMarket.Quote q, boolean members, long now) {
        if (!running || q == null || q.id != ids[i] || q.members && !members
                || q.lowTime <= lows[i] || q.highTime <= highs[i] || now <= books[0][i].last)
            return false;
        MarketTape.Point point = MarketTape.Point.fresh(q, now);
        if (point == null) return false;
        lows[i] = q.lowTime;
        highs[i] = q.highTime;
        step(i, point);
        return true;
    }

    private void step(int i, MarketTape.Point point) {
        for (PaperStrategy[] profile : books) profile[i].step(point);
    }

    void mark() {
        for (int k = 0; k < books.length; k++) {
            long net = 0;
            for (PaperStrategy p : books[k]) net += p.realized;
            peaks[k] = Math.max(peaks[k], net);
            drops[k] = Math.max(drops[k], peaks[k] - net);
        }
    }

    void replay(MarketTape.Window window) {
        TreeMap<Long, Map<Integer, MarketTape.Point>> events = new TreeMap<>();
        for (int i = 0; i < ids.length; i++) {
            for (MarketTape.Point point : window.get(ids[i]))
                events.computeIfAbsent(point.time, key -> new TreeMap<>()).put(i, point);
        }
        for (var batch : events.values()) {
            batch.forEach(this::step);
            mark();
        }
    }

    Object[][] performanceRows() {
        Object[][] rows = new Object[books.length][];
        for (int k = 0; k < books.length; k++) {
            long cash = 0, net = 0, fees = 0, heldCost = 0, reserved = 0;
            long completed = 0, wins = 0;
            for (PaperStrategy p : books[k]) {
                cash += p.cash;
                net += p.realized;
                fees += p.fees;
                heldCost += (long) p.held * p.bid;
                reserved += (long) p.requested * p.bid;
                completed += p.count;
                wins += p.wins;
            }
            rows[k] = new Object[] {Pricing.values()[k].name(), (long) capital, cash,
                    reserved, heldCost, net, fees, completed, wins,
                    completed == 0 ? null : 100.0 * wins / completed,
                    100.0 * net / capital, drops[k]};
        }
        return rows;
    }

    String summary() {
        StringBuilder text = new StringBuilder("Virtual GP " + capital + "   items " + Arrays.toString(ids));
        for (int k = 0; k < books.length; k++) {
            long cash = 0, net = 0, fees = 0, cost = 0;
            for (PaperStrategy p : books[k]) {
                cash += p.cash;
                net += p.realized;
                fees += p.fees;
                cost += (long) p.held * p.bid;
            }
            text.append("\n").append(Pricing.values()[k]).append("   net ").append(net)
                    .append("   cash ").append(cash).append("   held cost ").append(cost)
                    .append("   fees ").append(fees).append("   portfolio max drop ").append(drops[k]);
            for (int i = 0; i < ids.length; i++)
                text.append("\n  #").append(ids[i]).append("   ").append(books[k][i]);
        }
        return text.toString();
    }
}
