package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** Public observations only. Never used as live quotes or transaction evidence. */
final class MarketTape {
    static final long HOUR = 3600000L;
    static final class Point {
        final long time;
        final int low, high, flow, limit;
        Point(long time, int low, int high, int flow, int limit) {
            this.time = time;
            this.low = low;
            this.high = high;
            this.flow = flow;
            this.limit = limit;
        }

        static Point fresh(StandaloneFlipperMarket.Quote q, long now) {
            if (q == null || q.analysis.fiveMinuteOnly || q.analysis.liquidity <= 0
                    || q.limit <= 0 || q.low <= 0 || q.high <= q.low
                    || !StandaloneFlipperStrategy.fresh(q.lowTime, now / 1000, 300)
                    || !StandaloneFlipperStrategy.fresh(q.highTime, now / 1000, 300)) return null;
            return new Point(now, q.low, q.high, q.analysis.liquidity, q.limit);
        }

        double mid() { return (low + (double) high) / 2; }
    }

    private final Path dir;
    AutoResearch automated() {
        return new AutoResearch(dir.resolve("auto-v1"));
    }

    RiskModel risk(Collection<StandaloneFlipperMarket.Quote> quotes, long now, boolean degraded) {
        return RiskStore.update(dir, quotes, now, degraded);
    }

    static final long MAX_ARCHIVE = 96L * 1024 * 1024;
    volatile String resources = "Awaiting archive inventory";
    private long written = -1;

    // Operate only on owned numeric hourly samples. Leave strategy, risk, account and user files alone.
    void retain(long hour) throws IOException {
        TreeMap<Long, Path> samples = new TreeMap<>();
        long bytes = 0;
        try (DirectoryStream<Path> files = Files.newDirectoryStream(dir, "*.gz")) {
            for (Path path : files) {
                String name = path.getFileName().toString();
                if (!name.matches("(0|[1-9][0-9]{0,11})[.]gz")
                        || !Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) continue;
                long stamp = Long.parseLong(name.substring(0, name.length() - 3));
                if (stamp < hour - 720) {
                    Files.deleteIfExists(path);
                } else if (stamp <= hour) {
                    samples.put(stamp, path);
                    bytes += Files.size(path);
                }
            }
        }
        while (bytes > MAX_ARCHIVE && samples.size() > 1) {
            Path oldest = samples.pollFirstEntry().getValue();
            bytes -= Files.size(oldest);
            Files.deleteIfExists(oldest);
        }
        resources = samples.size() + " hourly files • " + ((bytes + 1023) / 1024) + " KiB / 96 MiB";
    }
    volatile PortfolioHistory portfolio = PortfolioHistory.EMPTY;
    volatile StrategyBook strategies = StrategyBook.EMPTY;

    private void index(Collection<StandaloneFlipperMarket.Quote> quotes, long now) {
        Set<Integer> ids = new HashSet<>();
        quotes.stream().sorted(Comparator.comparingInt((StandaloneFlipperMarket.Quote q) ->
                q.analysis.liquidity).reversed().thenComparingInt(q -> q.id))
                .limit(4096).forEach(q -> ids.add(q.id));
        try {
            Window window = read(ids, now, PortfolioHistory.HOURS);
            portfolio = new PortfolioHistory(window, now);
            strategies = StrategyBook.update(dir, quotes, window, now);
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        }
    }
    volatile String status = "Waiting for hourly sample";

    MarketTape(Path dir) { this.dir = dir; }

    void record(Collection<StandaloneFlipperMarket.Quote> quotes, long now) {
        long hour = now / HOUR;
        if (written == hour) return;
        try {
            Files.createDirectories(dir);
            Path file = dir.resolve(hour + ".gz");
            if (!Files.exists(file)) {
                Path temp = Files.createTempFile(dir, "hour", ".tmp");
                try {
                    int count = 0;
                    try (DataOutputStream out = new DataOutputStream(
                            new BufferedOutputStream(new GZIPOutputStream(Files.newOutputStream(temp))))) {
                        out.writeLong(now);
                        for (var q : quotes) {
                            Point p = Point.fresh(q, now);
                            if (p == null) continue;
                            out.writeInt(q.id);
                            out.writeInt(p.low);
                            out.writeInt(p.high);
                            out.writeInt(p.flow);
                            out.writeInt(p.limit);
                            if (++count > 50000) throw new IOException("Hourly sample too large");
                        }
                        out.writeInt(0);
                    }
                    if (count == 0) return;
                    Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE);
                } finally {
                    Files.deleteIfExists(temp);
                }
            }
            retain(hour);
            index(quotes, now);
            written = hour;
            status = "Hourly archive current";
        } catch (IOException | RuntimeException e) {
            status = "Archive unavailable: " + e.getClass().getSimpleName();
        }
    }

    static final class Window {
        final Map<Integer, List<Point>> series = new TreeMap<>();
        int damaged;
        List<Point> get(int id) { return series.getOrDefault(id, List.of()); }
    }

    Window read(Set<Integer> ids, long now) throws InterruptedException {
        return read(ids, now, 720);
    }

    private Window read(Set<Integer> ids, long now, int hours) throws InterruptedException {
        Window result = new Window();
        for (long h = now / HOUR - hours; h <= now / HOUR; h++) {
            if (Thread.interrupted()) throw new InterruptedException();
            Path file = dir.resolve(h + ".gz");
            if (Files.notExists(file)) continue;
            Map<Integer, Point> batch = new HashMap<>();
            try (InputStream source = Files.newInputStream(file);
                    DataInputStream in = new DataInputStream(
                            new BufferedInputStream(new GZIPInputStream(source)))) {
                long time = in.readLong();
                if (time / HOUR != h || time > now) throw new IOException("Timestamp mismatch");
                int count = 0;
                for (int id; (id = in.readInt()) != 0;) {
                    int low = in.readInt(), high = in.readInt(), flow = in.readInt(), limit = in.readInt();
                    if (++count > 50000 || id < 0 || low <= 0 || high <= low || flow <= 0 || limit <= 0)
                        throw new IOException("Invalid observation");
                    if (ids.contains(id) && time > now - 720 * HOUR
                            && batch.put(id, new Point(time, low, high, flow, limit)) != null)
                        throw new IOException("Duplicate item");
                }
                if (in.read() != -1) throw new IOException("Trailing data");
                batch.forEach((id, p) -> result.series.computeIfAbsent(id, k -> new ArrayList<>()).add(p));
            } catch (IOException e) {
                result.damaged++;
            }
        }
        return result;
    }

    static String summary(List<Point> points, int hours, long now) {
        DoubleSummaryStatistics prices = new DoubleSummaryStatistics();
        IntSummaryStatistics spreads = new IntSummaryStatistics();
        Point latest = null;
        for (Point p : points) {
            if (p.time <= now - hours * HOUR || p.time > now) continue;
            prices.accept(p.mid());
            spreads.accept(p.high - p.low);
            latest = p;
        }
        int n = (int) prices.getCount();
        String label = hours + "h  " + n + " samples";
        if (n < 3) return label + "  insufficient evidence";
        double prior = (prices.getSum() - latest.mid()) / (n - 1);
        double move = 100 * (latest.mid() / prior - 1);
        return String.format(Locale.ROOT, "%s  mean %.2f GP  spread %.2f  latest vs prior mean %+.1f%%  %s",
                label, prices.getAverage(), spreads.getAverage(), move,
                now - latest.time > 2 * HOUR ? "STALE" : Math.abs(move) >= 15 ? "ANOMALY" : "");
    }

    // Hour-aligned returns only. A gap never becomes a zero return.
    static Double correlation(List<Point> a, List<Point> b) {
        Map<Long, Double> x = returns(a), y = returns(b);
        int n = 0;
        double sx = 0, sy = 0, xx = 0, yy = 0, xy = 0;
        for (long h : x.keySet()) {
            if (!y.containsKey(h)) continue;
            double u = x.get(h), v = y.get(h);
            n++;
            sx += u; sy += v; xx += u * u; yy += v * v; xy += u * v;
        }
        double vx = n * xx - sx * sx, vy = n * yy - sy * sy;
        if (n < 12 || vx <= 1e-12 || vy <= 1e-12) return null;
        return Math.max(-1, Math.min(1, (n * xy - sx * sy) / Math.sqrt(vx * vy)));
    }

    private static Map<Long, Double> returns(List<Point> series) {
        Map<Long, Double> result = new HashMap<>();
        Point prev = null;
        for (Point p : series) {
            if (prev != null && prev.time / HOUR + 1 == p.time / HOUR)
                result.put(p.time / HOUR, p.mid() / prev.mid() - 1);
            prev = p;
        }
        return result;
    }
}
