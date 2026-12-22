package net.runelite.client.plugins.microbot.kspsupport;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

public final class KspGePricesRegression {
    private static byte[] concat(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] part : parts) out.write(part, 0, part.length);
        return out.toByteArray();
    }

    private static byte[] varint(long value) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        while ((value & ~127L) != 0) {
            out.write((int) (value & 127) | 128);
            value >>>= 7;
        }
        out.write((int) value);
        return out.toByteArray();
    }

    private static byte[] integer(int field, long value) {
        return concat(varint(field << 3), varint(value));
    }

    private static byte[] bytes(int field, byte[] value) {
        return concat(varint((field << 3) | 2), varint(value.length), value);
    }

    private static long zigzag(long value) { return (value << 1) ^ (value >> 63); }

    private static byte[] column(int field, long... values) {
        ByteArrayOutputStream packed = new ByteArrayOutputStream();
        for (int i = 1; i < values.length; i++) {
            byte[] delta = varint(zigzag(values[i] - values[i - 1]));
            packed.write(delta, 0, delta.length);
        }
        return bytes(field, concat(integer(1, zigzag(values[0])), bytes(2, packed.toByteArray())));
    }

    private static byte[] snapshot(long now) {
        byte[] columns = concat(integer(1, 3), column(2, 100, 103, 101),
                bytes(3, "ignored item metadata".getBytes(StandardCharsets.UTF_8)),
                column(6, 125, 250, 8_473_666_666L), column(7, 100, 200, 40),
                column(8, now - 7, now - 9, now - 8), column(9, now - 10, now - 5, now - 3));
        return bytes(1, concat(bytes(1, columns), bytes(2, integer(1, now))));
    }

    private static byte[] update(long now) {
        byte[] patch = concat(integer(1, 100), integer(8, 105), integer(10, now - 1));
        byte[] clear = concat(integer(1, 103), integer(7, 0));
        return bytes(2, concat(bytes(1, patch), bytes(1, clear), bytes(2, integer(1, now))));
    }

    private static byte[] framed(byte[] value) { return concat(varint(value.length), value); }

    private interface Checked { void run() throws IOException; }

    private static void rejected(Checked action) throws IOException {
        try {
            action.run();
            throw new AssertionError("Malformed Copilot message accepted");
        } catch (IOException expected) {
            assert expected.getMessage().contains("Copilot protocol");
        }
    }

    private static void protocol() throws IOException {
        long now = 1_800_000_000L;
        byte[] initial = snapshot(now);
        var first = KspCopilotMarketProtocol.decode(initial, null);
        assert first.prices.size() == 3 && first.serverTime == now;
        var price = first.prices.get(100);
        assert price.low == 100 && price.high == 125;
        assert price.lowTime == now - 10 && price.highTime == now - 7;
        assert price.valid(now) && first.prices.get(103).valid(now);
        assert KspGePrices.copilot(first.prices.get(101),now,30)==null : "64-bit prices outside OSRS integer range";
        assert !new KspCopilotMarketProtocol.Price(100, 125, now + 1, now).valid(now);
        assert !new KspCopilotMarketProtocol.Price(125, 100, now, now).valid(now);
        assert first.fresh(now + 180) && !first.fresh(now + 181);
        assert !first.fresh(now - 1);
        assert KspCopilotMarketProtocol.decode(new byte[0], first) == first;
        var second = KspCopilotMarketProtocol.decode(update(now + 1), first);
        var changed = second.prices.get(100);
        assert changed.low == 105 && changed.high == 125;
        assert changed.lowTime == now && changed.highTime == now - 7;
        assert first.prices.get(100).low == 100 : "Original snapshot must be immutable";
        assert !second.prices.get(103).valid(now + 1) : "Explicit zero invalidates a price";
        rejected(() -> KspCopilotMarketProtocol.decode(update(now), null));
        rejected(() -> KspCopilotMarketProtocol.decode(update(now - 1), first));
        rejected(() -> KspCopilotMarketProtocol.decode(Arrays.copyOf(initial, initial.length - 1), null));
        rejected(() -> KspCopilotMarketProtocol.decode(new byte[]{0}, null));
        rejected(() -> KspCopilotMarketProtocol.decode(bytes(1, bytes(1, integer(1, 50001))), null));

        // Multiple messages, empty heartbeat and variable-length prefixes fragmented byte by byte.
        byte[] stream = concat(framed(initial), framed(new byte[0]), framed(update(now + 1)));
        KspCopilotMarketProtocol.Framer framer = new KspCopilotMarketProtocol.Framer();
        var result = new AtomicReference<KspCopilotMarketProtocol.Snapshot>();
        AtomicInteger frames = new AtomicInteger();
        for (byte b : stream) framer.accept(ByteBuffer.wrap(new byte[]{b}), frame -> {
            result.set(KspCopilotMarketProtocol.decode(frame, result.get()));
            frames.incrementAndGet();
        });
        assert frames.get() == 3 && !framer.incomplete();
        assert result.get().prices.get(100).low == 105;
        rejected(() -> new KspCopilotMarketProtocol.Framer().accept(
                ByteBuffer.wrap(varint(KspCopilotMarketProtocol.MAX_FRAME + 1L)), ignored -> {}));
        var truncated = new KspCopilotMarketProtocol.Framer();
        truncated.accept(ByteBuffer.wrap(new byte[]{10, 0}), ignored -> {});
        assert truncated.incomplete();
    }

    private static void await(BooleanSupplier condition) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(8);
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() - deadline >= 0) throw new AssertionError("Timed out waiting for stream");
            Thread.sleep(20);
        }
    }

    private static void headers(HttpExchange request) throws IOException {
        assert request.getRequestMethod().equals("POST");
        assert request.getRequestHeaders().getFirst("Authorization") == null;
        assert request.getRequestHeaders().getFirst("Cookie") == null;
        assert "application/x-protobuf".equals(request.getRequestHeaders().getFirst("Content-Type"));
        assert "application/x-protobuf".equals(request.getRequestHeaders().getFirst("Accept"));
        assert Arrays.equals(request.getRequestBody().readAllBytes(), new byte[]{8, 1});
    }

    private static void transport() throws Exception {
        long now = System.currentTimeMillis() / 1000;
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        ExecutorService workers = Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r, "copilot-test-http");
            t.setDaemon(true);
            return t;
        });
        server.setExecutor(workers);
        var received = new AtomicInteger();
        var deniedRequests = new AtomicInteger();
        var limitedRequests = new AtomicInteger();
        var serverError = new AtomicReference<Throwable>();
        var next = new CountDownLatch(1);
        var done = new CountDownLatch(1);
        var eof = new CountDownLatch(1);
        server.createContext("/prices", request -> {
            received.incrementAndGet();
            try {
                headers(request);
                request.getResponseHeaders().set("Content-Type", "application/x-protobuf");
                request.sendResponseHeaders(200, 0);
                try (OutputStream out = request.getResponseBody()) {
                    byte[] data = framed(snapshot(now));
                    out.write(data, 0, 1);
                    out.flush();
                    out.write(data, 1, data.length - 1);
                    out.flush();
                    if (next.await(10, TimeUnit.SECONDS)) {
                        out.write(framed(update(now + 1)));
                        out.flush();
                    }
                    done.await(10, TimeUnit.SECONDS);
                }
            } catch (IOException expectedOnCancel) {
                if (received.get() == 0) serverError.set(expectedOnCancel);
            } catch (Throwable failure) {
                serverError.set(failure);
            } finally {
                request.close();
                eof.countDown();
            }
        });
        server.createContext("/denied", request -> {
            deniedRequests.incrementAndGet();
            request.sendResponseHeaders(403, -1);
            request.close();
        });
        server.createContext("/limited", request -> {
            limitedRequests.incrementAndGet();
            request.getResponseHeaders().set("Retry-After", "120");
            request.sendResponseHeaders(429, -1);
            request.close();
        });
        server.start();
        String base = "http://127.0.0.1:" + server.getAddress().getPort();
        try (var feed = new KspCopilotPriceFeed(URI.create(base + "/prices"));
             var denied = new KspCopilotPriceFeed(URI.create(base + "/denied"));
             var limited = new KspCopilotPriceFeed(URI.create(base + "/limited"))) {
            feed.tick(false);
            assert received.get() == 0 && feed.current(now) == null;
            feed.tick(true);
            await(() -> feed.current(now) != null);
            var view = feed.current(now);
            assert view.snapshot.prices.get(100).high == 125;
            assert feed.ready(view.connection, now);
            for (int i = 0; i < 10; i++) feed.tick(true);
            assert received.get() == 1;
            next.countDown();
            await(() -> feed.current(now + 1) != null
                    && feed.current(now + 1).snapshot.prices.get(100).low == 105);
            assert feed.current(now + 181) != null && feed.current(now + 182) == null;
            done.countDown();
            assert eof.await(8, TimeUnit.SECONDS);
            await(() -> feed.current(now + 1) == null);
            assert !feed.ready(view.connection, now + 1);
            feed.tick(false);
            assert feed.status(now).equals("Not selected") && feed.current(now) == null;

            denied.tick(true);
            await(() -> denied.status(now).startsWith("Access denied"));
            for (int i = 0; i < 10; i++) denied.tick(true);
            assert deniedRequests.get() == 1 && denied.current(now) == null;
            limited.tick(true);
            await(() -> limited.status(now).contains("Reconnecting in 120s"));
            for (int i = 0; i < 10; i++) limited.tick(true);
            assert limitedRequests.get() == 1 && limited.current(now) == null;
            assert serverError.get() == null : serverError.get();
        } finally {
            next.countDown();
            done.countDown();
            server.stop(0);
            workers.shutdownNow();
        }
    }

    private static void quotePolicy() throws IOException {
        long now=1_800_000_000L;
        KspCopilotMarketProtocol.Snapshot decoded=KspCopilotMarketProtocol.decode(snapshot(now),null);
        KspGePrices.Quote quote=KspGePrices.copilot(decoded.prices.get(100),now,30);
        assert quote!=null && quote.buy==125 && quote.sell==100 && quote.source==KspGePrices.Source.COPILOT;
        assert KspGePrices.passiveBuy(quote)==100;
        assert KspGePrices.passiveSell(quote)==125;
        assert KspGePrices.passiveBuy(100,125,0,0)==100;
        assert KspGePrices.passiveSell(100,125,0,0)==125;
        assert KspGePrices.passiveBuy(100,125,1,1)==103;
        assert KspGePrices.passiveSell(100,125,1,1)==121;
        assert KspGePrices.passiveBuy(100,101,20,5)==101;
        assert KspGePrices.passiveSell(100,101,20,5)==100;
        assert KspGePrices.passiveBuy(100,100,0,5)==100;
        assert KspGePrices.passiveSell(100,100,0,5)==100;
        assert KspGePrices.passiveBuy(0,100,0,0)==-1;
        assert KspGePrices.passiveSell(101,100,0,0)==-1;
        assert KspGePrices.passiveBuy(Integer.MAX_VALUE-1,Integer.MAX_VALUE,Integer.MAX_VALUE,Integer.MAX_VALUE)==Integer.MAX_VALUE;
        assert KspGePrices.passiveSell(Integer.MAX_VALUE-1,Integer.MAX_VALUE,Integer.MAX_VALUE,Integer.MAX_VALUE)==Integer.MAX_VALUE-1;
        for(int retry=0;retry<5;retry++) {
            assert KspGePrices.passiveBuy(17,35,0,retry+1)>=KspGePrices.passiveBuy(17,35,0,retry);
            assert KspGePrices.passiveSell(17,35,0,retry+1)<=KspGePrices.passiveSell(17,35,0,retry);
        }

        assert KspGePrices.copilot(decoded.prices.get(100),now,5)==null : "stale side";
        assert KspGePrices.copilot(decoded.prices.get(101),now,30)==null : "overflow";
        assert KspGePrices.copilot(decoded.prices.get(999),now,30)==null;
        String valid="{\"data\":{\"100\":{\"high\":125,\"low\":100,\"highTime\":"+now+",\"lowTime\":"+now+"}}}";
        KspGePrices.Quote wiki=KspGePrices.parseWiki(valid,now).get(100);
        assert wiki!=null && wiki.source==KspGePrices.Source.WIKI && wiki.buy==125 && wiki.sell==100;
        assert wiki.fresh(now,30) && !wiki.fresh(now+31,30) && !wiki.fresh(now-1,30);
        assert KspGePrices.parseWiki(valid.replace("125","50"),now).isEmpty() : "inverted price";
        assert KspGePrices.parseWiki(valid.replace("125","2147483648"),now).isEmpty() : "overflow";
        assert KspGePrices.parseWiki(valid.replace("125","null"),now).isEmpty() : "missing side";
    }

    private static void sourceSelection() {
        long now = System.currentTimeMillis() / 1000;
        var copilot = new KspGePrices.Quote(120, 100, now, now, KspGePrices.Source.COPILOT);
        var wiki = new KspGePrices.Quote(130, 110, now, now, KspGePrices.Source.WIKI);
        var auto = KspGePrices.PriceSource.FLIPPING_COPILOT;
        var onlyCopilot = KspGePrices.PriceSource.COPILOT_ONLY;
        var onlyWiki = KspGePrices.PriceSource.OSRS_WIKI;
        java.util.function.Supplier<KspGePrices.Quote> forbidden = () -> {
            throw new AssertionError("Unselected market provider called");
        };
        assert KspGePrices.selected(null) == auto;
        assert KspGePrices.choose(auto, () -> copilot, forbidden) == copilot;
        assert KspGePrices.choose(null, () -> copilot, forbidden) == copilot;
        assert KspGePrices.choose(auto, () -> null, () -> wiki) == wiki;
        assert KspGePrices.choose(auto, () -> null, () -> null) == null;
        assert KspGePrices.choose(onlyCopilot, () -> copilot, forbidden) == copilot;
        assert KspGePrices.choose(onlyCopilot, () -> null, forbidden) == null;
        assert KspGePrices.choose(onlyWiki, forbidden, () -> wiki) == wiki;
        assert KspGePrices.choose(onlyWiki, forbidden, () -> null) == null;
    }

    private static void referenceSources() {
        long now = System.currentTimeMillis()/1000;
        var row = new net.runelite.http.api.item.ItemPrice();
        row.setId(100); row.setName("Example"); row.setPrice(150); row.setWikiPrice(220);
        var missing = new net.runelite.http.api.item.ItemPrice();
        missing.setId(101); missing.setPrice(10); missing.setWikiPrice(0);
        var overflow = new net.runelite.http.api.item.ItemPrice();
        overflow.setId(102); overflow.setPrice((long)Integer.MAX_VALUE+1); overflow.setWikiPrice(-1);
        var rows=java.util.Arrays.asList(row,missing,overflow,null);
        var guide=KspGePrices.referenceQuotes(rows,now,KspGePrices.Source.GE_GUIDE);
        var rl=KspGePrices.referenceQuotes(rows,now,KspGePrices.Source.RUNELITE);
        assert guide.size()==2 && guide.get(100).buy==150 && guide.get(100).sell==150;
        assert rl.size()==1 && rl.get(100).buy==220 && rl.get(100).sell==220;
        assert guide.get(100).isReference() && rl.get(100).isReference();
        assert guide.get(100).fresh(now,30) && !guide.get(100).fresh(now+31,30);
        assert KspGePrices.passiveBuy(guide.get(100),5,0)==158;
        assert KspGePrices.passiveSell(guide.get(100),5,0)==142;
        assert KspGePrices.passiveBuy(guide.get(100),0,1)==153;
        assert KspGePrices.passiveSell(guide.get(100),0,1)==147;
        assert KspGePrices.passiveBuy(rl.get(100),0,0)==220;
        var g=KspGePrices.PriceSource.GE_GUIDE; var r=KspGePrices.PriceSource.RUNELITE;
        java.util.function.Supplier<KspGePrices.Quote> forbidden=() -> { throw new AssertionError("Unselected source"); };
        assert KspGePrices.choose(g,forbidden,forbidden,()->guide.get(100),forbidden)==guide.get(100);
        assert KspGePrices.choose(r,forbidden,forbidden,forbidden,()->rl.get(100))==rl.get(100);
        assert KspGePrices.choose(r,forbidden,forbidden,forbidden,()->null)==null;
        assert KspGePrices.choose(g,forbidden,forbidden,()->null,forbidden)==null;
        assert KspGePrices.choose(KspGePrices.PriceSource.FLIPPING_COPILOT,()->null,()->null,forbidden,forbidden)==null;
        assert g.accepts(KspGePrices.Source.GE_GUIDE) && !g.accepts(KspGePrices.Source.RUNELITE);
        assert r.accepts(KspGePrices.Source.RUNELITE) && !r.accepts(KspGePrices.Source.GE_GUIDE);
        assert KspGePrices.passiveBuy(new KspGePrices.Quote(120,100,now,now,KspGePrices.Source.WIKI),5,10)==120;
    }

    public static void main(String[] args) throws Exception {
        sourceSelection();
        referenceSources();
        quotePolicy();
        protocol();
        transport();
        System.out.println("Copilot public protocol, fragmented stream, sparse updates, price bounds, credential-free HTTP and failure handling passed");
    }
}
