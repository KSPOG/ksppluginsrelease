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

/** Tests real loopback transport without accessing the game client. */
public final class PvpTrackerRegression {
    private static int assertions;
    private static void check(boolean ok,String name){assertions++;if(!ok)throw new AssertionError(name);}
    public static void main(String[] args) throws Exception {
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
            String payload="{\"version\":1,\"loggedIn\":true,\"skills\":{\"strength\":{\"level\":40,\"xp\":37224}}}";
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
    private static HttpResponse<String> get(HttpClient client,URI uri,String auth,String origin,String site)throws Exception{
        HttpRequest.Builder b=HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(3));if(auth!=null)b.header("Authorization",auth);if(origin!=null)b.header("Origin",origin);if(site!=null)b.header("Sec-Fetch-Site",site);return client.send(b.build(),HttpResponse.BodyHandlers.ofString());
    }
    private static String rawHost(int port,String host)throws Exception{
        try(Socket s=new Socket()){s.connect(new InetSocketAddress("127.0.0.1",port),2000);s.setSoTimeout(2000);s.getOutputStream().write(("GET / HTTP/1.1\r\nHost: "+host+"\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));return new BufferedReader(new InputStreamReader(s.getInputStream(),StandardCharsets.US_ASCII)).readLine();}
    }
}
