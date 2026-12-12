package net.runelite.client.plugins.microbot.kspstandaloneflipper;
import com.google.gson.*;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
final class StandaloneFlipperMarket implements AutoCloseable {
    private static final Logger LOG=LoggerFactory.getLogger(StandaloneFlipperMarket.class);
    private static final String BASE="https://prices.runescape.wiki/api/v1/osrs/";
    private final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final ScheduledExecutorService executor=Executors.newSingleThreadScheduledExecutor(r->{Thread t=new Thread(r,"ksp-standalone-market");t.setDaemon(true);return t;});
    private volatile Map<Integer,Quote> quotes=Collections.emptyMap();
    private volatile long updated;
    private volatile String marketStatus="Waiting for first download";
    String status(){return updated>0&&ageSeconds()>180?"Stale - "+marketStatus:marketStatus;}
    long ageSeconds(){return updated==0?-1:Math.max(0,(System.currentTimeMillis()-updated)/1000);}
    private JsonArray mapping;
    private long mappingAt;
    static final class Quote {
        final int id,low,high,limit,volume; final String name; final boolean members; final long lowTime,highTime;
        Quote(int id,String name,boolean members,int limit,int low,int high,int volume,long lowTime,long highTime){this.id=id;this.name=name;this.members=members;this.limit=limit;this.low=low;this.high=high;this.volume=volume;this.lowTime=lowTime;this.highTime=highTime;}
    }
    void start(){LOG.info("Standalone Flipper | market worker started, refresh=60s");executor.scheduleWithFixedDelay(this::refresh,0,60,TimeUnit.SECONDS);}
    Collection<Quote> quotes(){return System.currentTimeMillis()-updated<=180000?quotes.values():Collections.emptyList();}
    Quote quote(int id){return System.currentTimeMillis()-updated<=180000?quotes.get(id):null;}
    private JsonElement fetch(String path)throws Exception{
        marketStatus="Downloading "+path;
        long started=System.nanoTime();
        HttpRequest req=HttpRequest.newBuilder(URI.create(BASE+path)).header("User-Agent","KSP-Standalone-Flipper/1.0 (github.com/KSPOG/ksppluginsrelease)").timeout(Duration.ofSeconds(12)).GET().build();
        HttpResponse<String> res=http.send(req,HttpResponse.BodyHandlers.ofString());
        LOG.info("Standalone Flipper | market endpoint={} HTTP={} elapsedMs={} responseChars={}",path,res.statusCode(),TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-started),res.body().length());
        if(res.statusCode()!=200)throw new IllegalStateException(path+" HTTP "+res.statusCode());
        return new JsonParser().parse(res.body());
    }
    private static int num(JsonObject o,String key){return o.has(key)&&!o.get(key).isJsonNull()?o.get(key).getAsInt():0;}
    private void refresh(){
        try{
            long now=System.currentTimeMillis();
            if(mapping==null||now-mappingAt>21600000){mapping=fetch("mapping").getAsJsonArray();mappingAt=now;}
            JsonObject latest=fetch("latest").getAsJsonObject().getAsJsonObject("data");
            JsonObject hourly=fetch("1h").getAsJsonObject().getAsJsonObject("data");
            Map<Integer,Quote> next=new HashMap<>();
            for(JsonElement e:mapping){
                JsonObject m=e.getAsJsonObject();int id=num(m,"id"),limit=num(m,"limit");
                if(id<=0||limit<=0||!latest.has(""+id)||!hourly.has(""+id))continue;
                JsonObject p=latest.getAsJsonObject(""+id),v=hourly.getAsJsonObject(""+id);
                int low=num(p,"low"),high=num(p,"high"),volume=Math.min(num(v,"highPriceVolume"),num(v,"lowPriceVolume"));
                if(low<=0||high<=low||volume<=0)continue;
                next.put(id,new Quote(id,m.get("name").getAsString(),m.get("members").getAsBoolean(),limit,low,high,volume,num(p,"lowTime"),num(p,"highTime")));
            }
            if(next.isEmpty())throw new IllegalStateException("Empty market snapshot");
            quotes=Collections.unmodifiableMap(next);updated=System.currentTimeMillis();marketStatus="Ready";
            LOG.info("Standalone Flipper | market ready mapping={} latest={} hourly={} usableQuotes={} elapsedMs={}",mapping.size(),latest.size(),hourly.size(),next.size(),updated-now);
        }catch(Exception ex){if(ex instanceof InterruptedException)Thread.currentThread().interrupt();else {marketStatus="Download failed";LOG.warn("Standalone Flipper | market refresh failed; retainedQuotes={} ageSeconds={}",quotes.size(),ageSeconds(),ex);}}
    }
    @Override public void close(){executor.shutdownNow();}
}
