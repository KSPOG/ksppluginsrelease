package net.runelite.client.plugins.microbot.kspvpaccountbuilder;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Optional, read-only loopback service. No game/client APIs run on HTTP threads. */
final class PvpTrackerBridge implements AutoCloseable {
    static final int PORT = 8768;
    static final String ORIGIN = "http://127.0.0.1:" + PORT;
    private static final String HOST = "127.0.0.1:" + PORT;
    private static final String WAITING = "{\"version\":1,\"loggedIn\":false}";
    private final HttpServer server;
    private final ThreadPoolExecutor executor;
    private final String token;
    private final byte[] expectedAuthorization;
    private final byte[] html;
    private final AtomicReference<Observed> current = new AtomicReference<>();
    private volatile boolean closed;

    private static final class Observed {
        final String json; final long time;
        Observed(String json,long time){this.json=json;this.time=time;}
    }

    PvpTrackerBridge() throws IOException { this(PORT); }
    /** Ephemeral test port supported for isolated local regression tests. Production uses PORT. */
    PvpTrackerBridge(int port) throws IOException {
        html=PvpTrackerPage.bytes();
        byte[] random=new byte[32];new SecureRandom().nextBytes(random);
        token=Base64.getUrlEncoder().withoutPadding().encodeToString(random);
        expectedAuthorization=("Bearer "+token).getBytes(StandardCharsets.UTF_8);
        server=HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"),port),8);
        executor=new ThreadPoolExecutor(1,2,20,TimeUnit.SECONDS,new ArrayBlockingQueue<>(16),r->{Thread t=new Thread(r,"ksp-pvp-tracker-http");t.setDaemon(true);return t;},new ThreadPoolExecutor.AbortPolicy());
        try {
            server.createContext("/",this::handle);server.setExecutor(executor);server.start();
        } catch(RuntimeException|Error failure){server.stop(0);executor.shutdownNow();throw failure;}
    }
    int port(){return server.getAddress().getPort();}
    URI browserUri(){return URI.create("http://127.0.0.1:"+port()+"/#token="+token);}
    void publish(String json,long observedAt){if(!closed)current.set(new Observed(json,observedAt));}
    void clear(){current.set(null);}
    private String snapshot(){Observed observed=current.get();return observed==null||System.currentTimeMillis()-observed.time>12_000?WAITING:observed.json;}

    private void handle(HttpExchange exchange) throws IOException {
        try {
            String host=exchange.getRequestHeaders().getFirst("Host");
            String expectedHost=port()==PORT?HOST:"127.0.0.1:"+port();
            String origin=exchange.getRequestHeaders().getFirst("Origin");
            String fetchSite=exchange.getRequestHeaders().getFirst("Sec-Fetch-Site");
            if(!expectedHost.equals(host)||!exchange.getRemoteAddress().getAddress().isLoopbackAddress()){
                respond(exchange,403,"text/plain; charset=utf-8",bytes("Forbidden"));return;
            }
            if(!"GET".equals(exchange.getRequestMethod())){exchange.getResponseHeaders().set("Allow","GET");respond(exchange,405,"text/plain; charset=utf-8",bytes("Method not allowed"));return;}
            String path=exchange.getRequestURI().getRawPath();
            if("/".equals(path)&&exchange.getRequestURI().getRawQuery()==null){respond(exchange,200,"text/html; charset=utf-8",html);return;}
            if(!"/api/snapshot".equals(path)||exchange.getRequestURI().getRawQuery()!=null){respond(exchange,404,"text/plain; charset=utf-8",bytes("Not found"));return;}
            // Same-origin only. The session token is passed in an Authorization header, never a request URL or cookie.
            if((origin!=null&&!origin.equals("http://"+expectedHost))||(fetchSite!=null&&!"same-origin".equals(fetchSite)&&!"none".equals(fetchSite))){respond(exchange,403,"text/plain; charset=utf-8",bytes("Forbidden"));return;}
            String authorization=exchange.getRequestHeaders().getFirst("Authorization");
            if(authorization==null||!MessageDigest.isEqual(expectedAuthorization,bytes(authorization))){respond(exchange,401,"text/plain; charset=utf-8",bytes("Pairing required"));return;}
            respond(exchange,200,"application/json; charset=utf-8",bytes(snapshot()));
        } finally {exchange.close();}
    }

    private static byte[] bytes(String value){return value.getBytes(StandardCharsets.UTF_8);}
    private static void respond(HttpExchange exchange,int code,String contentType,byte[] content) throws IOException {
        exchange.getResponseHeaders().set("Content-Type",contentType);
        exchange.getResponseHeaders().set("Cache-Control","no-store");
        exchange.getResponseHeaders().set("X-Content-Type-Options","nosniff");
        exchange.getResponseHeaders().set("Referrer-Policy","no-referrer");
        exchange.getResponseHeaders().set("Cross-Origin-Resource-Policy","same-origin");
        exchange.getResponseHeaders().set("Content-Security-Policy","default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; connect-src 'self'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'");
        exchange.sendResponseHeaders(code,content.length);exchange.getResponseBody().write(content);
    }
    @Override public synchronized void close(){if(closed)return;closed=true;clear();server.stop(0);executor.shutdownNow();}
}
