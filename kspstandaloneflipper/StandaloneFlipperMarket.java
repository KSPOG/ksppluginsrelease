package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import com.google.gson.*;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;

final class StandaloneFlipperMarket implements AutoCloseable {
    private static final Logger LOG = LoggerFactory.getLogger(StandaloneFlipperMarket.class);
    private static final String BASE = "https://prices.runescape.wiki/api/v1/osrs/";
    private final HttpClient http =
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final ScheduledExecutorService executor =
            Executors.newSingleThreadScheduledExecutor(
                    r -> {
                        Thread t = new Thread(r, "ksp-standalone-market");
                        t.setDaemon(true);
                        return t;
                    });
    private volatile Map<Integer, Quote> quotes = Collections.emptyMap();
    private volatile long updated;
    private volatile long volumeExpiry;
    private JsonObject cachedHour;
    private long cachedStamp;
    private final Map<String, Long> nextWarning = new HashMap<>();
    private String hourMode;
    private static final int HOUR = 3600, FIVE_MINUTES = 300;

    private boolean usable() {
        long now = System.currentTimeMillis();
        return updated > 0
                && now >= updated
                && now - updated <= 180000
                && now / 1000 <= volumeExpiry;
    }

    private volatile String marketStatus = "Waiting for first download";

    String status() {
        return updated > 0 && !usable() ? "Stale - " + marketStatus : marketStatus;
    }

    long ageSeconds() {
        return updated == 0 ? -1 : Math.max(0, (System.currentTimeMillis() - updated) / 1000);
    }

    private JsonArray mapping;
    private long mappingAt;

    static final class Quote {
        final int id, low, high, limit, volume, deviation;
        final MarketAnalysis analysis;
        final String name;
        final boolean members;
        final long lowTime, highTime, fastMargin, hourMargin;

        Quote(
                int id,
                String name,
                boolean members,
                int limit,
                int low,
                int high,
                int volume,
                long lowTime,
                long highTime,
                int deviation,
                long fastMargin,
                long hourMargin) {
            this(
                    id,
                    name,
                    members,
                    limit,
                    low,
                    high,
                    volume,
                    lowTime,
                    highTime,
                    deviation,
                    fastMargin,
                    hourMargin,
                    new MarketAnalysis(low, high, 0, 0, 0, 0, volume, volume, -1, -1));
        }

        Quote(
                int id,
                String name,
                boolean members,
                int limit,
                int low,
                int high,
                int volume,
                long lowTime,
                long highTime,
                int deviation,
                long fastMargin,
                long hourMargin,
                MarketAnalysis analysis) {
            this.analysis = analysis;
            this.fastMargin = fastMargin;
            this.hourMargin = hourMargin;
            this.deviation = deviation;
            this.id = id;
            this.name = name;
            this.members = members;
            this.limit = limit;
            this.low = low;
            this.high = high;
            this.volume = volume;
            this.lowTime = lowTime;
            this.highTime = highTime;
        }
    }

    void start() {
        LOG.info("Standalone Flipper | market worker started, refresh=60s");
        executor.scheduleWithFixedDelay(this::refresh, 0, 60, TimeUnit.SECONDS);
    }

    synchronized Collection<Quote> quotes() {
        return usable() ? quotes.values() : Collections.emptyList();
    }

    boolean current(Quote quote) {
        return this.quote(quote.id) == quote;
    }

    synchronized Quote quote(int id) {
        return usable() ? quotes.get(id) : null;
    }

    interface Source {
        JsonElement fetch(String path) throws Exception;
    }

    private final Source source;

    StandaloneFlipperMarket() {
        this.source = this::fetch;
    }

    StandaloneFlipperMarket(Source source) {
        this.source = source;
    }

    private JsonElement fetch(String path) throws Exception {
        synchronized (this) {
            if (executor.isShutdown()) throw new InterruptedException("Market closed");
            marketStatus = "Downloading " + path;
        }
        long started = System.nanoTime();
        HttpRequest req =
                HttpRequest.newBuilder(URI.create(BASE + path))
                        .header(
                                "User-Agent",
                                "KSP-Standalone-Flipper/"
                                        + StandaloneFlipperPlugin.VERSION
                                        + " (github.com/KSPOG/ksppluginsrelease)")
                        .timeout(Duration.ofSeconds(12))
                        .GET()
                        .build();
        HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
        LOG.info(
                "Standalone Flipper | market endpoint={} HTTP={} elapsedMs={} responseChars={}",
                path,
                res.statusCode(),
                TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started),
                res.body().length());
        if (res.statusCode() != 200)
            throw new IllegalStateException(path + " HTTP " + res.statusCode());
        return new JsonParser().parse(res.body());
    }

    private static int num(JsonObject o, String key) {
        return num(o, key, 0);
    }

    private static int num(JsonObject o, String key, int missing) {
        if (o == null) return missing;
        JsonElement value = o.get(key);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber())
            return missing;
        try {
            return value.getAsBigDecimal().intValueExact();
        } catch (ArithmeticException | NumberFormatException badNumber) {
            return missing;
        }
    }

    static long historicalMargin(JsonObject bucket) {
        if (bucket == null) return Long.MIN_VALUE;
        int low = num(bucket, "avgLowPrice"), high = num(bucket, "avgHighPrice");
        if (low <= 0 || high <= 0) return Long.MIN_VALUE;
        return StandaloneFlipperStrategy.margin(low, high);
    }

    static long completedStart(long now, int period) {
        return Math.floorDiv(now, period) * period - period;
    }

    private static long timestamp(JsonObject root) {
        JsonElement value = root.get("timestamp");
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber())
            return -1;
        try {
            return value.getAsBigDecimal().longValueExact();
        } catch (ArithmeticException | NumberFormatException bad) {
            return -1;
        }
    }

    static JsonObject bucket(JsonObject root, long now, int period) {
        long stamp = timestamp(root);
        if (stamp <= 0 || stamp > now || now - stamp > 2L * period + 180)
            throw new IllegalArgumentException(
                    "Invalid volume timestamp periodSeconds="
                            + period
                            + " received="
                            + root.get("timestamp")
                            + " expected="
                            + completedStart(now, period)
                            + " now="
                            + now
                            + " ageSeconds="
                            + (stamp > 0 ? Long.toString(now - stamp) : "unknown")
                            + " maxAgeSeconds="
                            + (2L * period + 180));
        JsonObject data = root.getAsJsonObject("data");
        if (data == null) throw new IllegalArgumentException("Missing bucket data");
        return data;
    }

    private void warn(String endpoint, Exception ex) {
        long now = System.currentTimeMillis();
        if (now >= nextWarning.getOrDefault(endpoint, 0L)) {
            LOG.warn(
                    "Standalone Flipper | endpoint={} unavailable reason={}",
                    endpoint,
                    ex.toString());
            nextWarning.put(endpoint, now + 300000);
        }
    }

    private JsonObject volume(String path, int period, long expected) throws Exception {
        JsonObject root = source.fetch(path).getAsJsonObject();
        long now = System.currentTimeMillis() / 1000;
        JsonObject data = bucket(root, now, period);
        long stamp = timestamp(root);
        if (expected > 0 && stamp != expected)
            throw new IllegalArgumentException(
                    "Wrong interval received="
                            + stamp
                            + " expected="
                            + expected
                            + " ageSeconds="
                            + (now - stamp));
        if (data.size() == 0) throw new IllegalArgumentException("Empty volume bucket");
        if (period == HOUR) {
            boolean valid = false;
            for (Map.Entry<String, JsonElement> entry : data.entrySet()) {
                if (!entry.getValue().isJsonObject()) continue;
                JsonObject v = entry.getValue().getAsJsonObject();
                if (num(v, "highPriceVolume") > 0 && num(v, "lowPriceVolume") > 0) {
                    valid = true;
                    break;
                }
            }
            if (!valid) throw new IllegalArgumentException("No two-sided hourly volumes");
            if (stamp < cachedStamp)
                throw new IllegalArgumentException(
                        "Regressed hourly timestamp received="
                                + stamp
                                + " previous="
                                + cachedStamp);
            cachedHour = data;
            cachedStamp = stamp;
        }
        return data;
    }

    private JsonObject hourly() throws Exception {
        // The CDN can lag behind the latest completed UTC interval. Never extend the age limit.
        long now = System.currentTimeMillis() / 1000;
        long expected = completedStart(now, HOUR);
        if (cachedHour != null && cachedStamp == expected) {
            hourMode = "cached 1h";
            return cachedHour;
        }
        try {
            hourMode = "1h";
            return volume("1h", HOUR, 0);
        } catch (InterruptedException stop) {
            throw stop;
        } catch (Exception failure) {
            warn("1h", failure);
        }
        now = System.currentTimeMillis() / 1000;
        expected = completedStart(now, HOUR);
        try {
            hourMode = "recovered 1h";
            return volume("1h?timestamp=" + expected, HOUR, expected);
        } catch (InterruptedException stop) {
            throw stop;
        } catch (Exception failure) {
            warn("1h retry", failure);
            long age = System.currentTimeMillis() / 1000 - cachedStamp;
            if (cachedHour == null || age < 0 || age > 2L * HOUR + 180) throw failure;
            hourMode = "cached 1h";
            return cachedHour;
        }
    }

    private JsonObject recent() throws InterruptedException {
        try {
            return volume("5m", FIVE_MINUTES, 0);
        } catch (InterruptedException stop) {
            throw stop;
        } catch (Exception failure) {
            warn("5m", failure);
            return new JsonObject();
        }
    }

    private static JsonObject row(JsonObject data, String id) {
        JsonElement value = data.get(id);
        return value != null && value.isJsonObject() ? value.getAsJsonObject() : null;
    }

    void refresh() {
        if (executor.isShutdown()) return;
        JsonObject previousHour = cachedHour;
        long previousStamp = cachedStamp;
        try {
            long now = System.currentTimeMillis();
            boolean renew = mapping == null || now < mappingAt || now - mappingAt > 21600000;
            JsonArray candidates = renew ? source.fetch("mapping").getAsJsonArray() : mapping;
            JsonObject latest = source.fetch("latest").getAsJsonObject().getAsJsonObject("data");
            JsonObject hourly = hourly();
            JsonObject recent = recent();
            Map<Integer, Quote> next = new HashMap<>();
            for (JsonElement e : candidates) {
                if (!e.isJsonObject()) continue;
                JsonObject m = e.getAsJsonObject();
                int id = num(m, "id"), limit = num(m, "limit");
                if (!m.has("name")
                        || !m.get("name").isJsonPrimitive()
                        || !m.getAsJsonPrimitive("name").isString()
                        || m.get("name").getAsString().isBlank()
                        || !m.has("members")
                        || !m.get("members").isJsonPrimitive()
                        || !m.getAsJsonPrimitive("members").isBoolean()
                        || id <= 0
                        || limit <= 0
                        || !latest.has("" + id)
                        || !hourly.has("" + id)) continue;
                JsonObject p = row(latest, "" + id), v = row(hourly, "" + id);
                if (p == null || v == null) continue;
                int low = num(p, "low"),
                        high = num(p, "high"),
                        volume = Math.min(num(v, "highPriceVolume"), num(v, "lowPriceVolume"));
                if (low <= 0 || high <= low || volume <= 0) continue;
                JsonObject shortTerm = row(recent, Integer.toString(id));
                long fast = historicalMargin(shortTerm), hourlyMargin = historicalMargin(v);
                int deviation = Integer.MAX_VALUE;
                int high5 = shortTerm == null ? 0 : num(shortTerm, "avgHighPrice");
                int low5 = shortTerm == null ? 0 : num(shortTerm, "avgLowPrice");
                int high60 = num(v, "avgHighPrice"), low60 = num(v, "avgLowPrice");
                if (shortTerm != null) {
                    if (low5 > 0 && high5 > 0 && high60 > 0 && low60 > 0) {
                        deviation =
                                Math.max(
                                        Math.max(
                                                StandaloneFlipperStrategy.deviation(low, low5),
                                                StandaloneFlipperStrategy.deviation(high, high5)),
                                        Math.max(
                                                StandaloneFlipperStrategy.deviation(low5, low60),
                                                StandaloneFlipperStrategy.deviation(
                                                        high5, high60)));
                    }
                }
                next.put(
                        id,
                        new Quote(
                                id,
                                m.get("name").getAsString(),
                                m.get("members").getAsBoolean(),
                                limit,
                                low,
                                high,
                                volume,
                                num(p, "lowTime"),
                                num(p, "highTime"),
                                deviation,
                                fast,
                                hourlyMargin,
                                new MarketAnalysis(
                                        low,
                                        high,
                                        low60,
                                        high60,
                                        low5,
                                        high5,
                                        num(v, "lowPriceVolume"),
                                        num(v, "highPriceVolume"),
                                        num(shortTerm, "lowPriceVolume", -1),
                                        num(shortTerm, "highPriceVolume", -1))));
            }
            if (next.isEmpty()) throw new IllegalStateException("Empty market snapshot");
            if (executor.isShutdown()) return;
            long expires = cachedStamp + 2L * HOUR + 180;
            if (System.currentTimeMillis() / 1000 > expires)
                throw new IllegalStateException("Hourly volume expired during refresh");
            synchronized (this) {
                if (executor.isShutdown()) return;
                if (renew) {
                    mapping = candidates;
                    mappingAt = now;
                }
                volumeExpiry = expires;
                quotes = Collections.unmodifiableMap(next);
                updated = System.currentTimeMillis();
                marketStatus = recent.size() == 0 ? "Ready - 1h only" : "Ready";
            }
            LOG.info(
                    "Standalone Flipper | volume={} stamp={} ageSeconds={} fiveMinuteRows={}",
                    hourMode,
                    cachedStamp,
                    updated / 1000 - cachedStamp,
                    recent.size());
            LOG.info(
                    "Standalone Flipper | market ready mapping={} latest={} hourly={}"
                            + " usableQuotes={} elapsedMs={}",
                    mapping.size(),
                    latest.size(),
                    hourly.size(),
                    next.size(),
                    updated - now);
        } catch (Exception ex) {
            // Never pin an unusable bucket for the rest of the hour.
            cachedHour = previousHour;
            cachedStamp = previousStamp;
            if (ex instanceof InterruptedException) Thread.currentThread().interrupt();
            else {
                synchronized (this) {
                    if (executor.isShutdown()) return;
                    marketStatus = "Download failed";
                }
                LOG.warn(
                        "Standalone Flipper | market refresh failed; retainedQuotes={}"
                                + " ageSeconds={}",
                        quotes.size(),
                        ageSeconds(),
                        ex);
            }
        }
    }

    @Override
    public synchronized void close() {
        executor.shutdownNow();
        quotes = Collections.emptyMap();
        updated = 0;
        marketStatus = "Stopped";
    }
}
