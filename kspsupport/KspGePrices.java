package net.runelite.client.plugins.microbot.kspsupport;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.http.api.item.ItemPrice;
import net.runelite.client.plugins.microbot.util.grandexchange.Rs2GrandExchange;
import net.runelite.client.plugins.microbot.util.grandexchange.models.WikiPrice;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** Shared, credential-free public market feed. All network work is off the client thread. */
public final class KspGePrices {
    public static final long DEFAULT_MAX_AGE_SECONDS=1800;
    private static final long IDLE_NANOS=TimeUnit.MINUTES.toNanos(3);
    private static final KspCopilotPriceFeed FEED=new KspCopilotPriceFeed();
    private static final Object LOCK=new Object();
    private static volatile long lastUse, lastCopilotUse, lastWikiUse, wikiRefreshed;
    private static volatile boolean wikiDemand, copilotDemand;
    private static volatile Map<Integer,Quote> wiki=Collections.emptyMap();
    private static long nextWikiAt;
    private static ScheduledExecutorService worker;
    private static HttpClient wikiHttp;

    public enum Source { COPILOT, WIKI, GE_GUIDE, RUNELITE }

    // ItemManager already maintains the Jagex guide-price list. Copy exact IDs
    // from that cache; do not use mapped item valuations or the Wiki-price toggle.
    private static volatile GuideSnapshot guide = new GuideSnapshot(Collections.emptyMap(), Collections.emptyMap(), 0);
    private static long nextGuideRead;
    private static final Object GUIDE_LOCK = new Object();
    private static final class GuideSnapshot {
        final Map<Integer,Quote> quotes, runeLite;
        final long readAt;
        GuideSnapshot(Map<Integer,Quote> quotes, Map<Integer,Quote> runeLite, long readAt) {
            this.quotes=quotes; this.runeLite=runeLite; this.readAt=readAt;
        }
        Map<Integer,Quote> prices(PriceSource source) { return source.usesRuneLite()?runeLite:quotes; }
    }

    /** Per-consumer selection. FLIPPING_COPILOT preserves the historical automatic mode. */
    public enum PriceSource {
        FLIPPING_COPILOT("CoPilot + Wiki fallback", true, true),
        COPILOT_ONLY("CoPilot only", true, false),
        OSRS_WIKI("OSRS Wiki only", false, true),
        GE_GUIDE("GE Guide Prices", false, false),
        RUNELITE("RuneLite Prices", false, false);

        private final String label;
        private final boolean copilot, wiki;
        PriceSource(String label, boolean copilot, boolean wiki) {
            this.label=label; this.copilot=copilot; this.wiki=wiki;
        }
        public boolean usesCopilot() { return copilot; }
        public boolean usesWiki() { return wiki; }
        public boolean usesGuide() { return this == GE_GUIDE; }
        public boolean usesRuneLite() { return this == RUNELITE; }
        public boolean usesReference() { return usesGuide() || usesRuneLite(); }
        public boolean accepts(Source source) {
            return source == Source.COPILOT && copilot || source == Source.WIKI && wiki
                || source == Source.GE_GUIDE && usesGuide() || source == Source.RUNELITE && usesRuneLite();
        }
        @Override public String toString() { return label; }
    }

    /** Null from an older/dynamic config proxy means the recommended default. */
    public static PriceSource selected(PriceSource source) {
        return source == null ? PriceSource.FLIPPING_COPILOT : source;
    }

    /** Pure provider dispatch. A strict source never calls the other provider. */
    static Quote choose(PriceSource source, java.util.function.Supplier<Quote> copilot,
                        java.util.function.Supplier<Quote> wiki) {
        return choose(source, copilot, wiki, () -> null, () -> null);
    }

    static Quote choose(PriceSource source, java.util.function.Supplier<Quote> copilot,
                        java.util.function.Supplier<Quote> wiki, java.util.function.Supplier<Quote> guide,
                        java.util.function.Supplier<Quote> runeLite) {
        PriceSource choice=selected(source);
        if (choice.usesGuide()) return guide.get();
        if (choice.usesRuneLite()) return runeLite.get();
        Quote quote=choice.usesCopilot()?copilot.get():null;
        return quote!=null?quote:choice.usesWiki()?wiki.get():null;
    }


    public static final class Quote {
        public final int buy, sell;
        public final long buyTime, sellTime;
        public final Source source;
        public Quote(int buy,int sell,long buyTime,long sellTime,Source source) {
            this.buy=buy; this.sell=sell; this.buyTime=buyTime; this.sellTime=sellTime; this.source=source;
        }
        /** For reference quotes these timestamps are local cache reads, NOT executed trades. */
        public boolean isReference() { return source == Source.GE_GUIDE || source == Source.RUNELITE; }
        public boolean fresh(long now,long maxAge) {
            return buy>0 && sell>0 && buy>=sell && maxAge>=0 && buyTime>0 && sellTime>0
                && buyTime<=now && sellTime<=now && now-buyTime<=maxAge && now-sellTime<=maxAge;
        }
    }

    private KspGePrices() {}

    private static void demand(boolean needWiki) {
        synchronized (LOCK) {
            lastUse=System.nanoTime();
            if (needWiki) { lastWikiUse=lastUse; wikiDemand=true; }
            else { lastCopilotUse=lastUse; copilotDemand=true; }
            if (worker==null) {
                worker=Executors.newSingleThreadScheduledExecutor(r -> {
                    Thread t=new Thread(r,"ksp-shared-ge-prices"); t.setDaemon(true); return t;
                });
                worker.scheduleWithFixedDelay(() -> { try { tick(); } catch (RuntimeException ignored) { } },0,1,TimeUnit.SECONDS);
            }
        }
    }

    private static void tick() {
        synchronized (LOCK) {
            if (System.nanoTime()-lastUse>IDLE_NANOS) {
                FEED.tick(false); // preserves denial and Retry-After
                copilotDemand=wikiDemand=false;
                worker.shutdown(); worker=null; wikiHttp=null;
                return;
            }
        }
        FEED.tick(copilotDemand && System.nanoTime()-lastCopilotUse<=IDLE_NANOS);
        long now=System.currentTimeMillis();
        if (wikiDemand && lastWikiUse!=0 && System.nanoTime()-lastWikiUse<=IDLE_NANOS && now>=nextWikiAt)
            refreshWiki(now);
    }

    private static void refreshWiki(long now) {
        nextWikiAt=now+15_000;
        try {
            if (wikiHttp==null) wikiHttp=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
            HttpRequest req=HttpRequest.newBuilder(URI.create("https://prices.runescape.wiki/api/v1/osrs/latest"))
                .header("User-Agent","KSP-GE-Prices (github.com/KSPOG/ksppluginsrelease)")
                .timeout(Duration.ofSeconds(6)).GET().build();
            HttpResponse<String> res=wikiHttp.send(req,HttpResponse.BodyHandlers.ofString());
            if (res.statusCode()!=200) return;
            Map<Integer,Quote> parsed=parseWiki(res.body(),System.currentTimeMillis()/1000);
            if (!parsed.isEmpty()) {
                wiki=Collections.unmodifiableMap(parsed); wikiRefreshed=System.currentTimeMillis();
                nextWikiAt=wikiRefreshed+60_000;
            }
        } catch (InterruptedException ex) { Thread.currentThread().interrupt(); }
          catch (Exception ignored) { /* caller's existing fallback remains available */ }
    }

    static Map<Integer,Quote> parseWiki(String json,long now) {
        Map<Integer,Quote> out=new HashMap<>();
        JsonObject rows=new JsonParser().parse(json).getAsJsonObject().getAsJsonObject("data");
        if (rows==null) return out;
        for (Map.Entry<String,JsonElement> row:rows.entrySet()) {
            try {
                JsonObject p=row.getValue().getAsJsonObject();
                long high=p.get("high").getAsLong(), low=p.get("low").getAsLong();
                if (high>Integer.MAX_VALUE || low>Integer.MAX_VALUE || high<=0 || low<=0) continue;
                int id=Integer.parseInt(row.getKey());
                Quote q=new Quote((int)high,(int)low,p.get("highTime").getAsLong(),p.get("lowTime").getAsLong(),Source.WIKI);
                if (id>0 && q.fresh(now,Long.MAX_VALUE)) out.put(id,q);
            } catch (RuntimeException ignored) { }
        }
        return out;
    }

    static Quote copilot(KspCopilotMarketProtocol.Price p,long now,long maxAge) {
        if (p==null || !p.valid(now) || p.high>Integer.MAX_VALUE || p.low>Integer.MAX_VALUE) return null;
        Quote q=new Quote((int)p.high,(int)p.low,p.highTime,p.lowTime,Source.COPILOT);
        return q.fresh(now,maxAge)?q:null;
    }

    public static Quote copilotQuote(int itemId,long maxAge) {
        demand(false);
        long now=System.currentTimeMillis()/1000;
        KspCopilotPriceFeed.View view=FEED.current(now);
        return view==null?null:copilot(view.snapshot.prices.get(itemId),now,maxAge);
    }

    public static Quote copilotQuote(int itemId) { return copilotQuote(itemId,DEFAULT_MAX_AGE_SECONDS); }

    /** Used by plugins that already have a bulk Wiki fallback. Never mix sides. */
    public static Map<Integer,Quote> copilotSnapshot(long maxAge) {
        demand(false);
        long now=System.currentTimeMillis()/1000;
        KspCopilotPriceFeed.View view=FEED.current(now);
        if (view==null) return Collections.emptyMap();
        Map<Integer,Quote> out=new HashMap<>();
        view.snapshot.prices.forEach((id,p)->{ Quote q=copilot(p,now,maxAge); if(q!=null) out.put(id,q); });
        return out;
    }

    public static boolean copilotAvailable() {
        demand(false);
        return FEED.current(System.currentTimeMillis()/1000)!=null;
    }

    public static Quote marketQuote(int itemId,long maxAge) {
        return marketQuote(itemId,maxAge,PriceSource.FLIPPING_COPILOT);
    }

    public static Quote marketQuote(int itemId,long maxAge,PriceSource source) {
        return choose(source, () -> copilotQuote(itemId,maxAge), () -> wikiQuote(itemId,maxAge),
            () -> referenceQuote(itemId,maxAge,PriceSource.GE_GUIDE),
            () -> referenceQuote(itemId,maxAge,PriceSource.RUNELITE));
    }

    public static Quote marketQuote(int itemId,PriceSource source) {
        return marketQuote(itemId,DEFAULT_MAX_AGE_SECONDS,source);
    }

    /** Start only selected price providers; no network request runs on the caller. */
    public static boolean available(PriceSource source) {
        PriceSource choice=selected(source);
        if (choice.usesReference()) return !guideSnapshot().prices(choice).isEmpty();
        boolean copilot=choice.usesCopilot() && copilotAvailable();
        if (choice.usesWiki()) {
            demand(true);
            long now=System.currentTimeMillis();
            return copilot || wikiRefreshed>0 && now-wikiRefreshed<=120_000L && !wiki.isEmpty();
        }
        return copilot;
    }

    /** Exact Jagex GE guide values and RuneLite cached Wiki valuations, independently of the global price preference.
     * ItemManager.search("") reads the already-loaded ItemPrice map, without
     * item definitions or network I/O in Microbot 2.6.74. The API does not expose
     * individual guide update times: readAt is only the local observation time.
     */
    static Map<Integer,Quote> referenceQuotes(Iterable<ItemPrice> rows, long readAt, Source source) {
        if (source != Source.GE_GUIDE && source != Source.RUNELITE) throw new IllegalArgumentException("Not a reference source");
        Map<Integer,Quote> out = new HashMap<>();
        if (rows == null || readAt <= 0) return out;
        for (ItemPrice row : rows) {
            if (row == null || row.getId() <= 0) continue;
            long price = source == Source.GE_GUIDE ? row.getPrice() : row.getWikiPrice();
            if (price > 0 && price <= Integer.MAX_VALUE)
                out.put(row.getId(), new Quote((int)price,(int)price,readAt,readAt,source));
        }
        return out;
    }

    private static GuideSnapshot guideSnapshot() {
        long now = System.currentTimeMillis();
        synchronized (GUIDE_LOCK) {
            if (now >= nextGuideRead) {
                nextGuideRead = now + 3_000;
                try {
                    if (Microbot.getItemManager() != null) {
                        java.util.List<ItemPrice> rows = Microbot.getItemManager().search("");
                        Map<Integer,Quote> fresh = referenceQuotes(rows,now/1000,Source.GE_GUIDE);
                        Map<Integer,Quote> runeLite = referenceQuotes(rows,now/1000,Source.RUNELITE);
                        if (!fresh.isEmpty() || !runeLite.isEmpty()) {
                            guide = new GuideSnapshot(Collections.unmodifiableMap(fresh),Collections.unmodifiableMap(runeLite),now);
                            nextGuideRead = now + 30_000;
                        }
                    }
                } catch (RuntimeException ignored) { /* retry when the client cache becomes ready */ }
            }
            GuideSnapshot current = guide;
            return now >= current.readAt && now-current.readAt <= 120_000L
                ? current : new GuideSnapshot(Collections.emptyMap(),Collections.emptyMap(),0);
        }
    }

    public static Quote referenceQuote(int itemId,long maxAge,PriceSource source) {
        if (!selected(source).usesReference()) return null;
        Quote value = guideSnapshot().prices(source).get(itemId);
        return value != null && value.fresh(System.currentTimeMillis()/1000,maxAge) ? value : null;
    }

    public static Quote wikiQuote(int itemId,long maxAge) {
        demand(true);
        long now=System.currentTimeMillis();
        Quote w=wiki.get(itemId);
        return wikiRefreshed>0 && now-wikiRefreshed<=120_000 && w!=null && w.fresh(now/1000,maxAge)?w:null;
    }

    public static Quote marketQuote(int itemId) { return marketQuote(itemId,DEFAULT_MAX_AGE_SECONDS); }

    /** Exact item-name lookup for quest offers; never price a different search result. */
    public static Quote marketQuote(String exactName) {
        return marketQuote(exactName,PriceSource.FLIPPING_COPILOT);
    }

    public static Quote marketQuote(String exactName,PriceSource source) {
        if (exactName==null || exactName.isBlank() || Microbot.getItemManager()==null) return null;
        try {
            java.util.List<ItemPrice> matches=Microbot.getItemManager().search(exactName);
            if (matches!=null) for (ItemPrice item:matches)
                if (item!=null && exactName.equalsIgnoreCase(item.getName())) return marketQuote(item.getId(),source);
        } catch (RuntimeException ignored) { }
        return null;
    }

    /** Raw trade sides are unchanged: buy=recent high, sell=recent low.
     * Passive orders use the opposite side. Move toward the crossing price,
     * but never exceed the observed spread due to rounding or retry count.
     */
    public static int passiveBuy(int low, int high, int markupPercent, int retry) {
        if (low <= 0 || high < low) return -1;
        long pct = Math.min(100L, Math.max(0L, markupPercent) + 2L * Math.max(0, retry));
        return (int)Math.min(high, (low * (100L + pct) + 99L) / 100L);
    }

    public static int passiveSell(int low, int high, int discountPercent, int retry) {
        if (low <= 0 || high < low) return -1;
        long pct = Math.min(100L, Math.max(0L, discountPercent) + 2L * Math.max(0, retry));
        return (int)Math.max(low, high * (100L - pct) / 100L);
    }

    /** Reference values have no observed spread. Explicit offsets and bounded retry
     * increments modify the guide anchor instead of inventing a high/low pair.
     * Consumer profit and budget gates still determine whether to submit.
     */
    public static int passiveBuy(Quote quote, int markup, int retry) {
        if (quote == null) return -1;
        if (!quote.isReference()) return passiveBuy(quote.sell,quote.buy,markup,retry);
        if (quote.buy <= 0 || quote.buy != quote.sell) return -1;
        long pct = Math.min(100L,Math.max(0L,markup)+2L*Math.max(0,retry));
        return (int)Math.min(Integer.MAX_VALUE,(quote.buy*(100L+pct)+99L)/100L);
    }

    public static int passiveSell(Quote quote, int discount, int retry) {
        if (quote == null) return -1;
        if (!quote.isReference()) return passiveSell(quote.sell,quote.buy,discount,retry);
        if (quote.buy <= 0 || quote.buy != quote.sell) return -1;
        long pct = Math.min(100L,Math.max(0L,discount)+2L*Math.max(0,retry));
        return (int)Math.max(1L,quote.sell*(100L-pct)/100L);
    }

    public static int passiveBuy(Quote quote) { return passiveBuy(quote,0,0); }
    public static int passiveSell(Quote quote) { return passiveSell(quote,0,0); }

    /** Explicitly passive offer targets, including the existing Microbot fallback.
     * Do not use this method for instant liquidation/account valuation.
     */
    public static WikiPrice passiveRealTimePrices(int itemId) {
        WikiPrice market = realTimePrices(itemId);
        if (market == null || market.sellPrice <= 0 || market.buyPrice < market.sellPrice) return null;
        return new WikiPrice(market.sellPrice, market.buyPrice, 0);
    }

    public static WikiPrice realTimePrices(int itemId,PriceSource source) {
        Quote quote=marketQuote(itemId,source);
        return quote==null?null:new WikiPrice(quote.buy,quote.sell,0);
    }

    public static WikiPrice passiveRealTimePrices(int itemId,PriceSource source) {
        Quote quote=marketQuote(itemId,source);
        return quote==null?null:new WikiPrice(quote.sell,quote.buy,0);
    }

    /** Preserve Microbot's existing fallback for callers that already use it. */
    public static WikiPrice realTimePrices(int itemId) {
        Quote q=marketQuote(itemId);
        return q!=null?new WikiPrice(q.buy,q.sell,0):Rs2GrandExchange.getRealTimePrices(itemId);
    }
}
