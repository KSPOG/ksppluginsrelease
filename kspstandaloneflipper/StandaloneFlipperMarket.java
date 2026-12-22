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
    private HttpClient http;
    final FeedHealth health = new FeedHealth();
    private ScheduledFuture<?> polling;
    private boolean tickWarning;
    private final ScheduledExecutorService executor =
            Executors.newScheduledThreadPool(2,
                    r -> {
                        Thread t = new Thread(r, "ksp-standalone-market");
                        t.setDaemon(true);
                        t.setContextClassLoader(ClassLoader.getSystemClassLoader());
                        return t;
                    });
    private volatile Map<Integer, Quote> quotes = Collections.emptyMap();
    final MarketTape tape;
    final AutoResearch automated;
    private final Object paperLock = new Object();
    java.util.function.BooleanSupplier paperEnabled = () -> true;
    private Research experiment;
    private boolean allowPaperMembers;
    private Set<Integer> paperExclusions = Set.of();

    // Keep the last verified account and membership during Smart Logout. Never hold
    // the live quote monitor while checkpointing the account's virtual portfolio.
    void bindPaper(Research account, boolean members) {
        bindPaper(account, members, Set.of());
    }

    void bindPaper(Research account, boolean members, Set<Integer> excluded) {
        synchronized (paperLock) {
            if (experiment == account && allowPaperMembers == members && paperExclusions.equals(excluded)) return;
            experiment = executor.isShutdown() ? null : account;
            allowPaperMembers = members;
            paperExclusions = Set.copyOf(excluded);
            if (experiment == null) return;
        }
        // Login may finish after the first refresh. Consume the published snapshot
        // on the feed pool without waiting for another HTTP cycle or blocking the script.
        synchronized (this) {
            if (executor.isShutdown() || !usable() || fiveMinuteSnapshot) return;
            Map<Integer, Quote> batch = quotes;
            long time = updated;
            executor.execute(() -> {
                synchronized (paperLock) {
                    if (experiment == account && !executor.isShutdown() && batch == quotes && paperEnabled.getAsBoolean())
                        account.sampleAutomatic(batch.values(), allowPaperMembers, paperExclusions, time);
                }
            });
        }
    }

    private void samplePaper(Map<Integer, Quote> batch, long now) {
        synchronized (paperLock) {
            if (experiment == null || executor.isShutdown()) return;
            try {
                if (paperEnabled.getAsBoolean()) experiment.sampleAutomatic(batch.values(), allowPaperMembers, paperExclusions, now);
            } catch (RuntimeException failure) {
                LOG.warn("Standalone Flipper | automatic paper observation failed", failure);
            }
            try {
                experiment.tickPaper(batch, allowPaperMembers, now);
            } catch (RuntimeException failure) {
                LOG.warn("Standalone Flipper | paper observation failed", failure);
            }
        }
    }

    private static MarketTape localTape() {
        return new MarketTape(java.nio.file.Path.of(System.getProperty("user.home"),
                ".runelite", "ksp", "standalone-flipper", "market-v1"));
    }
    private volatile long attempts, failures, lastMillis, requests, requestFailures;
    private boolean archive;
    volatile RiskModel risk = RiskModel.EMPTY;

    String metrics() {
        return "Market " + status() + "   age " + ageSeconds() + " s   HTTP requests " + requests
                + "   HTTP errors " + requestFailures + "   refreshes " + attempts
                + "   failed " + failures + "   last refresh " + lastMillis + " ms   " + tape.status
                + "\n" + health.describe(System.nanoTime()) + " • " + tape.resources;
    }

    private volatile long updated;
    private volatile long volumeExpiry;
    private volatile boolean fiveMinuteSnapshot;
    private JsonObject cachedHour;
    private long cachedStamp, recentStamp;
    private final Map<String, Long> nextWarning = new HashMap<>();
    private String hourMode;
    private boolean latePublication;
    private static final int HOUR = 3600, FIVE_MINUTES = 300;
    private static final long HOUR_MAX_AGE = 2L * HOUR + 600;
    static final int FALLBACK_PRICE_AGE = 120;
    private final java.util.function.LongSupplier clock;

    volatile java.util.function.Supplier<StandaloneFlipperConfig.PriceSource> priceSource =
            () -> StandaloneFlipperConfig.PriceSource.OSRS_WIKI;

    private final CopilotPriceFeed copilot;
    private volatile StandaloneFlipperConfig.PriceSource selectedSource =
            StandaloneFlipperConfig.PriceSource.OSRS_WIKI;
    private volatile StandaloneFlipperConfig.PriceSource publishedSource =
            StandaloneFlipperConfig.PriceSource.OSRS_WIKI;
    private volatile long publishedConnection, observedConnection;

    private StandaloneFlipperConfig.PriceSource requestedProvider() {
        StandaloneFlipperConfig.PriceSource requested = priceSource.get();
        return requested == null ? StandaloneFlipperConfig.PriceSource.FLIPPING_COPILOT : requested;
    }

    private static boolean isCopilot(StandaloneFlipperConfig.PriceSource provider) {
        return provider != StandaloneFlipperConfig.PriceSource.OSRS_WIKI;
    }

    private synchronized boolean selectProvider(StandaloneFlipperConfig.PriceSource provider) {
        if (executor.isShutdown() || selectedSource == provider) return false;
        publishedSource = null;
        selectedSource = provider;
        publishedConnection = observedConnection = 0;
        quotes = Collections.emptyMap();
        updated = volumeExpiry = 0;
        fiveMinuteSnapshot = false;
        risk = archive ? RiskModel.PENDING : RiskModel.EMPTY;
        marketStatus = "Waiting for provider data";
        return true;
    }

    private boolean usable() {
        StandaloneFlipperConfig.PriceSource provider = requestedProvider();
        if (publishedSource != provider || provider==StandaloneFlipperConfig.PriceSource.COPILOT_ONLY && publishedConnection==0) return false;
        long now = clock.getAsLong();
        if (isCopilot(provider) && publishedConnection>0 && !copilot.ready(publishedConnection, now / 1000)) return false;
        return updated > 0
                && now >= updated
                && now - updated <= 180000
                && now / 1000 <= volumeExpiry;
    }

    private volatile String marketStatus = "Waiting for first download";

    String status() {
        StandaloneFlipperConfig.PriceSource provider = requestedProvider();
        if (isCopilot(provider)) {
            long now = clock.getAsLong() / 1000;
            String connectionStatus = copilot.status(now);
            if (selectedSource != provider) return "Flipping Copilot - Connecting";
            if (publishedSource==provider && publishedConnection==0 && usable()) return "OSRS Wiki fallback - "+marketStatus;
            if (!"Connected".equals(connectionStatus)) return "Flipping Copilot - " + connectionStatus;
            if (publishedSource != provider || !copilot.ready(publishedConnection, now))
                return "Flipping Copilot - Connected, " + marketStatus + " (awaiting validated Wiki volumes)";
            return "Flipping Copilot - " + (usable() ? marketStatus : "Stale - " + marketStatus)
                    + " (Wiki metadata/volumes)";
        }
        if (selectedSource != provider || publishedSource != provider)
            return "OSRS Wiki - " + (selectedSource == provider ? marketStatus : "Waiting for refresh");
        return updated > 0 && !usable() ? "Stale - " + marketStatus : marketStatus;
    }

    long ageSeconds() {
        StandaloneFlipperConfig.PriceSource provider = requestedProvider();
        if (publishedSource != provider || isCopilot(provider) && publishedConnection>0
                && !copilot.ready(publishedConnection, clock.getAsLong() / 1000)) return -1;
        return updated == 0 ? -1 : Math.max(0, (clock.getAsLong() - updated) / 1000);
    }

    private JsonArray mapping;
    private long mappingAt;

    static final class Quote {
        final int id, low, high, limit, volume, deviation;
        final MarketAnalysis analysis;
        final String name;
        final boolean members;
        final PriceHistory history;
        final int confidence;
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
            this(id, name, members, limit, low, high, volume, lowTime, highTime, deviation,
                    fastMargin, hourMargin, analysis, PriceHistory.EMPTY);
        }

        Quote(int id, String name, boolean members, int limit, int low, int high, int volume,
                long lowTime, long highTime, int deviation, long fastMargin, long hourMargin,
                MarketAnalysis analysis, PriceHistory history) {
            this.history = history;
            this.confidence = history.confidence(deviation, analysis);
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

    synchronized void start() {
        if (polling != null || executor.isShutdown()) return;
        // Do not advertise unrestricted adaptive capital before the first verified refresh.
        // RiskStore restores persisted gates during refresh without counting startup as evidence.
        if (archive && updated == 0) risk = RiskModel.PENDING;
        LOG.info("Standalone Flipper | market worker started, refresh=60s");
        schedulePoll();
        executor.scheduleWithFixedDelay(this::watch, 10, 10, TimeUnit.SECONDS);
    }

    private void schedulePoll() {
        polling = executor.scheduleWithFixedDelay(this::poll, 0, 5, TimeUnit.SECONDS);
    }

    private synchronized void watch() {
        if (executor.isShutdown()) return;
        long now = System.nanoTime();
        if (health.check(now)) LOG.warn("Standalone Flipper | market worker overdue");
        boolean stuck = health.stalledTick(now);
        if (stuck && !tickWarning) LOG.warn("Standalone Flipper | script tick overdue, no duplicate dispatch");
        tickWarning = stuck;
        if (polling.isDone()) {
            LOG.warn("Standalone Flipper | restarting stopped feed schedule");
            schedulePoll();
        }
    }

    private void poll() {
        StandaloneFlipperConfig.PriceSource provider = requestedProvider();
        if (selectProvider(provider)) health.refreshSoon();
        copilot.tick(isCopilot(provider));
        if (isCopilot(provider)) {
            CopilotPriceFeed.View view = copilot.current(clock.getAsLong() / 1000);
            long connection=view==null?0:view.connection;
            if (observedConnection != connection) {
                observedConnection = connection;
                health.refreshSoon();
            }
        }
        if (!health.begin(System.nanoTime())) return;
        long before = failures;
        boolean completed = false;
        try {
            refresh();
            completed = failures == before;
        } finally {
            health.finish(System.nanoTime(), completed);
        }
    }

    synchronized Collection<Quote> quotes() {
        if (!usable()) return Collections.emptyList();
        if (!fiveMinuteSnapshot) return quotes.values();
        long now = clock.getAsLong() / 1000;
        List<Quote> fresh = new ArrayList<>();
        for (Quote q : quotes.values()) if (freshSides(q, now)) fresh.add(q);
        return fresh;
    }

    boolean current(Quote quote) {
        return this.quote(quote.id) == quote;
    }

    synchronized Quote quote(int id) {
        Quote q = usable() ? quotes.get(id) : null;
        if (q == null || !q.analysis.fiveMinuteOnly) return q;
        return freshSides(q, clock.getAsLong() / 1000) ? q : null;
    }

    interface Source {
        JsonElement fetch(String path) throws Exception;
    }

    private final Source source;

    StandaloneFlipperMarket() {
        copilot=new CopilotPriceFeed();
        tape = localTape();
        automated = tape.automated();
        archive = true;
        this.source = path -> {
            requests++;
            try { return fetch(path); }
            catch (Exception e) { requestFailures++; throw e; }
        };
        this.clock = System::currentTimeMillis;
    }

    StandaloneFlipperMarket(Source source) {
        this(source, System::currentTimeMillis);
    }

    StandaloneFlipperMarket(Source source, java.util.function.LongSupplier clock) {
        this(source, clock, localTape());
        archive = false;
    }

    StandaloneFlipperMarket(Source source, java.util.function.LongSupplier clock, MarketTape tape) {
        this(source,clock,tape,new CopilotPriceFeed());
    }

    StandaloneFlipperMarket(Source source, java.util.function.LongSupplier clock, CopilotPriceFeed feed) {
        this(source,clock,localTape(),feed);
        archive=false;
    }

    private StandaloneFlipperMarket(Source source, java.util.function.LongSupplier clock, MarketTape tape, CopilotPriceFeed feed) {
        copilot=feed;
        this.tape = tape;
        automated = tape.automated();
        this.source = source;
        archive = true;
        this.clock = clock;
    }

    private JsonElement fetch(String path) throws Exception {
        HttpClient client;
        synchronized (this) {
            if (executor.isShutdown()) throw new InterruptedException("Market closed");
            if (http == null) http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
            client = http;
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
        HttpResponse<byte[]> res = client.send(req, ignored -> new BoundedBody());
        LOG.info(
                "Standalone Flipper | market endpoint={} HTTP={} elapsedMs={} responseBytes={}",
                path,
                res.statusCode(),
                TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started),
                res.body().length);
        if (res.statusCode() != 200)
            throw new IllegalStateException(path + " HTTP " + res.statusCode());
        try (var reader = new java.io.InputStreamReader(new java.io.ByteArrayInputStream(res.body()),
                java.nio.charset.StandardCharsets.UTF_8)) {
            return new JsonParser().parse(reader);
        }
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
        long maxAge = period == HOUR && stamp == completedStart(now, HOUR) - HOUR
                ? HOUR_MAX_AGE : 2L * period + 180;
        if (stamp <= 0 || stamp > now || now - stamp > maxAge)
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
                            + maxAge);
        JsonObject data = root.getAsJsonObject("data");
        if (data == null) throw new IllegalArgumentException("Missing bucket data");
        return data;
    }

    boolean warningDue(String endpoint) {
        long now = clock.getAsLong();
        if (now < nextWarning.getOrDefault(endpoint, 0L)) return false;
        nextWarning.put(endpoint, now + 300000);
        return true;
    }

    private void warn(String endpoint, Exception ex) {
        if (warningDue(endpoint))
            LOG.warn("Standalone Flipper | endpoint={} unavailable reason={}", endpoint, ex.toString());
    }

    private JsonObject volume(String path, int period, long expected) throws Exception {
        JsonObject root = source.fetch(path).getAsJsonObject();
        long now = clock.getAsLong() / 1000;
        long stamp = timestamp(root);
        // A delayed aligned hourly publication is an expected feed state. Skip it
        // before parsing rows, then try the pinned successor and verified 5m data.
        if (period == HOUR && stamp > 0 && stamp % HOUR == 0 && now - stamp > HOUR_MAX_AGE) {
            latePublication = true;
            if (warningDue("late hour"))
                LOG.info("Standalone Flipper | hourly publication delayed ageSeconds={} maxAgeSeconds={} expected={}",
                        now - stamp, HOUR_MAX_AGE, completedStart(now, HOUR));
            return null;
        }
        JsonObject data = bucket(root, now, period);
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
        } else recentStamp = stamp;
        return data;
    }

    private static long hourExpiry(long stamp) {
        return stamp + (stamp % HOUR == 0 ? HOUR_MAX_AGE : 2L * HOUR + 180);
    }

    private JsonObject hourly() throws InterruptedException {
        latePublication = false;
        long expected = completedStart(clock.getAsLong() / 1000, HOUR);
        if (cachedHour != null && cachedStamp == expected) {
            hourMode = "cached 1h";
            return cachedHour;
        }
        try {
            hourMode = "1h";
            JsonObject data = volume("1h", HOUR, 0);
            // Keep a validated late bucket in reserve while asking for its successor.
            if (data != null && cachedStamp >= expected) return data;
        } catch (InterruptedException stop) {
            throw stop;
        } catch (Exception failure) {
            warn("1h", failure);
        }
        expected = completedStart(clock.getAsLong() / 1000, HOUR);
        try {
            hourMode = "recovered 1h";
            JsonObject pinned = volume("1h?timestamp=" + expected, HOUR, expected);
            if (pinned != null) return pinned;
        } catch (InterruptedException stop) {
            throw stop;
        } catch (Exception failure) {
            warn("1h retry", failure);
        }
        long now = clock.getAsLong() / 1000;
        if (cachedHour != null && now >= cachedStamp && now <= hourExpiry(cachedStamp)) {
            hourMode = "delayed 1h";
            return cachedHour;
        }
        hourMode = "5m only";
        return null;
    }

    private JsonObject recent(long expected) throws InterruptedException {
        try {
            return volume("5m", FIVE_MINUTES, expected);
        } catch (InterruptedException stop) {
            throw stop;
        } catch (Exception failure) {
            if (latePublication && expected > 0) {
                try {
                    return volume("5m?timestamp=" + expected, FIVE_MINUTES, expected);
                } catch (InterruptedException interrupted) {
                    throw interrupted;
                } catch (Exception retry) {
                    warn("5m retry", retry);
                }
            }
            warn("5m", failure);
            return new JsonObject();
        }
    }

    private static boolean freshSides(Quote q, long now) {
        return StandaloneFlipperStrategy.fresh(q.lowTime, now, FALLBACK_PRICE_AGE)
                && StandaloneFlipperStrategy.fresh(q.highTime, now, FALLBACK_PRICE_AGE);
    }

    private static JsonObject row(JsonObject data, String id) {
        JsonElement value = data.get(id);
        return value != null && value.isJsonObject() ? value.getAsJsonObject() : null;
    }

    /** Translate only verified OSRS price pairs; never substitute Wiki prices for missing rows. */
    static JsonObject copilotLatest(CopilotMarketProtocol.Snapshot snapshot, long now) {
        JsonObject latest = new JsonObject();
        for (Map.Entry<Integer, CopilotMarketProtocol.Price> entry : snapshot.prices.entrySet()) {
            CopilotMarketProtocol.Price price = entry.getValue();
            if (!price.valid(now)) continue;
            JsonObject row = new JsonObject();
            row.addProperty("low", price.low);
            row.addProperty("high", price.high);
            row.addProperty("lowTime", price.lowTime);
            row.addProperty("highTime", price.highTime);
            latest.add(Integer.toString(entry.getKey()), row);
        }
        return latest;
    }

    void refresh() {
        if (executor.isShutdown()) return;
        StandaloneFlipperConfig.PriceSource provider = requestedProvider();
        selectProvider(provider);
        boolean wantsCopilot = isCopilot(provider);
        copilot.tick(wantsCopilot);
        CopilotPriceFeed.View view = wantsCopilot ? copilot.current(clock.getAsLong() / 1000) : null;
        JsonObject copilotData=view==null?null:copilotLatest(view.snapshot,clock.getAsLong()/1000);
        boolean fromCopilot=copilotData!=null && copilotData.size()>0;
        if (provider==StandaloneFlipperConfig.PriceSource.COPILOT_ONLY && !fromCopilot) {
            marketStatus = "Waiting for CoPilot prices";
            return;
        }
        attempts++;
        long started = System.nanoTime();
        JsonObject previousHour = cachedHour;
        long previousStamp = cachedStamp;
        try {
            long now = clock.getAsLong();
            boolean renew = mapping == null || now < mappingAt || now - mappingAt > 21600000;
            JsonArray candidates = renew ? source.fetch("mapping").getAsJsonArray() : mapping;
            JsonObject latest = fromCopilot ? copilotData
                    : source.fetch("latest").getAsJsonObject().getAsJsonObject("data");
            JsonObject hourly = hourly();
            boolean degraded = hourly == null;
            long fiveStart = completedStart(clock.getAsLong() / 1000, FIVE_MINUTES);
            JsonObject recent = recent(degraded ? fiveStart : 0);

            if (!health.finishDownload() || Thread.currentThread().isInterrupted())
                throw new InterruptedException("Download interrupted");
            if (candidates.size() > 50000 || latest.size() > 50000)
                throw new IllegalStateException("Market row limit exceeded");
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
                        || (!degraded && !hourly.has("" + id))) continue;
                JsonObject p = row(latest, "" + id);
                JsonObject v = degraded ? null : row(hourly, "" + id);
                if (p == null || (!degraded && v == null)) continue;
                int low = num(p, "low"),
                        high = num(p, "high"),
                        volume = Math.min(num(v, "highPriceVolume"), num(v, "lowPriceVolume"));
                if (low <= 0 || high <= low || (!degraded && volume <= 0)) continue;
                JsonObject shortTerm = row(recent, Integer.toString(id));
                long fast = historicalMargin(shortTerm), hourlyMargin = historicalMargin(v);
                int deviation = Integer.MAX_VALUE;
                int high5 = shortTerm == null ? 0 : num(shortTerm, "avgHighPrice");
                int low5 = shortTerm == null ? 0 : num(shortTerm, "avgLowPrice");
                int high60 = num(v, "avgHighPrice"), low60 = num(v, "avgLowPrice");
                if (degraded) {
                    if (low5 <= 0 || high5 <= low5
                            || num(shortTerm, "lowPriceVolume") <= 0
                            || num(shortTerm, "highPriceVolume") <= 0
                            || fast <= 0) continue;
                    deviation = Math.max(StandaloneFlipperStrategy.deviation(low, low5),
                            StandaloneFlipperStrategy.deviation(high, high5));
                } else if (shortTerm != null) {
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
                Quote prior = quotes.get(id);
                PriceHistory history = prior == null ? PriceHistory.EMPTY : prior.history;
                history = history.update(now / 1000, recentStamp, low5, high5,
                        Math.min(num(shortTerm, "lowPriceVolume"), num(shortTerm, "highPriceVolume")));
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
                                degraded ? MarketAnalysis.fiveMinuteOnly(low, high, low5, high5,
                                        num(shortTerm, "lowPriceVolume"),
                                        num(shortTerm, "highPriceVolume"))
                                : new MarketAnalysis(
                                        low,
                                        high,
                                        low60,
                                        high60,
                                        low5,
                                        high5,
                                        num(v, "lowPriceVolume"),
                                        num(v, "highPriceVolume"),
                                        num(shortTerm, "lowPriceVolume", -1),
                                        num(shortTerm, "highPriceVolume", -1), cachedStamp, recentStamp), history));
            }
            if (degraded) {
                long observed = clock.getAsLong() / 1000;
                next.values().removeIf(q -> !freshSides(q, observed));
            }
            if (next.isEmpty()) throw new IllegalStateException("Empty market snapshot");
            if (executor.isShutdown() || requestedProvider() != provider
                    || fromCopilot && !copilot.ready(view.connection, clock.getAsLong() / 1000)) return;
            long expires = degraded ? fiveStart + 2L * FIVE_MINUTES - 1 : hourExpiry(cachedStamp);
            if (clock.getAsLong() / 1000 > expires)
                throw new IllegalStateException("Volume expired during refresh");
            RiskModel riskSnapshot = !archive ? RiskModel.EMPTY
                    : degraded ? tape.fallbackRisk(next.values(), clock.getAsLong(), fiveStart)
                    : tape.risk(next.values(), clock.getAsLong(), false);
            synchronized (this) {
                if (executor.isShutdown() || requestedProvider() != provider
                        || fromCopilot && !copilot.ready(view.connection, clock.getAsLong() / 1000)) return;
                // A degraded first refresh without persisted risk evidence is not
                // sufficient to authorize unrestricted adaptive capital.
                risk = archive && riskSnapshot == RiskModel.EMPTY ? RiskModel.PENDING : riskSnapshot;
                if (renew) {
                    mapping = candidates;
                    mappingAt = now;
                }
                fiveMinuteSnapshot = degraded;
                volumeExpiry = expires;
                quotes = Collections.unmodifiableMap(next);
                updated = clock.getAsLong();
                publishedConnection = fromCopilot ? view.connection : 0;
                publishedSource = provider;
                marketStatus = degraded ? "Degraded - verified 5m only" + (latePublication ? " (hour delayed)" : "")
                        : "delayed 1h".equals(hourMode) ? "Ready - delayed 1h"
                        : recent.size() == 0 ? "Ready - 1h only" : "Ready";
            }
            LOG.info(
                    "Standalone Flipper | volume={} stamp={} ageSeconds={} fiveMinuteRows={}",
                    hourMode,
                    degraded ? fiveStart : cachedStamp,
                    updated / 1000 - (degraded ? fiveStart : cachedStamp),
                    recent.size());
            LOG.info(
                    "Standalone Flipper | market ready provider={} mapping={} latest={} hourly={}"
                            + " usableQuotes={} elapsedMs={}",
                    provider,
                    mapping.size(),
                    latest.size(),
                    degraded ? 0 : hourly.size(),
                    next.size(),
                    updated - now);
            if (!degraded) samplePaper(next, updated);
            if (archive && !degraded && !executor.isShutdown()) {
                automated.accept(next.values(), updated, paperEnabled.getAsBoolean());
                if (!executor.isShutdown()) tape.recordLive(next.values(), updated);
            }
        } catch (Exception ex) {
            failures++;
            // Never pin an unusable bucket for the rest of the hour.
            cachedHour = previousHour;
            cachedStamp = previousStamp;
            if (ex instanceof InterruptedException && !executor.isShutdown())
                marketStatus = "Interrupted - retry scheduled";
            if (ex instanceof InterruptedException) Thread.currentThread().interrupt();
            else {
                synchronized (this) {
                    if (executor.isShutdown()) return;
                    marketStatus = fiveMinuteSnapshot && usable()
                            ? "Download failed - retained 5m only" : "Download failed";
                }
                if (warningDue("refresh"))
                    LOG.warn("Standalone Flipper | refresh failed retainedQuotes={} ageSeconds={} reason={}",
                            quotes.size(), ageSeconds(), ex.toString());
            }
        } finally {
            lastMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
        }
    }

    @Override
    public synchronized void close() {
        executor.shutdownNow();
        copilot.close();
        bindPaper(null, false);
        quotes = Collections.emptyMap();
        risk = RiskModel.EMPTY;
        http = null;
        updated = 0;
        marketStatus = "Stopped";
    }
}
