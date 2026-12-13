package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.MarketScan.Entry;

/** One hypothetical basket. No balance is committed until the script dispatches its first bid. */
final class PortfolioPlan {
    static final class Factors {
        static final Factors NEUTRAL = new Factors(1, 1, 1);
        final double risk, liquidity, diversity;

        Factors(double risk, double liquidity, double diversity) {
            this.risk = risk;
            this.liquidity = liquidity;
            this.diversity = diversity;
        }

        double score() { return risk * liquidity * diversity; }

        String explain() {
            return String.format(Locale.ROOT, "Return ×%.2f • liquidity ×%.2f • diversification ×%.2f",
                    risk, liquidity, diversity);
        }
    }

    private static final class Bid {
        final Entry entry;
        final String category;
        final int price, minimum, limit, shockRate;
        final long cost;
        final double risk, flow;
        double overlap, weight;
        int quantity, ceiling;

        Bid(Entry e, int cap, long profitFloor, double risk, double flow, int shockRate) {
            this.shockRate = shockRate;
            entry = e;
            category = Research.category(e.quote.name);
            price = e.prices.buy;
            long margin = e.eligibleMargin;
            minimum = (int) Math.max(1, (profitFloor + margin - 1) / margin);
            cost = (long) minimum * price;
            limit = Math.min(e.quantity, cap / price);
            this.risk = risk;
            this.flow = flow;
        }

        Factors factors() { return new Factors(risk, flow, 1 - .5 * overlap); }

        void reserve() {
            quantity = minimum;
            Factors factors = factors();
            ceiling = Math.max(minimum, (int) (limit * Math.min(1, risk) * flow * factors.diversity));
            double roi = entry.profit / ((double) entry.quantity * price);
            weight = factors.score() * Math.pow(Math.max(1, entry.hourly)
                    * (1 + Math.min(1, roi)) * Math.sqrt(Math.max(1, entry.quote.analysis.liquidity)), .25);
        }

        Entry resize(int units, Ranking ranking) {
            long margin = entry.profit / entry.quantity;
            return new Entry(entry.quote, entry.prices, units, entry.remaining, margin * units,
                    ranking.hourly(entry.quote, margin, units), ranking.cycleFactor(entry.quote.id),
                    entry.signal, factors(), entry.eligibleMargin, entry.completion);
        }
    }

    private final Map<String, Long> room = new HashMap<>();
    private final List<Bid> pending = new ArrayList<>(), selected = new ArrayList<>();
    private final PortfolioHistory history;
    private final Ranking ranking;
    private final MarketScan pool;
    private final int slots;
    private long free, stressLeft, freeMarket;

    PortfolioPlan(MarketScan pool, int cash, int slots, long minTotal, Ranking ranking,
            SlotBook positions, Concentration.Remaining caps, PortfolioHistory history, boolean auto) {
        this(pool, cash, slots, minTotal, ranking, positions, caps, history, auto, null);
    }

    PortfolioPlan(MarketScan pool, int cash, int slots, long minTotal, Ranking ranking,
            SlotBook positions, Concentration.Remaining caps, PortfolioHistory history,
            boolean auto, CapitalRisk protection) {
        this(pool, cash, slots, minTotal, ranking, positions, caps, history, auto, protection, cash);
    }

    PortfolioPlan(MarketScan pool, int cash, int slots, long minTotal, Ranking ranking,
            SlotBook positions, Concentration.Remaining caps, PortfolioHistory history,
            boolean auto, CapitalRisk protection, int freeMarketRoom) {
        freeMarket = Math.max(0, freeMarketRoom);
        boolean enforce = auto && protection != null;
        stressLeft = enforce ? protection.remainingHundredths : Long.MAX_VALUE;
        this.pool = pool;
        this.slots = Math.min(8, Math.max(0, slots));
        this.free = Math.max(0, cash);
        this.ranking = ranking;
        this.history = auto ? history : PortfolioHistory.EMPTY;
        double target = Math.max(1, free / (double) Math.max(1, slots));
        for (Entry e : pool.entries) {
            if (e.quantity <= 0 || e.eligibleMargin <= 0 || e.prices.buy <= 0 || e.profit < Math.max(minTotal, e.quantity)) continue;
            // Compare one percent of slower-side hourly turnover with one equal-weight slot.
            double turnover = e.prices.buy * (double) e.quote.analysis.liquidity;
            double flow = auto ? Math.max(.60, Math.min(1, Math.sqrt(turnover / (100 * target)))) : 1;
            double risk = auto ? ranking.riskWeight(e.quote.id, pool.time) : 1;
            int rate = enforce ? protection.shockRate(e.quote.id) : 20;
            int cap = (int) Math.min(caps.cash(e.quote.name), stressLeft / rate);
            if (!e.quote.members) cap = (int) Math.min(cap, freeMarket);
            Bid bid = new Bid(e, cap, minTotal, risk, flow, rate);
            if (bid.minimum > bid.limit || bid.cost > free) continue;
            room.putIfAbsent(bid.category, caps.groupRoom(e.quote.name));
            pending.add(bid);
        }
        pending.sort(Comparator.comparingLong(b -> b.cost));
        if (auto) for (Trade t : positions.open)
            penalize(t.item, SlotBook.atRisk(t) / target);
    }

    private void penalize(int id, double share) {
        if (share <= 0 || history == PortfolioHistory.EMPTY) return;
        for (Bid bid : pending) {
            Double r = history.correlation(id, bid.entry.quote.id, pool.time);
            if (r != null && r >= .8) bid.overlap = Math.max(bid.overlap, Math.min(1, share) * r);
        }
    }

    // Estimate coverage with the cheapest feasible minima and item-specific shock rates
    // left after a proposed selection. Never reserve a category's remaining GP twice.
    private int coverage(Bid proposed, int slots) {
        long left = free - proposed.cost;
        long stress = stressLeft - proposed.cost * proposed.shockRate;
        long segment = freeMarket - (proposed.entry.quote.members ? 0 : proposed.cost);
        if (segment < 0 || stress < 0 || left < 0 || proposed.cost > room.get(proposed.category)) return 0;
        if (slots == 1) return 1;
        Map<String, Long> budget = new HashMap<>(room);
        budget.merge(proposed.category, -proposed.cost, Long::sum);
        int n = 1;
        for (Bid other : pending) {
            if (other.cost > left || n == slots) break;
            if (other == proposed || other.cost * other.shockRate > stress || other.cost > budget.get(other.category)) continue;
            if (!other.entry.quote.members) {
                if (other.cost > segment) continue;
                segment -= other.cost;
            }
            budget.merge(other.category, -other.cost, Long::sum);
            left -= other.cost;
            stress -= other.cost * other.shockRate;
            n++;
        }
        return n;
    }

    private Bid choose(int slots) {
        Bid best = null;
        int count = 0;
        double score = 0;
        for (Bid b : pending) {
            int n = coverage(b, slots);
            if (n == 0) continue;
            double value = b.entry.hourly * b.factors().score();
            if (best == null || prefer(b, n, value, best, count, score)) {
                best = b;
                count = n;
                score = value;
            }
        }
        return best;
    }

    private boolean prefer(Bid b, int n, double value, Bid best, int count, double score) {
        boolean differentMarket = b.entry.quote.members != best.entry.quote.members;
        if (selected.isEmpty() && differentMarket) return b.entry.quote.members;
        if (n != count) return n > count;
        if (differentMarket) return b.entry.quote.members;
        if (value != score) return value > score;
        return b.entry.quote.id < best.entry.quote.id;
    }

    private int roomFor(Bid b) {
        long cash = b.entry.quote.members ? free : Math.min(free, freeMarket);
        long allowance = Math.min(stressLeft / b.shockRate, Math.min(cash, room.get(b.category)));
        return (int) Math.min(b.ceiling - b.quantity, allowance / b.price);
    }

    private void spend(Bid b, int units) {
        long amount = (long) units * b.price;
        room.merge(b.category, -amount, Long::sum);
        free -= amount;
        if (!b.entry.quote.members) freeMarket -= amount;
        stressLeft -= amount * b.shockRate;
    }

    private void distribute() {
        if (selected.size() >= 4) {
            double total = selected.stream().mapToDouble(b -> b.weight).sum();
            double largest = selected.stream().mapToDouble(b -> b.weight).max().orElse(0);
            double cap = 2 * (total - largest) / (selected.size() - 1);
            for (Bid b : selected) b.weight = Math.min(cap, b.weight);
        }
        // Split both shared category room and overall cash. Recycle capped shares,
        // then assign rounding remainders in selection order.
        for (int pass = 0; pass <= selected.size() && free > 0; pass++) {
            double total = 0, segmentWeight = 0;
            long segment = freeMarket;
            Map<String, Double> weights = new HashMap<>();
            Map<String, Long> available = new HashMap<>(room);
            long start = free, initialStress = stressLeft;
            for (Bid b : selected) if (roomFor(b) > 0) {
                total += b.weight;
                if (!b.entry.quote.members) segmentWeight += b.weight;
                weights.merge(b.category, b.weight, Double::sum);
            }
            if (total == 0) return;
            for (Bid b : selected) {
                if (roomFor(b) == 0) continue;
                double share = Math.min(start / total, available.get(b.category) / weights.get(b.category));
                if (!b.entry.quote.members) share = Math.min(share, segment / segmentWeight);
                share = Math.min(share, initialStress / (total * b.shockRate));
                int extra = Math.min(roomFor(b), (int) (share * b.weight / b.price));
                b.quantity += extra;
                spend(b, extra);
            }
            if (start == free) break;
        }
        for (Bid b : selected) {
            int extra = roomFor(b);
            b.quantity += extra;
            spend(b, extra);
        }
    }

    MarketScan build() {
        MarketScan.Top top = new MarketScan.Top();
        if (slots <= 1) {
            // Single-slot opportunities are alternatives, never simultaneous reservations.
            for (Bid b : pending) {
                b.reserve();
                top.add(b.resize(Math.min(b.ceiling, (int) (free / b.price)), ranking));
            }
        } else {
            while (selected.size() < slots) {
                Bid b = choose(slots - selected.size());
                if (b == null) break;
                pending.remove(b);
                selected.add(b);
                b.reserve();
                spend(b, b.minimum);
                penalize(b.entry.quote.id, 1);
            }
            distribute();
            for (Bid b : selected) top.add(b.resize(b.quantity, ranking));
        }
        String summary = slots <= 1 ? "Single-order alternatives"
                : "Plan " + selected.size() + "/" + slots + " slots • " + free + " GP unallocated";
        return top.snapshot(pool.time, pool.scanned, pool.eligible, pool.filters + " | " + summary);
    }
}
