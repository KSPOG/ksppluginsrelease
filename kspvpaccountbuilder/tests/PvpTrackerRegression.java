package net.runelite.client.plugins.microbot.kspvpaccountbuilder;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import com.google.inject.Guice;
import com.google.inject.Injector;
import net.runelite.api.Skill;
import net.runelite.client.plugins.xptracker.XpTrackerPlugin;
import net.runelite.client.plugins.xptracker.XpTrackerService;
import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicInteger;
import net.runelite.api.Item;
import net.runelite.api.ItemComposition;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import com.google.gson.JsonParser;
import java.util.HashSet;
import java.util.Set;

/** Tests real loopback transport without accessing the game client. */
public final class PvpTrackerRegression {
    private static int assertions;
    private static void check(boolean ok,String name){assertions++;if(!ok)throw new AssertionError(name);}
    public static void main(String[] args) throws Exception {
        testItems();
        testQuestJournal();
        testXpRates();
        byte[] source=Files.readAllBytes(Path.of("kspvpaccountbuilder/tracker/KSP-PvP-Progress-Tracker.html"));
        check(Arrays.equals(source,PvpTrackerPage.bytes()),"embedded HTML exactly matches standalone tracker");
        HttpClient client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
        try(PvpTrackerBridge bridge=new PvpTrackerBridge(0)){
            URI page=bridge.browserUri();String token=page.getFragment().substring("token=".length());
            String base="http://127.0.0.1:"+bridge.port();String auth="Bearer "+token;
            check(token.matches("[A-Za-z0-9_-]{43}"),"256-bit URL-safe session token");
            HttpResponse<byte[]> html=client.send(HttpRequest.newBuilder(URI.create(base+"/")).build(),HttpResponse.BodyHandlers.ofByteArray());
            check(html.statusCode()==200&&Arrays.equals(html.body(),source),"same-origin local page served");
            check(html.headers().firstValue("Content-Security-Policy").orElse("").contains("frame-ancestors 'none'"),"framing restricted");
            check(html.headers().firstValue("Cache-Control").orElse("").equals("no-store"),"responses not cached");
            URI snapshot=URI.create(base+"/api/snapshot");
            check(get(client,snapshot,null,null,null).statusCode()==401,"no token, no data");
            check(get(client,snapshot,"Bearer wrong",null,null).statusCode()==401,"invalid token denied");
            check(get(client,snapshot,auth,"https://example.com","cross-site").statusCode()==403,"cross-origin request denied even with token");
            check(get(client,snapshot,auth,null,"same-site").statusCode()==403,"same-site different origin denied");
            check(get(client,snapshot,auth,"null",null).statusCode()==403,"file-origin API disallowed; use hosted page");
            check(get(client,snapshot,auth,null,"same-origin").body().contains("\"loggedIn\":false"),"waiting state before capture");
            String payload="{\"version\":1,\"loggedIn\":true,\"skills\":{\"strength\":{\"level\":40,\"xp\":37224}},\"xpRates\":{\"strength\":48000}}";
            bridge.publish(payload,System.currentTimeMillis());
            check(get(client,snapshot,auth,base,"same-origin").body().equals(payload),"authenticated exact immutable snapshot");
            check(get(client,snapshot,auth,null,"same-origin").headers().firstValue("Access-Control-Allow-Origin").isEmpty(),"no cross-origin permission");
            check(get(client,URI.create(base+"/api/snapshot?token="+token),auth,null,null).statusCode()==404,"no URL-token endpoint");
            check(client.send(HttpRequest.newBuilder(snapshot).header("Authorization",auth).POST(HttpRequest.BodyPublishers.ofString("{}" )).build(),HttpResponse.BodyHandlers.ofString()).statusCode()==405,"write requests rejected");
            check(get(client,URI.create(base+"/api/action"),auth,null,null).statusCode()==404,"no action endpoint");
            check(rawHost(bridge.port(),"example.com").contains("403"),"DNS rebinding Host header denied");
            bridge.publish(payload,System.currentTimeMillis()-13000);check(get(client,snapshot,auth,null,null).body().contains("\"loggedIn\":false"),"stale snapshot discarded");
            bridge.publish(payload,System.currentTimeMillis());bridge.clear();check(get(client,snapshot,auth,null,null).body().contains("\"loggedIn\":false"),"account logout clears snapshot");
        }
        System.out.println("PvP live tracker regression passed: "+assertions+" assertions");
    }
    private static void testXpRates() throws Exception {
        Map<String,Integer> skills=Map.of("strength",50,"ranged",46,"magic",8,"attack",1,"overall",100,"hitpoints",40);
        XpTrackerService service=(XpTrackerService)Proxy.newProxyInstance(XpTrackerService.class.getClassLoader(),
            new Class<?>[]{XpTrackerService.class},(proxy,method,args)->{
                if(!"getXpHr".equals(method.getName()))throw new AssertionError("Unexpected tracker operation "+method.getName());
                Skill skill=(Skill)args[0];
                if(skill==Skill.STRENGTH)return 48000;
                if(skill==Skill.RANGED)return 0;
                if(skill==Skill.MAGIC)throw new IllegalStateException("rate unavailable");
                if(skill==Skill.ATTACK)return -1;
                if(skill==Skill.HITPOINTS)return 16000;
                throw new AssertionError("Unobserved or synthetic skill requested: "+skill);
            });
        Map<String,Integer> rates=PvpTrackerXpRates.read(service,skills);
        check(rates.equals(Map.of("strength",48000,"ranged",0,"hitpoints",16000)),"exact client rates; zero distinct from unknown, bad individual samples omitted");
        check(PvpTrackerXpRates.read(null,skills).isEmpty(),"disabled service has no rates");
        check(PvpTrackerXpRates.resolve(null)==null,"missing injector is harmless");
        check(PvpTrackerXpRates.resolve(Guice.createInjector())==null,"no binding does not create tracker");
        check(PvpTrackerXpRates.resolve(Guice.createInjector(b->b.bind(XpTrackerService.class).toProvider(()->service)))==service,"existing public service binding");
        // Exercise the real 2.6.74 injected implementation binding, without starting the client.
        XpTrackerPlugin tracker=new XpTrackerPlugin();
        Class<?> implementation=Class.forName("net.runelite.client.plugins.xptracker.XpTrackerServiceImpl");
        Injector child=Guice.createInjector().createChildInjector(b->b.bind(XpTrackerPlugin.class).toProvider(()->tracker));
        check(PvpTrackerXpRates.resolve(child)==null,"no implementation binding before injection");
        Object actual=child.getInstance(implementation);
        check(actual instanceof XpTrackerService,"actual client implementation provides the interface");
        check(PvpTrackerXpRates.resolve(child)!=null,"actual core tracker implementation binding resolved");
    }
    private static void testQuestJournal() throws Exception {
        PvpQuestObservations journal=new PvpQuestObservations();
        AtomicInteger calls=new AtomicInteger();
        java.util.function.Function<Quest,QuestState> read=q->{calls.incrementAndGet();return q==Quest.CHILDREN_OF_THE_SUN?QuestState.FINISHED:QuestState.NOT_STARTED;};
        check(journal.states().isEmpty()&&journal.observedAt()==null,"unobserved quest journal empty");
        journal.refresh(1000,read);
        check(calls.get()<=17&&journal.states().size()<=17,"bounded first quest script batch");
        check("FINISHED".equals(journal.states().get("CHILDREN_OF_THE_SUN")),"Varlamore priority quest observed");
        int before=calls.get();journal.refresh(1100,read);
        check(calls.get()==before,"quest observation throttled across repeated refresh calls");
        for(int i=1;i<=Quest.values().length/16+1;i++)journal.refresh(1000+i*600L,read);
        check(journal.states().size()==Quest.values().length,"eventually covers every client quest");
        journal.refresh(100_000,q->{if(q==Quest.CHILDREN_OF_THE_SUN)throw new IllegalStateException();return QuestState.IN_PROGRESS;});
        check(!journal.states().containsKey("CHILDREN_OF_THE_SUN"),"unavailable quest does not masquerade as incomplete");
        journal.reset();check(journal.states().isEmpty(),"profile reset clears quest journal");
        var catalog=new JsonParser().parse(Files.readString(Path.of("kspvpaccountbuilder/tracker/quest_catalog.json"))).getAsJsonArray();
        Set<String> ids=new HashSet<>(),allowed=new HashSet<>();
        for(var element:catalog){
            var q=element.getAsJsonObject();String id=q.get("id").getAsString();
            check(ids.add(id),"unique catalog entry "+id);
            if("compatible".equals(q.get("status").getAsString())){
                allowed.add(id);
                for(String forbidden:List.of("attack","defence","prayer","hitpoints","choice"))
                    check(!q.getAsJsonObject("xp").has(forbidden),"no protected fixed reward in "+id);
                for(String forbidden:List.of("attack","defence","prayer"))
                    check(!q.getAsJsonObject("req").has(forbidden),"no protected requirement in "+id);
            }
        }
        check(ids.size()==Quest.values().length&&Arrays.stream(Quest.values()).allMatch(q->ids.contains(q.name())),"complete client Quest enum coverage");
        for(var element:catalog){var q=element.getAsJsonObject();if(!allowed.contains(q.get("id").getAsString()))continue;
            for(var p:q.getAsJsonArray("pre"))check(allowed.contains(p.getAsString()),"compatible quest has only compatible prerequisites");
        }
        for(String bad:List.of("WATERFALL_QUEST","DRAGON_SLAYER_I","THE_GRAND_TREE","SCORPION_CATCHER","COLD_WAR","PRIEST_IN_PERIL","THE_RESTLESS_GHOST","WITCHS_HOUSE","RECIPE_FOR_DISASTER__LUMBRIDGE_GUIDE"))
            check(!allowed.contains(bad),"explicit unsafe quest excluded "+bad);
        for(String good:List.of("CHILDREN_OF_THE_SUN","HORROR_FROM_THE_DEEP","TEMPLE_OF_IKOV","DEATH_TO_THE_DORGESHUUN","SHADOW_OF_THE_STORM","RECIPE_FOR_DISASTER__SKRACH_UGLOGWEE","WATCHTOWER"))
            check(allowed.contains(good),"verified safe reward quest "+good);
    }

    private static void testItems(){
        PvpTrackerItems reader=new PvpTrackerItems();
        AtomicInteger lookups=new AtomicInteger();
        java.util.function.IntFunction<ItemComposition> definitions=id->{
            lookups.incrementAndGet();
            if(id==999)return null;
            return (ItemComposition)Proxy.newProxyInstance(ItemComposition.class.getClassLoader(),new Class<?>[]{ItemComposition.class},(o,m,args)->{
                switch(m.getName()){
                    case "getMembersName":return id==2?"Steel darts":"Iron scimitar";
                    case "getName":return "Members object";
                    case "getNote":return id==2?799:-1;
                    case "isGeTradeable":return id==2;
                    default:throw new UnsupportedOperationException(m.getName());
                }
            });
        };
        check(reader.aggregate(null,definitions)==null,"unknown container not empty");
        check(reader.aggregate(new Item[0],definitions).isEmpty(),"observed empty container");
        List<PvpTrackerItems.Entry> entries=reader.aggregate(new Item[]{new Item(-1,1),new Item(100,0),null,new Item(1,1),new Item(2,120),new Item(2,80),new Item(999,3)},definitions);
        check(entries.size()==3,"ignore empty slots and zero-quantity placeholders");
        check(entries.get(1).id==2&&entries.get(1).quantity==200,"aggregate duplicate item IDs");
        check(entries.get(1).name.equals("Steel darts")&&entries.get(1).noted&&entries.get(1).geTradeable,"metadata and noted state");
        check(entries.get(0).name.equals("Iron scimitar")&&!entries.get(0).noted&&!entries.get(0).geTradeable,"unnoted and GE state");
        check(entries.get(2).name.equals("Item #999")&&entries.get(2).quantity==3&&entries.get(2).geTradeable==null,"preserve unresolved ID and quantity without false metadata");
        int before=lookups.get();
        reader.aggregate(new Item[]{new Item(1,1),new Item(2,2),new Item(999,1)},definitions);
        check(lookups.get()==before+1,"known metadata cached, missing definition retried");
        List<PvpTrackerItems.Entry> large=reader.aggregate(new Item[]{new Item(2,Integer.MAX_VALUE),new Item(2,Integer.MAX_VALUE)},definitions);
        check(large.get(0).quantity==2L*Integer.MAX_VALUE,"quantity aggregation does not overflow int");
        PvpTrackerItems.Bank bank=new PvpTrackerItems.Bank();
        check(bank.entries()==null&&bank.coins()==null&&bank.observedAt()==null,"unobserved bank not zero");
        bank.observe(entries,1234,100L);
        check(bank.entries().size()==3&&bank.coins()==1234&&bank.observedAt()==100L,"bank observation stored atomically");
        bank.observe(null,0,200L);
        check(bank.entries().size()==3&&bank.coins()==1234&&bank.observedAt()==100L,"unavailable bank does not erase last observation");
        bank.observe(List.of(),0,300L);
        check(bank.entries().isEmpty()&&bank.coins()==0&&bank.observedAt()==300L,"known empty bank replaces prior data");
        bank.reset();
        check(bank.entries()==null&&bank.coins()==null&&bank.observedAt()==null,"account reset removes bank cache");
        reader.reset();before=lookups.get();
        reader.aggregate(new Item[]{new Item(1,1)},definitions);
        check(lookups.get()==before+1,"reset clears metadata");
    }
    private static HttpResponse<String> get(HttpClient client,URI uri,String auth,String origin,String site)throws Exception{
        HttpRequest.Builder b=HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(3));if(auth!=null)b.header("Authorization",auth);if(origin!=null)b.header("Origin",origin);if(site!=null)b.header("Sec-Fetch-Site",site);return client.send(b.build(),HttpResponse.BodyHandlers.ofString());
    }
    private static String rawHost(int port,String host)throws Exception{
        try(Socket s=new Socket()){s.connect(new InetSocketAddress("127.0.0.1",port),2000);s.setSoTimeout(2000);s.getOutputStream().write(("GET / HTTP/1.1\r\nHost: "+host+"\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));return new BufferedReader(new InputStreamReader(s.getInputStream(),StandardCharsets.US_ASCII)).readLine();}
    }
}
