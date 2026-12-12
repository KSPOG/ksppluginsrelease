package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.time.*;
import java.util.*;
import net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperConfig.Pricing;

/** Script-thread sampling. Published trade records are replaced, never updated in place. */
final class Research {
    static final long DAY = 86400000L;
    private long day = -1, nextSample;
    long dailyNet;
    int lossLimit;
    private final Deque<long[]> balances = new ArrayDeque<>();
    private PaperStrategy[] wallets;
    private int paperItem;
    private long paperTime;
    private String paperStatus = "Stopped";

    void refresh(Collection<Trade> trades, long now, boolean changed) {
        if (!changed && day == now / DAY) return;
        day = now / DAY;
        dailyNet = trades.stream().filter(t -> t.phase == Trade.Phase.COMPLETE && t.updated / DAY == day)
                .mapToLong(Trade::net).sum();
    }

    boolean paused() {
        return lossLimit < 0 || lossLimit > 0 && dailyNet <= -(long) lossLimit;
    }

    String limitStatus() {
        if (lossLimit < 0) return "Unreadable loss limit. New bids and funding paused.";
        return "UTC net " + dailyNet + " GP / daily loss limit " + (lossLimit == 0 ? "off" : lossLimit)
                + (paused() ? " • new bids and funding paused" : "");
    }

    void sample(long now, long coins, long bank, long exposure) {
        if (now < nextSample && (bank < 0 || balances.isEmpty() || balances.getLast()[2] == bank)) return;
        nextSample = now + 60000;
        balances.add(new long[]{now, coins + exposure, bank, exposure});
        if (balances.size() > 1440) balances.removeFirst();
    }

    static PaperStrategy[] strategies(int capital) {
        return Arrays.stream(Pricing.values()).map(p -> new PaperStrategy(p, capital))
                .toArray(PaperStrategy[]::new);
    }

    void startPaper(int item, int capital) {
        paperItem = item;
        wallets = strategies(capital);
        paperTime = 0;
        paperStatus = "Waiting for a fresh observation";
    }

    void stopPaper() {
        paperItem = 0;
        paperStatus = "Stopped";
    }

    void tickPaper(StandaloneFlipperMarket feed, boolean execute, boolean members, long now) {
        if (paperItem == 0) return;
        if (execute) { stopPaper(); return; }
        var q = feed.quote(paperItem);
        var point = MarketTape.Point.fresh(q, now);
        if (point == null || q.members && !members) {
            paperStatus = "Waiting for eligible two-sided data";
            return;
        }
        long stamp = Math.min(q.lowTime, q.highTime);
        if (stamp <= paperTime) return;
        paperTime = stamp;
        for (PaperStrategy wallet : wallets) wallet.step(point);
        paperStatus = "Last observation " + Instant.ofEpochMilli(now);
    }

    String paper() {
        return "Paper " + (paperItem > 0 ? paperItem + " " : "") + paperStatus
                + (wallets == null ? "" : "\n" + String.join("\n",
                    Arrays.stream(wallets).map(Object::toString).toArray(String[]::new)));
    }

    static String category(Trade t) {
        String n = t.name.toLowerCase(Locale.ROOT);
        if (n.endsWith(" rune") || n.endsWith(" runes")) return "Runes";
        if (n.endsWith(" ore") || n.endsWith(" bar") || n.equals("coal")) return "Metals";
        if (n.endsWith(" logs") || n.endsWith(" plank")) return "Wood";
        if (n.endsWith(" arrow") || n.contains(" bolts") || n.endsWith(" dart")) return "Ammunition";
        if (n.contains("potion") || n.contains(" brew(")) return "Potions";
        return "Other";
    }

    static final class Report {
        final StringBuilder text = new StringBuilder();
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
                if (t.item == id && t.buySettledAt > t.created) {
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

        Input(Research r, long now, Collection<Trade> trades, SlotBook book,
                StandaloneFlipperScript.View v, StandaloneFlipperMarket feed,
                StandaloneFlipperJournal journal, String diagnostics) {
            this.now = now;
            this.trades = List.copyOf(trades);
            this.balances = List.copyOf(r.balances);
            this.diagnostics = diagnostics + "\n" + feed.metrics() + "\n" + r.limitStatus() + "\n" + r.paper();
            this.journal = journal;
            tape = feed.tape;
            ids = book.items;
            StringBuilder rows = new StringBuilder();
            Map<String, Long> categories = new TreeMap<>();
            double concentration = 0;
            for (Trade t : book.open) {
                long reserved = SlotBook.exposure(t);
                categories.merge(category(t), reserved, Long::sum);
                if (book.reserved > 0) concentration += Math.pow(reserved / (double) book.reserved, 2);
                rows.append(t.name).append(" #").append(t.item).append("   ").append(t.phase)
                        .append("   reserved ").append(reserved).append(" GP");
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
            Report result = new Report();
            result.line("Snapshot " + Instant.ofEpochMilli(now) + "   " + diagnostics);
            result.line(journal.inspectCopies(now));
            result.line("\nPORTFOLIO   " + portfolio);
            Set<Integer> wanted = new TreeSet<>(ids);
            wanted.add(id);
            MarketTape.Window window = tape.read(wanted, now);
            for (int a : ids) for (int b : ids) if (a < b) {
                Double corr = MarketTape.correlation(window.get(a), window.get(b));
                result.line(a + " / " + b + "   return correlation " + (corr == null ? "insufficient history"
                        : String.format(Locale.ROOT, "%.2f%s", corr, corr >= .8 ? "   concentrated risk" : "")));
            }
            result.line("\nMARKET   item #" + id + "   unreadable hours " + window.damaged);
            for (int h : new int[]{24, 168, 720}) result.line(MarketTape.summary(window.get(id), h, now));
            result.line("\nHOURLY BACKTEST   virtual starting GP " + capital + "   estimates only");
            if (window.get(id).size() < 3) result.line("Insufficient observations");
            else for (PaperStrategy p : strategies(capital)) {
                for (var point : window.get(id)) p.step(point);
                result.line(p.toString());
            }
            result.line("");
            result.settlements(trades, id);
            result.line("\nSESSION BALANCES   UTC / managed GP / verified bank GP / exposure GP");
            for (long[] row : balances) {
                result.managed.add(row[1]);
                if (row[2] >= 0) result.bank.add(row[2]);
                result.utilization.add(row[1] == 0 ? 0L : Math.round(100.0 * row[3] / row[1]));
                result.line(Instant.ofEpochMilli(row[0]) + "   " + row[1] + "   "
                        + (row[2] < 0 ? "—" : row[2]) + "   " + row[3]);
            }
            return result;
        }
    }
}
