package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperConfig.Pricing;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperMarket.Quote;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.MarketTape.Point;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperStrategy.margin;

/** One writer on the public feed worker. No account data, trading commands or HTTP client. */
final class AutoResearch {
    static final int LIMIT = 2048, BATCH = 128, CAPITAL = 100_000_000;
    static final long INTERVAL = 60000, RETENTION = 30 * Research.DAY;

    static final class Profile {
        final int id;
        String name;
        boolean members;
        long first, lowTime, highTime, samples, positive;
        double meanMargin, meanFlow, meanReturn, m2, lastMid;
        final PaperStrategy wallet = new PaperStrategy(Pricing.BALANCED, CAPITAL);

        Profile(int id) { this.id = id; }

        // Gson omits nulls. Legacy profiles have exactly the wallet clock and must
        // still pass the store's canonical JSON integrity check byte for byte.
        private Long observed;
        long lastObservation() { return observed == null ? wallet.last : observed; }

        void observe(Quote q, Point point) {
            observe(q, point, true);
        }

        void observe(Quote q, Point point, boolean simulate) {
            name = q.name;
            members = q.members;
            lowTime = q.lowTime;
            highTime = q.highTime;
            if (samples++ == 0) first = point.time;
            long spread = margin(point.low, point.high);
            if (spread > 0) positive++;
            meanMargin += (spread - meanMargin) / samples;
            meanFlow += (point.flow - meanFlow) / samples;
            if (samples > 1) {
                double change = Math.log(point.mid() / lastMid);
                double delta = change - meanReturn;
                meanReturn += delta / (samples - 1);
                m2 += delta * (change - meanReturn);
            }
            lastMid = point.mid();
            observed = simulate ? null : point.time;
            if (simulate) wallet.step(point);
        }

        Double volatility() {
            return samples < 3 ? null : 100 * Math.sqrt(m2 / (samples - 2));
        }

        void check(long saved) { check(saved, false); }

        void check(long saved, boolean shared) {
            PaperStrategy w = wallet;
            if (id <= 0 || name == null || name.isBlank() || name.length() > 128
                    || samples <= 0 || positive < 0 || positive > samples || first <= 0
                    || first > lastObservation() || lastObservation() > saved || w.last < 0 || w.last > lastObservation()
                    || samples - 1 > (lastObservation() - first) / INTERVAL
                    || !StandaloneFlipperStrategy.fresh(lowTime, lastObservation() / 1000, 300)
                    || !StandaloneFlipperStrategy.fresh(highTime, lastObservation() / 1000, 300)
                    || !Double.isFinite(meanMargin) || !Double.isFinite(meanFlow) || meanFlow < 1
                    || !Double.isFinite(meanReturn) || !Double.isFinite(m2) || m2 < 0
                    || !Double.isFinite(lastMid) || lastMid <= 0 || lastMid > Integer.MAX_VALUE
                    || (!shared && w.initial != CAPITAL)
                    || (shared && w.initial != CAPITAL && w.held == 0 && w.cash != (long) w.requested * w.bid)
                    || w.profile != Pricing.BALANCED || !w.validState()
                    || w.cash < 0 || w.held < 0 || w.requested < 0 || w.used < 0 || w.fees < 0
                    || w.count < w.wins || w.wins < 0 || w.count > samples / 3
                    || w.held > 0 && w.requested > 0 || (long) w.requested * w.bid > w.cash
                    || Math.addExact(w.cash, (long) w.held * w.bid) != Math.addExact(w.initial, w.realized))
                throw new IllegalArgumentException("Invalid research profile");
        }
    }

    static final class Dataset {
        int version = 1, cursor;
        long saved, observations;
        final Map<Integer, Profile> profiles = new TreeMap<>();

        void check() { check(false); }

        void check(boolean shared) {
            if (version != 1 || cursor < 0 || saved <= 0 || profiles.size() > LIMIT)
                throw new IllegalArgumentException("Invalid research dataset");
            long count = 0;
            for (var entry : profiles.entrySet()) {
                Profile p = entry.getValue();
                if (p.id != entry.getKey()) throw new IllegalArgumentException("Mismatched item");
                p.check(saved, shared);
                count = Math.addExact(count, p.samples);
            }
            if (count > observations) throw new IllegalArgumentException("Missing observations");
        }

        int sample(Collection<Quote> quotes, long now) {
            return sample(quotes, now, true);
        }

        int sample(Collection<Quote> quotes, long now, boolean simulate) {
            return sample(quotes, now, simulate, null);
        }

        int sample(Collection<Quote> quotes, long now, boolean simulate, PaperBudget budget) {
            if (now < saved || now - saved < INTERVAL) return 0;
            profiles.values().removeIf(p -> now - p.lastObservation() >= RETENTION
                    && (budget == null || !PaperBudget.active(p)));
            TreeMap<Integer, Quote> candidates = new TreeMap<>();
            for (Quote q : quotes) {
                if (q.id <= 0 || q.name == null || q.name.isBlank() || q.name.length() > 128
                        || Point.fresh(q, now) == null) continue;
                Profile old = profiles.get(q.id);
                if (old == null || q.lowTime > old.lowTime && q.highTime > old.highTime)
                    candidates.put(q.id, q);
            }
            // Half the budget follows liquid positive spreads. Rotate the remainder by ID
            // independently of map order, including negative spreads to avoid selection bias.
            Set<Integer> selected = new LinkedHashSet<>();
            Comparator<Quote> best = Comparator.comparingDouble(AutoResearch::score).reversed()
                    .thenComparingInt(q -> q.id);
            PriorityQueue<Quote> top = new PriorityQueue<>(BATCH / 2, best.reversed());
            for (Quote q : candidates.values()) {
                if (margin(q.low, q.high) <= 0) continue;
                if (top.size() == BATCH / 2) {
                    if (best.compare(q, top.peek()) >= 0) continue;
                    top.remove();
                }
                top.add(q);
            }
            // Reconcile active account positions before reserving GP for fresh candidates.
            if (budget != null) {
                candidates.values().stream().filter(q -> profiles.containsKey(q.id)
                        && PaperBudget.active(profiles.get(q.id)))
                        .sorted(Comparator.comparingLong(q -> profiles.get(q.id).lastObservation()))
                        .limit(BATCH).forEach(q -> selected.add(q.id));
            }
            top.stream().sorted(best).limit(BATCH - selected.size()).forEach(q -> selected.add(q.id));
            int start = cursor;
            for (var ids : List.of(candidates.tailMap(start, false).keySet(),
                    candidates.headMap(start, true).keySet())) {
                for (int id : ids) {
                    if (selected.size() == BATCH) break;
                    if (selected.add(id)) cursor = id;
                }
            }
            for (int id : selected) {
                Quote q = candidates.get(id);
                Profile profile = profiles.computeIfAbsent(id, Profile::new);
                Point point = Point.fresh(q, now);
                if (budget == null) profile.observe(q, point, simulate);
                else budget.observe(profile, q, point);
            }
            if (profiles.size() > LIMIT) {
                List<Profile> oldest = new ArrayList<>(profiles.values());
                oldest.sort(Comparator.comparingLong(p -> p.lastObservation()));
                for (Profile p : oldest) {
                    if (profiles.size() <= LIMIT) break;
                    if (budget == null || !PaperBudget.active(p)) profiles.remove(p.id);
                }
            }
            observations = Math.addExact(observations, selected.size());
            saved = now;
            return selected.size();
        }
    }

    private static double score(Quote q) {
        return margin(q.low, q.high) * (double) Math.min(q.limit, q.analysis.liquidity)
                * (1 + q.confidence / 100.0);
    }

    static final class Snapshot {
        final String status;
        final List<Profile> ranked;
        final Map<Integer, Profile> profiles;

        Snapshot(String status, Dataset data) {
            this.status = status;
            // Each batch starts from a separate disk image. Published profiles are never edited.
            profiles = Map.copyOf(data.profiles);
            List<Profile> sorted = new ArrayList<>(data.profiles.values());
            sorted.sort(Comparator.comparingLong((Profile p) -> p.wallet.realized).reversed()
                    .thenComparing(Comparator.comparingLong((Profile p) -> p.samples).reversed())
                    .thenComparingInt(p -> p.id));
            ranked = List.copyOf(sorted);
        }

        Object[][] observationRows() {
            return profiles.values().stream()
                    .sorted(Comparator.comparingLong((Profile p) -> p.samples).reversed().thenComparingInt(p -> p.id))
                    .map(p -> new Object[] {
                            p.id, p.name, p.members ? "Members" : "F2P",
                            p.samples, p.meanMargin, p.meanFlow,
                            p.samples == 0 ? null : 100.0 * p.positive / p.samples,
                            p.volatility(), p.first, p.lastObservation()
                    }).toArray(Object[][]::new);
        }

        String describe(int item) {
            Profile p = profiles.get(item);
            if (p == null) return "No automatic samples retained for #" + item;
            return String.format(Locale.ROOT,
                    "%s #%d • %d samples • mean after-tax spread %.2f GP • mean flow %.1f/h • positive %.1f%%"
                    + " • return volatility %s • virtual net %d GP • %d closed • %d held",
                    p.name, p.id, p.samples, p.meanMargin, p.meanFlow, 100.0 * p.positive / p.samples,
                    p.volatility() == null ? "—" : String.format(Locale.ROOT, "%.3f%%", p.volatility()),
                    p.wallet.realized, p.wallet.count, p.wallet.held);
        }
    }

    private final ResearchStore store;
    private long next, started;
    volatile Snapshot snapshot = new Snapshot("Waiting for fresh public prices", new Dataset());

    AutoResearch(java.nio.file.Path directory) { this(directory, false); }

    AutoResearch(java.nio.file.Path directory, boolean accountPaper) {
        store = new ResearchStore(directory, accountPaper);
    }

    void accept(Collection<Quote> quotes, long now) {
        accept(quotes, now, true);
    }

    void accept(Collection<Quote> quotes, long now, boolean simulate) {
        accept(quotes, now, simulate, PaperBudget.Balance.UNKNOWN);
    }

    void accept(Collection<Quote> quotes, long now, boolean simulate, PaperBudget.Balance balance) {
        if (now < next && next - now <= INTERVAL) return;
        next = now + INTERVAL;
        if (started == 0) started = now;
        try {
            snapshot = store.update(quotes, now, started, simulate, balance);
        } catch (java.io.IOException | RuntimeException e) {
            snapshot = new Snapshot("Automatic research paused • " + e.getClass().getSimpleName()
                    + " • files preserved, retry next refresh", new Dataset());
        }
    }
}
