package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.io.*;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.zip.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StrategyEvaluation.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.MarketTape.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperConfig.Pricing;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperMarket.Quote;

/** Public, reproducible trials. Only a matching input digest can reuse saved results. */
final class StrategyBook {
    private static final int VERSION = 1, LIMIT = 256;
    private static final List<Pricing> PROFILES = List.of(Pricing.BALANCED, Pricing.AGGRESSIVE);
    static final StrategyBook EMPTY = new StrategyBook(Map.of(), "Waiting for fresh observations");
    final Map<Integer, Item> items;
    final String status;

    static final class Item {
        final String name;
        final boolean members;
        final long last;
        final int samples;
        final List<StrategyEvaluation> results;

        Item(Quote q, long last, int samples, List<StrategyEvaluation> results) {
            name = q.name;
            members = q.members;
            this.last = last;
            this.samples = samples;
            this.results = List.copyOf(results);
        }

        StrategyEvaluation result(Pricing profile) {
            for (var test : results) if (test.profile == profile) return test;
            return null;
        }
    }

    private StrategyBook(Map<Integer, Item> items, String status) {
        this.items = Collections.unmodifiableMap(new LinkedHashMap<>(items));
        this.status = status;
    }

    String describe(int id) {
        Item item = items.get(id);
        if (item == null) return "#" + id + " outside evaluation sample";
        StringBuilder text = new StringBuilder(item.name + " #" + id + " • " + item.samples + "/48 consecutive samples");
        for (var result : item.results) text.append('\n').append(result.describe());
        return text.toString();
    }

    private static List<Point> consecutive(List<Point> series, long now, long interval) {
        int end = series.size(), start = end;
        long expected = now / interval;
        while (start > 0 && end - start < SAMPLES) {
            Point point = series.get(start - 1);
            if (point.time > now || point.time / interval != expected--) break;
            start--;
        }
        return series.subList(start, end);
    }

    private static byte[] key(Quote q, List<Point> data) throws IOException {
        MessageDigest hash;
        try { hash = MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException e) { throw new IOException(e); }
        try (var out = new DataOutputStream(new DigestOutputStream(OutputStream.nullOutputStream(), hash))) {
            out.writeInt(VERSION);
            out.writeInt(q.id);
            out.writeUTF(q.name);
            out.writeBoolean(q.members);
            for (Point p : data) {
                out.writeLong(p.time);
                out.writeInt(p.low);
                out.writeInt(p.high);
                out.writeInt(p.flow);
                out.writeInt(p.limit);
            }
        }
        return hash.digest();
    }

    private static final class Saved {
        final byte[] key;
        final Trial[][][] trials = new Trial[PROFILES.size()][FOLDS + 1][3];
        Saved(byte[] key) { this.key = key; }
    }

    private static Map<Integer, Saved> read(Path file) throws IOException {
        if (Files.notExists(file)) return Map.of();
        if (Files.size(file) > 512000) throw new IOException("Oversized trial cache");
        Map<Integer, Saved> saved = new TreeMap<>();
        try (var raw = Files.newInputStream(file);
                var in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(raw)))) {
            if (in.readInt() != VERSION) throw new IOException("Unknown trial version");
            int size = in.readInt();
            if (size < 0 || size > LIMIT) throw new IOException("Invalid item count");
            for (int i = 0; i < size; i++) {
                int id = in.readInt();
                Saved s = new Saved(in.readNBytes(32));
                if (id <= 0 || saved.put(id, s) != null) throw new IOException("Invalid item");
                for (Trial[][] blocks : s.trials) for (Trial[] block : blocks)
                    for (int arm = 0; arm < block.length; arm++)
                        block[arm] = new Trial(in.readLong(), in.readLong(), in.readLong(), in.readInt());
            }
            if (in.read() != -1) throw new IOException("Trailing trial data");
        }
        return saved;
    }

    private static void write(Path file, Map<Integer, Saved> saved) throws IOException {
        Path tmp = file.resolveSibling("trials.tmp");
        Files.deleteIfExists(tmp);
        try {
            try (var raw = Files.newOutputStream(tmp, StandardOpenOption.CREATE_NEW);
                    var out = new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(raw)))) {
                out.writeInt(VERSION);
                out.writeInt(saved.size());
                for (var entry : saved.entrySet()) {
                    out.writeInt(entry.getKey());
                    out.write(entry.getValue().key);
                    for (Trial[][] blocks : entry.getValue().trials)
                        for (Trial[] block : blocks) for (Trial t : block) {
                            out.writeLong(t.net);
                            out.writeLong(t.drawdown);
                            out.writeLong(t.downside);
                            out.writeInt(t.closed);
                        }
                }
            }
            Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    static StrategyBook update(Path dir, Collection<Quote> quotes, Window window, long now) {
        return update(dir, quotes, window, now, HOUR);
    }

    static StrategyBook update(Path dir, Collection<Quote> quotes, Window window, long now, long interval) {
        Path file = dir.resolve("strategy-v1.bin");
        try (var channel = FileChannel.open(dir.resolve("strategy.lock"), StandardOpenOption.CREATE,
                StandardOpenOption.WRITE); var lock = channel.tryLock()) {
            if (lock == null) throw new IOException("Busy strategy cache");
            Map<Integer, Saved> old;
            boolean rebuilt = false;
            try { old = read(file); }
            catch (IOException | IllegalArgumentException bad) {
                old = Map.of();
                rebuilt = true;
            }
            Map<Integer, Saved> next = new TreeMap<>();
            Map<Integer, Item> items = new LinkedHashMap<>();
            int reused = 0, qualified = 0;
            List<Quote> ranked = new ArrayList<>();
            for (Quote q : quotes) if (Point.fresh(q, now) != null) ranked.add(q);
            ranked.sort(Comparator.comparingInt((Quote q) -> q.analysis.liquidity).reversed()
                    .thenComparingInt(q -> q.id));
            for (Quote q : ranked) {
                if (items.size() >= LIMIT) break;
                if (Thread.currentThread().isInterrupted()) return EMPTY;
                List<Point> points = consecutive(window.get(q.id), now, interval);
                if (points.isEmpty()) continue;
                List<StrategyEvaluation> results = new ArrayList<>();
                if (points.size() == SAMPLES) {
                    byte[] digest = key(q, points);
                    Saved data = old.get(q.id);
                    if (data != null && MessageDigest.isEqual(data.key, digest)) reused++;
                    else {
                        data = new Saved(digest);
                        for (int k = 0; k < PROFILES.size(); k++)
                            data.trials[k] = compare(points, PROFILES.get(k));
                    }
                    next.put(q.id, data);
                    for (int k = 0; k < PROFILES.size(); k++) {
                        var test = new StrategyEvaluation(PROFILES.get(k), data.trials[k]);
                        results.add(test);
                        if (test.selected != BASE) qualified++;
                    }
                }
                items.put(q.id, new Item(q, points.get(points.size() - 1).time, points.size(), results));
            }
            if (rebuilt || next.size() != old.size() || reused != next.size()) write(file, next);
            return new StrategyBook(items, (rebuilt ? "Rebuilt cache • " : "")
                    + items.size() + " tracked • " + next.size() + " complete • " + reused
                    + " restored • " + qualified + " validated profile settings • "
                    + java.time.Instant.ofEpochMilli(now));
        } catch (IOException | RuntimeException failure) {
            return new StrategyBook(Map.of(), "Strategy evaluation unavailable • "
                    + failure.getClass().getSimpleName() + " • baseline pricing");
        }
    }
}
