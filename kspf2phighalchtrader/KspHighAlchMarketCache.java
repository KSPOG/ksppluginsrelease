package net.runelite.client.plugins.microbot.kspf2phighalchtrader;

import net.runelite.client.plugins.microbot.kspsupport.KspGePrices;

import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.game.ItemManager;
import net.runelite.client.plugins.microbot.util.grandexchange.Rs2GrandExchange;
import net.runelite.client.plugins.microbot.util.grandexchange.models.WikiPrice;

import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Keeps Microbot's GE price cache warm from one bulk OSRS Wiki request instead of
 * making one HTTP request per High Alch candidate. Any RuneLite ItemManager fallback
 * reads are explicitly routed through the client thread.
 */
@Slf4j
final class KspHighAlchMarketCache implements AutoCloseable
{
    private static final String MAPPING_URL = "https://prices.runescape.wiki/api/v1/osrs/mapping";
    private static final long MAPPING_REFRESH_MS = TimeUnit.HOURS.toMillis(6);
    private static final String USER_AGENT = "KSP-High-Alch-Trader/0.3.9 (github.com/KSPOG/ksppluginsrelease)";
    private static final String LATEST_URL = "https://prices.runescape.wiki/api/v1/osrs/latest";
    private static final long REFRESH_SECONDS = 45L;
    private static final long MAX_STALE_LIVE_MS = TimeUnit.MINUTES.toMillis(15);
    private static final int NATURE_RUNE_ID = 561;
    private static final int FIRE_RUNE_ID = 554;
    private static final double FALLBACK_BUY_PREMIUM = 1.02;

    private final ItemManager itemManager;
    private final ClientThread clientThread;
    private final ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor(r ->
    {
        Thread thread = new Thread(r, "ksp-high-alch-market-cache");
        thread.setDaemon(true);
        return thread;
    });
    private final HttpClient httpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(5))
        .version(HttpClient.Version.HTTP_1_1)
        .build();

    private final Map<Integer, WikiPrice> targetCache;
    private final AtomicBoolean fallbackQueued = new AtomicBoolean(false);
    private volatile Set<Integer> trackedItemIds = Set.of(NATURE_RUNE_ID, FIRE_RUNE_ID);
    private volatile Map<Integer, PricePoint> lastLiveSnapshot = Collections.emptyMap();
    private volatile long lastLiveAt;
    private long nextMappingAttemptAt;
    private boolean mappingFailureLogged;
    private volatile boolean closed;
    private volatile boolean outageLogged;
    private KspF2PHighAlchTraderConfig config;

    KspHighAlchMarketCache(ItemManager itemManager, ClientThread clientThread)
    {
        this.itemManager = itemManager;
        this.clientThread = clientThread;
        this.targetCache = resolveMicrobotPriceCache();
    }

    /**
     * Prime the local fallback on RuneLite's client thread before starting the trader.
     * The bulk HTTP refresher remains completely off the client thread.
     */
    void start(KspF2PHighAlchTraderConfig config, Runnable onPrimed)
    {
        this.config = config;
        executor.scheduleWithFixedDelay(this::refreshSafely, 2L, REFRESH_SECONDS, TimeUnit.SECONDS);

        runOnClientThread(() ->
        {
            if (closed)
            {
                return;
            }

            if (KspGePrices.selected(config.priceSource()).usesWiki()) publishFallbackOnClientThread();
            if (!closed && onPrimed != null)
            {
                onPrimed.run();
            }
        });
    }

    boolean isAvailable()
    {
        return targetCache != null;
    }

    private void refreshSafely()
    {
        if (closed) return;

        try
        {
            refreshCatalogIfDue(); // Metadata only; needed regardless of price source.
            if (targetCache==null || !KspGePrices.selected(config.priceSource()).usesWiki()) return;
            Map<Integer, PricePoint> live = fetchBulkLatest();
            if (live.isEmpty())
            {
                throw new IllegalStateException("OSRS Wiki returned no price data");
            }

            lastLiveSnapshot = Collections.unmodifiableMap(live);
            lastLiveAt = System.currentTimeMillis();
            publish(live);

            if (outageLogged)
            {
                log.info("KSP High Alch Trader bulk OSRS Wiki prices recovered");
                outageLogged = false;
            }
        }
        catch (Exception ex)
        {
            if (!outageLogged)
            {
                log.warn("KSP High Alch Trader bulk OSRS Wiki refresh failed; using cached fallback prices: {}",
                    ex.getMessage());
                outageLogged = true;
            }

            long liveAge = lastLiveAt <= 0 ? Long.MAX_VALUE : System.currentTimeMillis() - lastLiveAt;
            if (!lastLiveSnapshot.isEmpty() && liveAge <= MAX_STALE_LIVE_MS)
            {
                // Re-publish the last good values so Microbot's one-minute cache TTL does
                // not expire and trigger its per-item network fallback.
                publish(lastLiveSnapshot);
            }
            else
            {
                // ItemManager.getItemPrice() reaches client item definitions and must never
                // execute on this background HTTP worker.
                requestFallbackPublish();
            }
        }
    }

    /**
     * Refresh the complete tradeable-item catalog off the client thread.
     * The Wiki mapping is the source of truth for candidate IDs; profitability,
     * account membership, liquidity, and GE limits are still validated by the
     * existing scan logic before an item can be purchased.
     */
    private void refreshCatalogIfDue()
    {
        long now = System.currentTimeMillis();
        if (now < nextMappingAttemptAt || closed) return;
        nextMappingAttemptAt = now + TimeUnit.MINUTES.toMillis(5);
        try
        {
            HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(MAPPING_URL))
                .header("User-Agent", USER_AGENT)
                .timeout(Duration.ofSeconds(15))
                .GET().build();
            HttpResponse<java.io.InputStream> response =
                httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());
            if (response.statusCode() < 200 || response.statusCode() >= 300)
            {
                response.body().close();
                throw new IllegalStateException("mapping HTTP " + response.statusCode());
            }
            Set<Integer> f2p = new HashSet<>();
            Set<Integer> members = new HashSet<>();
            try (InputStreamReader input = new InputStreamReader(response.body(), StandardCharsets.UTF_8);
                 JsonReader json = new JsonReader(input))
            {
                json.beginArray();
                while (json.hasNext())
                {
                    int id = 0;
                    int highAlch = 0;
                    boolean isMembers = false;
                    json.beginObject();
                    while (json.hasNext())
                    {
                        String key = json.nextName();
                        if ("id".equals(key)) id = readJsonInt(json);
                        else if ("highalch".equals(key)) highAlch = readJsonInt(json);
                        else if ("members".equals(key))
                        {
                            if (json.peek() == JsonToken.BOOLEAN) isMembers = json.nextBoolean();
                            else { json.skipValue(); }
                        }
                        else json.skipValue();
                    }
                    json.endObject();
                    // A cast must at least return positive coins; actual net
                    // profitability is checked separately against live prices.
                    if (id > 0 && highAlch > 0)
                    {
                        (isMembers ? members : f2p).add(id);
                    }
                }
                json.endArray();
            }
            if (f2p.isEmpty()) throw new IllegalStateException("empty high-alch mapping");
            F2PAlchCatalog.updateDiscoveredCandidates(f2p, members);
            // This network worker must not resolve member item names through
            // Microbot's client-thread-only item manager.
            Set<Integer> tracked = new HashSet<>(trackedItemIds);
            tracked.addAll(F2PAlchCatalog.discoveredIds());
            Set<Integer> excluded = new HashSet<>();
            if (config != null && config.excludedCandidateIds() != null)
            {
                for (String token : config.excludedCandidateIds().split(","))
                {
                    try { excluded.add(Integer.parseInt(token.trim())); }
                    catch (NumberFormatException ignored) { }
                }
            }
            tracked.removeAll(excluded);
            tracked.add(NATURE_RUNE_ID);
            tracked.add(FIRE_RUNE_ID);
            trackedItemIds = Collections.unmodifiableSet(tracked);
            nextMappingAttemptAt = System.currentTimeMillis() + MAPPING_REFRESH_MS;
            mappingFailureLogged = false;
            log.info("KSP High Alch Trader catalog expanded: {} F2P, {} members candidates (deduplicated with built-ins)",
                f2p.size(), members.size());
        }
        catch (Exception ex)
        {
            if (!mappingFailureLogged)
            {
                mappingFailureLogged = true;
                log.warn("KSP High Alch Trader mapping catalog unavailable; retaining existing candidates: {}", ex.getMessage());
            }
        }
    }

    private Map<Integer, PricePoint> fetchBulkLatest() throws Exception
    {
        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(LATEST_URL))
            .header("User-Agent", USER_AGENT)
            .timeout(Duration.ofSeconds(8))
            .GET()
            .build();

        HttpResponse<java.io.InputStream> response =
            httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());
        if (response.statusCode() < 200 || response.statusCode() >= 300)
        {
            response.body().close();
            throw new IllegalStateException("HTTP " + response.statusCode());
        }

        // Stream the Wiki JSON instead of materialising the complete response as a
        // String + JsonObject tree. Only retain prices the trader can actually use.
        Set<Integer> wanted = trackedItemIds;
        Map<Integer, PricePoint> result = new HashMap<>(Math.max(16, wanted.size() * 2));
        try (InputStreamReader input = new InputStreamReader(response.body(), StandardCharsets.UTF_8);
             JsonReader json = new JsonReader(input))
        {
            json.beginObject();
            while (json.hasNext())
            {
                String rootKey = json.nextName();
                if (!"data".equals(rootKey))
                {
                    json.skipValue();
                    continue;
                }

                json.beginObject();
                while (json.hasNext())
                {
                    String itemKey = json.nextName();
                    int itemId;
                    try
                    {
                        itemId = Integer.parseInt(itemKey);
                    }
                    catch (NumberFormatException ignored)
                    {
                        json.skipValue();
                        continue;
                    }

                    if (!wanted.contains(itemId))
                    {
                        json.skipValue();
                        continue;
                    }

                    int high = 0;
                    int low = 0;
                    json.beginObject();
                    while (json.hasNext())
                    {
                        String priceKey = json.nextName();
                        if ("high".equals(priceKey)) high = readJsonInt(json);
                        else if ("low".equals(priceKey)) low = readJsonInt(json);
                        else json.skipValue();
                    }
                    json.endObject();

                    if (high <= 0 && low <= 0) continue;
                    int buy = high > 0 ? high : low;
                    int sell = low > 0 ? low : buy;
                    result.put(itemId, new PricePoint(buy, sell));
                }
                json.endObject();
            }
            json.endObject();
        }
        return result;
    }

    private static int readJsonInt(JsonReader json) throws Exception
    {
        if (json.peek() == JsonToken.NULL)
        {
            json.nextNull();
            return 0;
        }
        try
        {
            return Integer.parseInt(json.nextString());
        }
        catch (NumberFormatException ignored)
        {
            return 0;
        }
    }

    /**
     * Coalesce fallback requests and execute the complete fallback build on the client
     * thread. F2PAlchCatalog may also resolve item names through RuneLite/Microbot item
     * definitions, so the whole block belongs on the client thread, not just getItemPrice().
     */
    private void requestFallbackPublish()
    {
        if (closed || targetCache == null || itemManager == null)
        {
            return;
        }

        if (clientThread != null && clientThread.isClientThread())
        {
            publishFallbackOnClientThread();
            return;
        }

        if (!fallbackQueued.compareAndSet(false, true))
        {
            return;
        }

        try
        {
            runOnClientThread(() ->
            {
                try
                {
                    if (!closed)
                    {
                        publishFallbackOnClientThread();
                    }
                }
                finally
                {
                    fallbackQueued.set(false);
                }
            });
        }
        catch (RuntimeException ex)
        {
            fallbackQueued.set(false);
            if (!closed)
            {
                log.warn("KSP High Alch Trader could not queue client-thread fallback: {}", ex.getMessage());
            }
        }
    }

    private void publishFallbackOnClientThread()
    {
        if (closed || targetCache == null || itemManager == null
                || config==null || !KspGePrices.selected(config.priceSource()).usesWiki())
        {
            return;
        }

        Set<Integer> tracked = new HashSet<>();
        tracked.add(NATURE_RUNE_ID);
        tracked.add(FIRE_RUNE_ID);

        KspF2PHighAlchTraderConfig currentConfig = config;
        if (currentConfig != null)
        {
            tracked.addAll(F2PAlchCatalog.buildCandidateSet(currentConfig, true));
        }
        trackedItemIds = Collections.unmodifiableSet(tracked);

        Map<Integer, PricePoint> fallback = new HashMap<>(Math.max(16, tracked.size() * 2));
        for (int itemId : tracked)
        {
            fallbackGuidePrice(fallback, itemId);
        }
        publish(fallback);
    }

    private void fallbackGuidePrice(Map<Integer, PricePoint> target, int itemId)
    {
        long liveGuide = itemManager.getItemPrice(itemId);
        if (liveGuide <= 0L)
        {
            return;
        }
        int guide = (int) Math.min(Integer.MAX_VALUE, liveGuide);

        // A guide-price fallback is intentionally biased upward for buying so a Wiki
        // outage cannot make an item look more profitable than the local cache suggests.
        int conservativeBuy = Math.max(1, (int) Math.ceil(guide * FALLBACK_BUY_PREMIUM));
        target.put(itemId, new PricePoint(conservativeBuy, guide));
    }

    private void publish(Map<Integer, PricePoint> prices)
    {
        if (closed || targetCache == null || prices == null || prices.isEmpty())
        {
            return;
        }

        for (Map.Entry<Integer, PricePoint> entry : prices.entrySet())
        {
            PricePoint point = entry.getValue();
            if (point.buyPrice > 0)
            {
                targetCache.put(entry.getKey(), new WikiPrice(point.buyPrice, point.sellPrice, 0));
            }
        }
    }

    private void runOnClientThread(Runnable task)
    {
        if (task == null || closed)
        {
            return;
        }

        if (clientThread == null || clientThread.isClientThread())
        {
            task.run();
            return;
        }

        clientThread.invokeLater(() ->
        {
            if (!closed)
            {
                task.run();
            }
        });
    }

    @SuppressWarnings("unchecked")
    private static Map<Integer, WikiPrice> resolveMicrobotPriceCache()
    {
        try
        {
            Field field = Rs2GrandExchange.class.getDeclaredField("priceCache");
            field.setAccessible(true);
            Object value = field.get(null);
            if (value instanceof Map)
            {
                return (Map<Integer, WikiPrice>) value;
            }
        }
        catch (Exception ex)
        {
            log.error("KSP High Alch Trader could not access Microbot GE price cache", ex);
        }
        return null;
    }

    @Override
    public void close()
    {
        closed = true;
        fallbackQueued.set(false);
        executor.shutdownNow();
    }

    private static final class PricePoint
    {
        private final int buyPrice;
        private final int sellPrice;

        private PricePoint(int buyPrice, int sellPrice)
        {
            this.buyPrice = buyPrice;
            this.sellPrice = sellPrice;
        }
    }
}
