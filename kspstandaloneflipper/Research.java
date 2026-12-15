package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.time.*;
import com.google.gson.Gson;
import java.io.IOException;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperJournal.Extra;
import java.util.*;
import net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperConfig.Pricing;

/** Script-thread sampling. Published trade records are replaced, never updated in place. */
final class Research {
    static final long DAY = 86400000L;
    private long day = -1, nextSample;
    long dailyNet;
    int lossLimit;
    private final Deque<long[]> balances = new ArrayDeque<>();
    private static final Gson JSON = new Gson();
    private PaperPortfolio paper;
    private volatile AutoResearch automatic;
    private volatile PaperBudget.Balance inventory = PaperBudget.Balance.UNKNOWN;

    void inventory(long coins, int slots) {
        inventory = new PaperBudget.Balance(coins, slots, System.nanoTime());
    }

    AutoResearch.Snapshot automaticSnapshot() {
        AutoResearch service = automatic;
        return service == null ? null : service.snapshot;
    }

    // Public discovery also runs before login. This separate simulation is account scoped.
    void sampleAutomatic(Collection<StandaloneFlipperMarket.Quote> quotes, boolean members,
            Set<Integer> excluded, long now) {
        AutoResearch service = automatic;
        if (service == null) return;
        var eligible = new ArrayList<StandaloneFlipperMarket.Quote>();
        for (var q : quotes) {
            if (q.members && !members || excluded.contains(q.id) || MarketTape.Point.fresh(q, now) == null)
                continue;
            eligible.add(q);
        }
        service.accept(eligible, now, true, inventory.fresh(System.nanoTime()));
    }
    private String savedPaper, savedCapital;
    private StandaloneFlipperJournal storage;
    ResearchSettings settings;
    private String paperStatus = "Stopped", capitalStatus = "";
    private boolean capitalDamaged;
    Concentration caps = Concentration.OFF;

    synchronized void restore(StandaloneFlipperJournal journal) {
        inventory = PaperBudget.Balance.UNKNOWN;
        storage = journal;
        automatic = new AutoResearch(journal.automaticPaperDirectory(), true);
        lossLimit = journal.dailyLimit();
        day = -1;
        dailyNet = nextSample = 0;
        balances.clear();
        paper = null;
        savedPaper = savedCapital = null;
        paperStatus = "Stopped";
        capitalStatus = "";
        capitalDamaged = false;
        try {
            caps = readCaps(storage);
        } catch (IOException | RuntimeException e) {
            caps = null;
        }
        try {
            String raw = journal.extra(Extra.PAPER);
            if (raw != null) {
                PaperPortfolio saved = JSON.fromJson(raw, PaperPortfolio.class);
                saved.checkSaved();
                paper = saved;
                savedPaper = raw;
                paperStatus = saved.running ? "Running • restored, awaiting new observations"
                        : "Stopped • use Resume paper";
            }
        } catch (IOException | RuntimeException e) {
            paperStatus = "Invalid paper snapshot • start a new experiment to replace it";
        }
        settings = new ResearchSettings(journal, paper == null ? new int[]{558} : paper.ids);
        try {
            String raw = journal.extra(Extra.CAPITAL);
            if (raw == null) return;
            long[][] rows = JSON.fromJson(raw, long[][].class);
            if (rows.length > 1440) throw new IOException("Oversized history");
            long prev = 0;
            for (long[] row : rows) {
                if (row.length != 4 || row[0] <= prev || row[1] < 0 || row[2] < -1
                        || row[3] < 0 || row[3] > row[1] || row[1] - row[3] > Integer.MAX_VALUE
                        || row[0] > Long.MAX_VALUE - 60000) throw new IOException("Invalid history");
                prev = row[0];
            }
            balances.addAll(Arrays.asList(rows));
            savedCapital = raw;
            nextSample = prev + 60000;
        } catch (IOException | RuntimeException e) {
            capitalDamaged = true;
            capitalStatus = "Invalid capital history • file preserved, memory only";
        }
    }

    static Concentration readCaps(StandaloneFlipperJournal storage) throws IOException {
        String raw = storage.extra(Extra.CAPS);
        if (raw == null) return Concentration.OFF;
        int[] settings = JSON.fromJson(raw, int[].class);
        if (settings.length != 2 || !JSON.toJson(settings).equals(raw))
            throw new IOException("Invalid caps");
        return new Concentration(settings[0], settings[1]);
    }

    // Recheck after the intent write. A changed limit requires a fresh decision.
    boolean verifyEntry() {
        if (settings != null && settings.savingRisk()) return false;
        if (storage == null || storage.dailyLimit() != lossLimit) lossLimit = -1;
        return verifyCaps() && !paused();
    }

    boolean verifyCaps() {
        if (caps == null) return false;
        try {
            Concentration saved = readCaps(storage);
            if (saved.item == caps.item && saved.group == caps.group) return true;
        } catch (IOException | RuntimeException e) {
            // Preserve the damaged file until the operator explicitly applies settings.
        }
        caps = null;
        return false;
    }

    void apply(Concentration value) {
        try {
            storage.extra(Extra.CAPS, JSON.toJson(new int[]{value.item, value.group}));
            caps = value;
            verifyCaps();
        } catch (IOException | RuntimeException e) {
            caps = null;
        }
    }

    String capStatus() {
        return caps == null ? "Concentration settings unavailable. New buys and funding paused." : caps.toString();
    }

    void refresh(Collection<Trade> trades, long now, boolean changed) {
        if (!changed && day == now / DAY) return;
        day = now / DAY;
        dailyNet = trades.stream().filter(t -> t.phase == Trade.Phase.COMPLETE && t.updated / DAY == day)
                .mapToLong(Trade::net).sum();
    }

    boolean paused() {
        return settings != null && settings.savingRisk() || caps == null || lossLimit < 0 || lossLimit > 0 && dailyNet <= -(long) lossLimit;
    }

    String limitStatus() {
        if (settings != null && settings.savingRisk()) return "Saving account limits • bids and funding paused";
        if (caps == null) return capStatus();
        if (lossLimit < 0) return "Loss limit changed or unreadable. Bids and funding paused. Reapply or restart.";
        return "UTC net " + dailyNet + " GP / daily loss limit " + (lossLimit == 0 ? "off" : lossLimit)
                + (paused() ? " • new bids and funding paused" : "");
    }

    void sample(long now, long coins, long bank, long exposure) {
        if (!balances.isEmpty() && now <= balances.getLast()[0]) return;
        if (now < nextSample && (bank < 0 || balances.isEmpty() || balances.getLast()[2] == bank)) return;
        nextSample = now + 60000;
        balances.add(new long[]{now, coins + exposure, bank, exposure});
        if (balances.size() > 1440) balances.removeFirst();
        if (storage != null && !capitalDamaged) {
            try {
                String data = JSON.toJson(balances);
                storage.checkpoint(Extra.CAPITAL, savedCapital, data, false);
                savedCapital = data;
                capitalStatus = "";
            } catch (IOException | RuntimeException e) {
                capitalStatus = "Capital save failed • retry on next sample";
            }
        }
    }

    static PaperStrategy[] strategies(int capital) {
        return Arrays.stream(Pricing.values()).map(p -> new PaperStrategy(p, capital))
                .toArray(PaperStrategy[]::new);
    }

    void startPaper(int item, int capital) { startPaper(new int[]{item}, capital); }

    synchronized void startPaper(int[] items, int capital) {
        paper = new PaperPortfolio(items, capital);
        paperStatus = "Running • waiting for fresh two-sided observations";
        savePaper(true);
    }

    synchronized void resumePaper() {
        if (paper == null) return;
        paper.running = true;
        paperStatus = "Running • resumed, awaiting new observations";
        savePaper(false);
    }

    private void savePaper(boolean replace) {
        if (storage == null) return;
        try {
            paper.checkSaved();
            String data = JSON.toJson(paper);
            storage.checkpoint(Extra.PAPER, savedPaper, data, replace);
            savedPaper = data;
        } catch (IOException | RuntimeException e) {
            paper.running = false;
            paperStatus = "Paper save failed • paused • reload saved state before resuming";
        }
    }

    synchronized void stopPaper() {
        if (paper == null || !paper.running) return;
        paper.running = false;
        paperStatus = "Stopped";
        savePaper(false);
    }

    // Only the feed worker advances the simulation. UI commands use the same monitor.
    synchronized void tickPaper(Map<Integer, StandaloneFlipperMarket.Quote> quotes,
            boolean members, long now) {
        if (paper == null || !paper.running) return;
        boolean changed = false;
        for (int i = 0; i < paper.ids.length; i++)
            changed |= paper.observe(i, quotes.get(paper.ids[i]), members, now);
        if (!changed) return;
        paper.mark();
        paperStatus = "Running • last observation " + Instant.ofEpochMilli(now);
        savePaper(false);
    }

    synchronized String paperStatus() { return paper == null ? "No saved experiment" : paperStatus; }

    synchronized Object[][] paperPerformanceRows() {
        return paper == null ? new Object[0][] : paper.performanceRows();
    }

    synchronized String paper() {
        return "Paper " + paperStatus + (paper == null ? "" : "\n" + paper.summary());
    }

    static String category(Trade t) {
        return category(t.name);
    }

    static String category(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        if (n.endsWith(" rune") || n.endsWith(" runes")) return "Runes";
        if (n.endsWith(" ore") || n.endsWith(" bar") || n.equals("coal")) return "Metals";
        if (n.endsWith(" logs") || n.endsWith(" plank")) return "Wood";
        if (n.endsWith(" arrow") || n.contains(" bolts") || n.endsWith(" dart")) return "Ammunition";
        if (n.contains("potion") || n.contains(" brew(")) return "Potions";
        return "Other";
    }

    static final class Report {
        final StringBuilder text = new StringBuilder();
        private final Map<List<Long>, Series> series = new IdentityHashMap<>();

        static final class Series {
            final long[] points;
            final int[] indices;
            final long min, max;

            Series(List<Long> data) {
                points = data.stream().mapToLong(Long::longValue).toArray();
                indices = ProfitDashboard.chartIndices(points, 768);
                min = Arrays.stream(points).min().orElse(0);
                max = Arrays.stream(points).max().orElse(0);
            }
        }

        Series chart(List<Long> data) {
            return series.computeIfAbsent(data, Series::new);
        }
        final long[][] heat = new long[7][24];
        final int[][] observations = new int[7][24];
        final List<Long> drops = new ArrayList<>(), errors = new ArrayList<>(), utilization = new ArrayList<>();
        final List<Long> managed = new ArrayList<>(), bank = new ArrayList<>();

        void line(String s) { text.append(s).append('\n'); }

        void settlements(List<Trade> trades, int id) {
            Map<LocalDate, Long> calendar = new TreeMap<>(Comparator.reverseOrder());
            Map<String, Long> leaders = new HashMap<>();
            Map<String, LongSummaryStatistics> profiles = new TreeMap<>();
            long net = 0, peak = 0, buySeconds = 0, buyCount = 0, predicted = 0, actual = 0;
            long timeSum = 0, expectedTime = 0;
            Trade[] closed = trades.stream().filter(t -> t.phase == Trade.Phase.COMPLETE)
                    .sorted(Ranking.SETTLEMENT_ORDER).toArray(Trade[]::new);
            for (Trade t : closed) {
                LocalDateTime stamp = LocalDateTime.ofInstant(Instant.ofEpochMilli(t.updated), ZoneOffset.UTC);
                int d = stamp.getDayOfWeek().getValue() - 1, h = stamp.getHour();
                heat[d][h] += t.net();
                observations[d][h]++;
                net += t.net();
                peak = Math.max(peak, net);
                drops.add(peak - net);
                calendar.merge(stamp.toLocalDate(), t.net(), Long::sum);
                leaders.merge(t.name + " #" + t.item, t.net(), Long::sum);
                profiles.computeIfAbsent(t.entryProfile == null ? "Unknown" : t.entryProfile,
                        k -> new LongSummaryStatistics()).accept(t.net());
                if (t.estimatedNet > 0 && t.estimatedMinutes > 0) {
                    errors.add(t.net() - t.estimatedNet);
                    if (t.item == id) {
                        predicted += t.estimatedNet;
                        actual += t.net();
                        timeSum += Math.max(1, (t.updated - t.created + 59999) / 60000);
                        expectedTime += t.estimatedMinutes;
                    }
                }
                if (t.item == id && t.buySettledAt > t.created && t.buySettledAt <= t.updated && !t.recovered) {
                    buySeconds += (t.buySettledAt - t.created) / 1000;
                    buyCount++;
                }
            }
            line("SETTLED ONLY   " + closed.length + " flips   net " + net + " GP   worst drop "
                    + Collections.max(drops.isEmpty() ? List.of(0L) : drops));
            line("Item #" + id + "  buy-to-collection estimate: " + (buyCount < 3 ? "insufficient history"
                    : buySeconds / buyCount + " s mean over " + buyCount + " buys"));
            line(expectedTime == 0 ? "No matched item forecasts" : "Item forecast vs realized GP: "
                    + predicted + " / " + actual + "   predicted vs actual minutes: " + expectedTime + " / " + timeSum);
            profiles.forEach((key, s) -> line(key + "   " + s.getCount() + " flips   " + s.getSum()
                    + " GP   mean " + Math.round(s.getAverage()) + " GP"));
            line("\nLEADERS BY REALIZED GP");
            leaders.entrySet().stream().sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                    .limit(20).forEach(e -> line(e.getKey() + "   " + e.getValue()));
            line("\nPROFIT CALENDAR   UTC   most recent 90 settlement days");
            calendar.entrySet().stream().limit(90).forEach(e -> line(e.getKey() + "   " + e.getValue()));
        }
    }

    static final class Input {
        final long now;
        final List<Trade> trades;
        final List<long[]> balances;
        final String diagnostics;
        final Set<Integer> ids;
        final String portfolio;
        final StandaloneFlipperJournal journal;
        final MarketTape tape;
        final AutoResearch.Snapshot automatic;
        final StrategyBook strategies;

        Input(Research r, long now, Collection<Trade> trades, SlotBook book,
                StandaloneFlipperScript.View v, StandaloneFlipperMarket feed,
                StandaloneFlipperJournal journal, String diagnostics) {
            this.now = now;
            this.trades = List.copyOf(trades);
            this.balances = List.copyOf(r.balances);
            this.diagnostics = diagnostics + "\n" + feed.metrics() + "\n" + r.limitStatus() + "\n" + r.capStatus() + "\n" + r.capitalStatus + "\n" + r.paper();
            this.journal = journal;
            tape = feed.tape;
            automatic = feed.automated.snapshot;
            strategies = tape.strategies;
            ids = book.items;
            StringBuilder rows = new StringBuilder();
            Map<String, Long> categories = new TreeMap<>();
            double concentration = 0;
            for (Trade t : book.open) {
                long reserved = SlotBook.exposure(t);
                long charged = SlotBook.atRisk(t);
                categories.merge(category(t), charged, Long::sum);
                if (book.riskExposure > 0) concentration += Math.pow(charged / (double) book.riskExposure, 2);
                rows.append(t.name).append(" #").append(t.item).append("   ").append(t.phase)
                        .append("   reserved ").append(reserved).append(" GP   risk exposure ").append(charged).append(" GP");
                var point = MarketTape.Point.fresh(feed.quote(t.item), now);
                int held = v.inventory.getOrDefault(t.item, 0);
                if (t.phase == Trade.Phase.HELD && t.bankUnits == 0 && held == t.outstanding() && held > 0
                        && point != null && !AutomaticReview.matching(t, v)) {
                    long value = held * (point.low - StandaloneFlipperStrategy.tax(point.low));
                    rows.append("   cost ").append(t.invested()).append("   net mark ").append(value)
                            .append("   unrealized ").append(value - t.invested());
                } else rows.append("   mark unavailable");
                if (t.phase == Trade.Phase.REVIEW) {
                    rows.append("\n  Preview only: ").append(t.reason)
                            .append("   matching GE ").append(AutomaticReview.matching(t, v))
                            .append("   inventory ").append(held).append("   bank ")
                            .append(v.freshBank ? v.bankItems.getOrDefault(t.item, 0L).toString() : "unverified")
                            .append("   ").append(t.diagnostic());
                }
                rows.append('\n');
            }
            portfolio = "Reserved " + book.reserved + " GP   unresolved " + book.unresolved
                    + "   effective positions " + (concentration == 0 ? "0"
                    : String.format(Locale.ROOT, "%.2f", 1 / concentration))
                    + "\nCategory GP (name estimates) " + categories + "\n" + rows;
        }

        Report build(int id, int capital) throws InterruptedException {
            return build(new int[]{id}, capital);
        }

        Report build(int[] items, int capital) throws InterruptedException {
            PaperPortfolio backtest = new PaperPortfolio(items, capital);
            int id = items[0];
            Report result = new Report();
            result.line("Snapshot " + Instant.ofEpochMilli(now) + "   " + diagnostics);
            result.line(journal.inspectCopies(now));
            result.line("PUBLIC RESEARCH • " + automatic.status);
            for (int item : items) result.line(automatic.describe(item));
            result.line("WALK-FORWARD • virtual scores in GP • " + strategies.status);
            for (int item : items) result.line(strategies.describe(item));
            result.line("\nPORTFOLIO   " + portfolio);
            Set<Integer> wanted = new TreeSet<>(ids);
            for (int item : items) wanted.add(item);
            MarketTape.Window window = tape.read(wanted, now);
            for (int a : ids) for (int b : ids) if (a < b) {
                Double corr = MarketTape.correlation(window.get(a), window.get(b));
                result.line(a + " / " + b + "   return correlation " + (corr == null ? "insufficient history"
                        : String.format(Locale.ROOT, "%.2f%s", corr, corr >= .8 ? "   concentrated risk" : "")));
            }
            Map<Integer, FillEvidence> evidence = new LinkedHashMap<>();
            for (int item : items) evidence.put(item, new FillEvidence());
            for (Trade trade : trades) {
                FillEvidence sample = evidence.get(trade.item);
                if (sample != null) sample.add(trade);
            }
            boolean sufficient = true;
            for (int item : items) {
                result.line("\nMARKET   item #" + item + "   unreadable hours " + window.damaged);
                result.line(evidence.get(item).describe());
                for (int h : new int[]{24, 168, 720})
                    result.line(MarketTape.summary(window.get(item), h, now));
                if (window.get(item).size() < 3) sufficient = false;
            }
            result.line("\nHOURLY PORTFOLIO BACKTEST   equal starting allocations • estimates only");
            if (!sufficient) result.line("Insufficient observations • need three per item");
            else {
                backtest.replay(window);
                result.line(backtest.summary());
            }
            result.line("");
            result.settlements(trades, id);
            result.line("\nACCOUNT BALANCES   UTC / managed GP / verified bank GP / exposure GP");
            for (long[] row : balances) {
                result.managed.add(row[1]);
                if (row[2] >= 0) result.bank.add(row[2]);
                result.utilization.add(row[1] == 0 ? 0L : Math.round(100.0 * row[3] / row[1]));
                result.line(Instant.ofEpochMilli(row[0]) + "   " + row[1] + "   "
                        + (row[2] < 0 ? "—" : row[2]) + "   " + row[3]);
            }
            // Prepare line geometry off the EDT, once per immutable snapshot.
            for (var data : List.of(result.drops, result.errors, result.utilization, result.managed, result.bank))
                result.chart(data);
            return result;
        }
    }
}
