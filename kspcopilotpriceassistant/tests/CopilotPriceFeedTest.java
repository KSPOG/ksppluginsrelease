package net.runelite.client.plugins.microbot.kspcopilotpriceassistant;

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

public final class CopilotPriceFeedTest {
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
        var first = CopilotMarketProtocol.decode(initial, null);
        assert first.prices.size() == 3 && first.serverTime == now;
        var price = first.prices.get(100);
        assert price.low == 100 && price.high == 125;
        assert price.lowTime == now - 10 && price.highTime == now - 7;
        assert price.valid(now) && first.prices.get(103).valid(now);
        assert first.prices.get(101).valid(now) : "Preserve 64-bit market prices; the UI input mode enforces bounds";
        assert !new CopilotMarketProtocol.Price(100, 125, now + 1, now).valid(now);
        assert !new CopilotMarketProtocol.Price(125, 100, now, now).valid(now);
        assert first.fresh(now + 180) && !first.fresh(now + 181);
        assert !first.fresh(now - 1);
        assert CopilotMarketProtocol.decode(new byte[0], first) == first;
        var second = CopilotMarketProtocol.decode(update(now + 1), first);
        var changed = second.prices.get(100);
        assert changed.low == 105 && changed.high == 125;
        assert changed.lowTime == now && changed.highTime == now - 7;
        assert first.prices.get(100).low == 100 : "Original snapshot must be immutable";
        assert !second.prices.get(103).valid(now + 1) : "Explicit zero invalidates a price";
        rejected(() -> CopilotMarketProtocol.decode(update(now), null));
        rejected(() -> CopilotMarketProtocol.decode(update(now - 1), first));
        rejected(() -> CopilotMarketProtocol.decode(Arrays.copyOf(initial, initial.length - 1), null));
        rejected(() -> CopilotMarketProtocol.decode(new byte[]{0}, null));
        rejected(() -> CopilotMarketProtocol.decode(bytes(1, bytes(1, integer(1, 50001))), null));

        // Multiple messages, empty heartbeat and variable-length prefixes fragmented byte by byte.
        byte[] stream = concat(framed(initial), framed(new byte[0]), framed(update(now + 1)));
        CopilotMarketProtocol.Framer framer = new CopilotMarketProtocol.Framer();
        var result = new AtomicReference<CopilotMarketProtocol.Snapshot>();
        AtomicInteger frames = new AtomicInteger();
        for (byte b : stream) framer.accept(ByteBuffer.wrap(new byte[]{b}), frame -> {
            result.set(CopilotMarketProtocol.decode(frame, result.get()));
            frames.incrementAndGet();
        });
        assert frames.get() == 3 && !framer.incomplete();
        assert result.get().prices.get(100).low == 105;
        rejected(() -> new CopilotMarketProtocol.Framer().accept(
                ByteBuffer.wrap(varint(CopilotMarketProtocol.MAX_FRAME + 1L)), ignored -> {}));
        var truncated = new CopilotMarketProtocol.Framer();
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
        try (var feed = new CopilotPriceFeed(URI.create(base + "/prices"));
             var denied = new CopilotPriceFeed(URI.create(base + "/denied"));
             var limited = new CopilotPriceFeed(URI.create(base + "/limited"))) {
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
            denied.tick(false);
            denied.tick(true);
            assert deniedRequests.get() == 1 && denied.status(now).startsWith("Access denied");
            limited.tick(true);
            await(() -> limited.status(now).contains("Reconnecting in 120s"));
            for (int i = 0; i < 10; i++) limited.tick(true);
            assert limitedRequests.get() == 1 && limited.current(now) == null;
            limited.tick(false);
            limited.tick(true);
            assert limitedRequests.get() == 1 && limited.current(now) == null;
            assert serverError.get() == null : serverError.get();
        } finally {
            next.countDown();
            done.countDown();
            server.stop(0);
            workers.shutdownNow();
        }
    }

    public static void main(String[] args) throws Exception {
        protocol();
        transport();
        System.out.println("Copilot public protocol, fragmented stream, sparse updates, price bounds, credential-free HTTP and failure handling passed");
    }
}

