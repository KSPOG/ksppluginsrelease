package net.runelite.client.plugins.microbot.kspsupport;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeUnit;

/** One public HTTP stream per selected provider. No credentials, cookies or plugin dependency. */
final class KspCopilotPriceFeed implements AutoCloseable {
    static final URI ENDPOINT = URI.create("https://api.flippingcopilot.com/v2/public/market-data/item-stats-stream");
    private static final long HEARTBEAT = TimeUnit.SECONDS.toNanos(45);
    private final URI endpoint;
    private HttpClient client;
    private volatile Connection connection;
    private volatile String state = "Not selected";
    private boolean selected, closed, denied;
    private long sequence, retryAt;
    private int failures;

    KspCopilotPriceFeed() { this(ENDPOINT); }

    // Package-private transport seam for loopback regression tests.
    KspCopilotPriceFeed(URI endpoint) { this.endpoint = endpoint; }

    static final class View {
        final long connection;
        final KspCopilotMarketProtocol.Snapshot snapshot;
        View(long connection, KspCopilotMarketProtocol.Snapshot snapshot) {
            this.connection = connection;
            this.snapshot = snapshot;
        }
    }

    /** Called even during the Wiki worker's backoff. No blocking network operation. */
    synchronized void tick(boolean enabled) {
        if (closed) return;
        long now = System.nanoTime();
        if (!enabled) {
            if (selected) {
                selected = false;
                // Preserve service denial and Retry-After across GE open/close cycles.
                retire();
                state = "Not selected";
            }
            return;
        }
        if (!selected) {
            selected = true;
            if (retryAt == 0) retryAt = now;
            state = denied ? "Access denied (restart only after resolving permissions)"
                    : now - retryAt < 0 ? "Waiting for server backoff" : "Connecting";
        }
        Connection current = connection;
        if (current != null) {
            long timeout = current.httpStatus == 0 ? TimeUnit.SECONDS.toNanos(15) : HEARTBEAT;
            if (now - current.lastFrame > timeout)
                failed(current, "Stream heartbeat timeout");
            return;
        }
        if (denied || now - retryAt < 0) return;
        connect(now);
    }

    private void connect(long now) {
        Connection current = new Connection(++sequence, now);
        connection = current;
        state = failures == 0 ? "Connecting" : "Reconnecting";
        try {
            if (client == null)
                client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
                        .followRedirects(HttpClient.Redirect.NEVER).build();
            HttpRequest request = HttpRequest.newBuilder(endpoint)
                    .header("Accept", "application/x-protobuf")
                    .header("Content-Type", "application/x-protobuf")
                    .header("Accept-Encoding", "identity")
                    .header("User-Agent", "KSP-GE-Prices (github.com/KSPOG/ksppluginsrelease)")
                    // Public ItemStatsStreamRequest: field 1 (slim) = true.
                    .POST(HttpRequest.BodyPublishers.ofByteArray(new byte[]{8, 1}))
                    .build();
            CompletableFuture<HttpResponse<Void>> pending = client.sendAsync(request, info -> {
                current.httpStatus = info.statusCode();
                current.retrySeconds = retrySeconds(info.headers().firstValue("Retry-After").orElse(""));
                current.lastFrame = System.nanoTime();
                return current;
            });
            current.request = pending;
            pending.whenComplete((response, error) -> failed(current,
                    current.httpStatus != 0 && current.httpStatus != 200
                            ? "HTTP " + current.httpStatus
                            : error != null ? message(error) : "Stream closed"));
            if (current.cancelled) pending.cancel(true);
        } catch (RuntimeException error) {
            failed(current, message(error));
        }
    }

    private static String message(Throwable error) {
        Throwable cause = error.getCause() == null ? error : error.getCause();
        if (cause instanceof IOException && cause.getMessage() != null
                && cause.getMessage().startsWith("Copilot protocol:"))
            return cause.getMessage();
        return cause.getClass().getSimpleName();
    }

    static long retrySeconds(String value) {
        try {
            return Math.max(0, Long.parseLong(value.trim()));
        } catch (NumberFormatException ignored) {
            try {
                long millis = ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME)
                        .toInstant().toEpochMilli() - System.currentTimeMillis();
                return millis <= 0 ? 0 : (millis + 999) / 1000;
            } catch (RuntimeException invalid) {
                return 0;
            }
        }
    }

    private synchronized void failed(Connection current, String reason) {
        if (connection != current) return;
        // A successful stream resets the failure backoff.
        if (current.snapshot != null) failures = 0;
        failures = Math.min(7, failures + 1);
        int code = current.httpStatus;
        retire();
        if (code == 401 || code == 403) {
            denied = true;
            state = "Access denied (HTTP " + code + ")";
            return;
        }
        long delay = Math.max(5L << (failures - 1), code == 429 ? 60 : 5);
        // Respect Retry-After, including longer server-specified backoffs.
        delay = Math.max(Math.min(300, delay), Math.min(86400L * 365, current.retrySeconds));
        retryAt = System.nanoTime() + TimeUnit.SECONDS.toNanos(delay);
        state = "Reconnecting in " + delay + "s - " + reason;
    }

    private void retire() {
        Connection old = connection;
        connection = null;
        if (old != null) old.cancel();
    }

    View current(long nowSeconds) {
        Connection c = connection;
        if (c == null || c.cancelled || c.httpStatus != 200
                || System.nanoTime() - c.lastFrame > HEARTBEAT) return null;
        KspCopilotMarketProtocol.Snapshot data = c.snapshot;
        if (data == null || !data.fresh(nowSeconds) || connection != c) return null;
        return new View(c.id, data);
    }

    boolean ready(long id, long nowSeconds) {
        View view = current(nowSeconds);
        return view != null && view.connection == id;
    }

    String status(long nowSeconds) {
        if (current(nowSeconds) != null) return "Connected";
        Connection c = connection;
        if (c == null) return state;
        return c.snapshot != null ? "Stale stream" : c.httpStatus == 200
                ? "Waiting for snapshot" : state;
    }

    @Override public synchronized void close() {
        closed = true;
        selected = false;
        retire();
        client = null;
        state = "Stopped";
    }

    private static final class Connection implements HttpResponse.BodySubscriber<Void> {
        final long id;
        final CompletableFuture<Void> body = new CompletableFuture<>();
        final KspCopilotMarketProtocol.Framer framer = new KspCopilotMarketProtocol.Framer();
        volatile long lastFrame, retrySeconds;
        volatile int httpStatus;
        volatile KspCopilotMarketProtocol.Snapshot snapshot;
        volatile Flow.Subscription subscription;
        volatile CompletableFuture<?> request;
        volatile boolean cancelled;

        Connection(long id, long now) { this.id = id; lastFrame = now; }

        @Override public CompletionStage<Void> getBody() { return body; }

        @Override public void onSubscribe(Flow.Subscription value) {
            subscription = value;
            if (cancelled || httpStatus != 200) {
                value.cancel();
                body.completeExceptionally(new IOException("HTTP " + httpStatus));
            } else value.request(1);
        }

        @Override public void onNext(List<ByteBuffer> buffers) {
            if (cancelled) return;
            try {
                for (ByteBuffer buffer : buffers)
                    framer.accept(buffer, frame -> {
                        if (cancelled) return;
                        snapshot = KspCopilotMarketProtocol.decode(frame, snapshot);
                        lastFrame = System.nanoTime();
                    });
                Flow.Subscription value = subscription;
                if (!cancelled && value != null) value.request(1);
            } catch (IOException | RuntimeException error) {
                Flow.Subscription value = subscription;
                if (value != null) value.cancel();
                body.completeExceptionally(error);
            }
        }

        @Override public void onError(Throwable error) { body.completeExceptionally(error); }

        @Override public void onComplete() {
            if (framer.incomplete())
                body.completeExceptionally(new IOException("Copilot protocol: truncated stream frame"));
            else body.complete(null);
        }

        void cancel() {
            cancelled = true;
            Flow.Subscription value = subscription;
            if (value != null) value.cancel();
            CompletableFuture<?> pending = request;
            if (pending != null) pending.cancel(true);
            body.completeExceptionally(new IOException("Stream cancelled"));
            snapshot = null;
        }
    }
}

