package net.runelite.client.plugins.microbot.kspsmartenchant;

import net.runelite.client.plugins.microbot.kspsupport.KspGePrices;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.runelite.client.plugins.microbot.util.magic.Runes;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

final class EnchantPriceService {
    private static final Logger LOG = LoggerFactory.getLogger(EnchantPriceService.class);
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
    private Map<Integer, Price> snapshot = Collections.emptyMap();
    private long refreshed, retryAfter;

    void refresh() {
        KspGePrices.copilotAvailable();
        long now = System.currentTimeMillis();
        if (now < retryAfter) return;
        retryAfter = now + 15_000;
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create("https://prices.runescape.wiki/api/v1/osrs/latest"))
                .timeout(Duration.ofSeconds(6)).header("User-Agent", "KSP-Smart-Enchant/" + KspSmartEnchantPlugin.VERSION + " (KSPOG)")
                .GET().build();
            HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) throw new IllegalStateException("HTTP " + response.statusCode());
            JsonObject data = new JsonParser().parse(response.body()).getAsJsonObject().getAsJsonObject("data");
            Map<Integer, Price> fresh = new HashMap<>();
            for (Map.Entry<String,JsonElement> row : data.entrySet()) {
                try {
                    JsonObject p = row.getValue().getAsJsonObject();
                    fresh.put(Integer.parseInt(row.getKey()),
                        new Price(value(p,"high"), value(p,"low"), value(p,"highTime"), value(p,"lowTime")));
                } catch (RuntimeException ignored) { }
            }
            if (fresh.isEmpty()) throw new IllegalStateException("Empty price snapshot");
            snapshot = Collections.unmodifiableMap(fresh);
            refreshed = System.currentTimeMillis();
            retryAfter = refreshed + 60_000;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            LOG.warn("KSP Smart Enchant price update failed: {}", e.getMessage());
        }
    }

    boolean available() { return KspGePrices.copilotAvailable() || wikiAvailable(); }
    private boolean wikiAvailable() { return refreshed > 0 && System.currentTimeMillis()-refreshed <= 120_000; }

    int buy(int id, KspSmartEnchantConfig c) {
        KspGePrices.Quote live=KspGePrices.copilotQuote(id,c.quoteMaxAge()*60L);
        Price p = live!=null ? new Price(live.buy,live.sell,live.buyTime,live.sellTime) : wikiAvailable() ? snapshot.get(id) : null;
        return !usable(p,c) ? -1 : KspGePrices.passiveBuy((int)p.low,(int)p.high,c.buyMarkup(),0);
    }

    int sell(int id, KspSmartEnchantConfig c) {
        KspGePrices.Quote live=KspGePrices.copilotQuote(id,c.quoteMaxAge()*60L);
        Price p = live!=null ? new Price(live.buy,live.sell,live.buyTime,live.sellTime) : wikiAvailable() ? snapshot.get(id) : null;
        return !usable(p,c) ? -1 : KspGePrices.passiveSell((int)p.low,(int)p.high,c.sellDiscount(),0);
    }

    int crossingPrice(int id,KspSmartEnchantConfig c,boolean buying) {
        KspGePrices.Quote live=KspGePrices.copilotQuote(id,c.quoteMaxAge()*60L);
        Price p=live!=null?new Price(live.buy,live.sell,live.buyTime,live.sellTime):wikiAvailable()?snapshot.get(id):null;
        return !usable(p,c)?-1:(int)(buying?p.high:p.low);
    }

    private boolean usable(Price p,KspSmartEnchantConfig c) {
        return p!=null && p.high>=p.low && fresh(p.high,p.highTime,c) && fresh(p.low,p.lowTime,c);
    }

    EnchantQuote quote(EnchantRecipe r, int staffId, KspSmartEnchantConfig c) {
        Map<Integer,Integer> needed = new LinkedHashMap<>();
        needed.put(r.inputId, 1);
        for (Map.Entry<Runes,Integer> rune : r.tier.paidRunes(staffId).entrySet())
            needed.put(rune.getKey().getItemId(), rune.getValue());
        Map<Integer,Integer> buys = new LinkedHashMap<>();
        for (int id : needed.keySet()) {
            int price = buy(id,c);
            if (price <= 0) return null;
            buys.put(id,price);
        }
        int sellPrice = sell(r.outputId,c);
        return sellPrice > 0 ? new EnchantQuote(r,staffId,needed,buys,sellPrice,c.bankOverhead(),c.activeCasting()) : null;
    }

    private boolean fresh(long price,long timestamp,KspSmartEnchantConfig c) {
        long now=System.currentTimeMillis()/1000;
        return price>0 && price<=Integer.MAX_VALUE && timestamp>0 && timestamp<=now+60 && now-timestamp<=c.quoteMaxAge()*60L;
    }
    private static long value(JsonObject p,String key) {
        JsonElement v=p.get(key); return v==null||v.isJsonNull()?0:v.getAsLong();
    }
    private static final class Price {
        final long high,low,highTime,lowTime;
        Price(long h,long l,long ht,long lt) { high=h;low=l;highTime=ht;lowTime=lt; }
    }
}
