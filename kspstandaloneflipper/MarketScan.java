package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.PriorityQueue;

/** One immutable scan shared by order placement, the overlay and the history window. */
final class MarketScan {
    static final class Entry {
        final StandaloneFlipperMarket.Quote quote;
        final MarketAnalysis.Prices prices;
        final int quantity, remaining;
        final long profit, eligibleMargin;
        final double hourly, cycleFactor, completion;
        final ResearchSignal signal;
        final PortfolioPlan.Factors factors;

        Entry(
                StandaloneFlipperMarket.Quote quote,
                MarketAnalysis.Prices prices,
                int quantity,
                int remaining,
                long profit,
                double hourly) {
            this(quote, prices, quantity, remaining, profit, hourly, 1);
        }

        Entry(StandaloneFlipperMarket.Quote quote, MarketAnalysis.Prices prices,
                int quantity, int remaining, long profit, double hourly, double cycleFactor) {
            this(quote, prices, quantity, remaining, profit, hourly, cycleFactor, ResearchSignal.NONE);
        }

        Entry(StandaloneFlipperMarket.Quote quote, MarketAnalysis.Prices prices,
                int quantity, int remaining, long profit, double hourly, double cycleFactor,
                ResearchSignal signal) {
            this(quote, prices, quantity, remaining, profit, hourly, cycleFactor, signal,
                    PortfolioPlan.Factors.NEUTRAL);
        }

        Entry(StandaloneFlipperMarket.Quote quote, MarketAnalysis.Prices prices,
                int quantity, int remaining, long profit, double hourly, double cycleFactor,
                ResearchSignal signal, PortfolioPlan.Factors factors) {
            this(quote, prices, quantity, remaining, profit, hourly, cycleFactor, signal, factors, Long.MAX_VALUE);
        }

        Entry(StandaloneFlipperMarket.Quote quote, MarketAnalysis.Prices prices,
                int quantity, int remaining, long profit, double hourly, double cycleFactor,
                ResearchSignal signal, PortfolioPlan.Factors factors, long priorMargin) {
            this(quote, prices, quantity, remaining, profit, hourly, cycleFactor, signal, factors, priorMargin, 1);
        }

        Entry(StandaloneFlipperMarket.Quote quote, MarketAnalysis.Prices prices,
                int quantity, int remaining, long profit, double hourly, double cycleFactor,
                ResearchSignal signal, PortfolioPlan.Factors factors, long priorMargin, double completion) {
            this.completion = completion;
            eligibleMargin = Math.min(priorMargin, profit / Math.max(1, quantity));
            this.factors = factors;
            this.signal = signal;
            this.cycleFactor = cycleFactor * signal.duration;
            this.quote = quote;
            this.prices = prices;
            this.quantity = quantity;
            this.remaining = remaining;
            this.profit = profit;
            this.hourly = signal.rate(hourly) * completion;
        }

        long fillSeconds(boolean buy) {
            return (long) Math.ceil(quote.analysis.fillMillis(buy, quantity) * signal.duration / 1000.0);
        }

        long minutes() {
            return Math.max(1L, (long) Math.ceil(quote.analysis.cycleHours(quantity) * 60 * cycleFactor));
        }

        Object[] row() {
            return new Object[] {
                quote.name,
                quote.id,
                prices.buy,
                prices.sell,
                quantity,
                profit,
                Math.round(hourly),
                quote.analysis.liquidity,
                remaining,
                quote.analysis.trend.name(),
                quote.history.trend.name(),
                quote.history.samples,
                quote.history.stability < 0 ? null : quote.history.stability,
                quote.confidence,
                minutes()
            };
        }
    }

    private static final Comparator<Entry> ORDER =
            // The scanner has already removed members items on F2P or when disabled.
            Comparator.comparing((Entry e) -> !e.quote.members)
                    .thenComparing(Comparator.comparingDouble((Entry e) -> e.hourly * e.factors.score()).reversed())
                    .thenComparingInt(e -> e.quote.id);

    static final class Top {
        private final PriorityQueue<Entry> entries = new PriorityQueue<>(ORDER.reversed());

        // Preserve affordable alternatives outside a crowded high-score category.
        // Six categories, at most eight additional candidates each.
        private final Map<String, PriorityQueue<Entry>> alternatives = new HashMap<>();
        private final int slots;
        private final Comparator<Entry> cheapest;

        Top() { this(0, 0); }

        Top(int slots, long minimum) {
            this.slots = Math.min(8, slots);
            cheapest = Comparator.comparingLong((Entry e) ->
                    ((minimum + e.eligibleMargin - 1) / e.eligibleMargin) * e.prices.buy)
                    .thenComparing(ORDER);
        }

        void add(Entry e) {
            if (slots > 1 && e.eligibleMargin > 0) {
                var group = alternatives.computeIfAbsent(Research.category(e.quote.name),
                        k -> new PriorityQueue<>(cheapest.reversed()));
                group.add(e);
                if (group.size() > slots) group.remove();
            }
            entries.add(e);
            if (entries.size() > 25) entries.remove();
        }

        MarketScan snapshot(long now, int scanned, int eligible, String filters) {
            List<Entry> sorted = new ArrayList<>(entries);
            for (var group : alternatives.values())
                for (Entry e : group) if (!entries.contains(e)) sorted.add(e);
            sorted.sort(ORDER);
            return new MarketScan(now, scanned, eligible, filters, sorted);
        }
    }

    static final MarketScan EMPTY = new MarketScan(0, 0, 0, "Waiting for scan", List.of());
    final long time;
    final int scanned, eligible;
    final String filters;
    final List<Entry> entries;
    final List<String> diagnostics;

    MarketScan audited(List<String> rows) {
        return new MarketScan(time, scanned, eligible, filters, entries, rows);
    }

    private MarketScan(long time, int scanned, int eligible, String filters, List<Entry> entries) {
        this(time, scanned, eligible, filters, entries, List.of());
    }

    private MarketScan(long time, int scanned, int eligible, String filters, List<Entry> entries,
            List<String> diagnostics) {
        this.diagnostics = List.copyOf(diagnostics);
        this.time = time;
        this.scanned = scanned;
        this.eligible = eligible;
        this.filters = filters;
        this.entries = List.copyOf(entries);
    }

    Entry best() {
        return entries.isEmpty() ? null : entries.get(0);
    }
}
