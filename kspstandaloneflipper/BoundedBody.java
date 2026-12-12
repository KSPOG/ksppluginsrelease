package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.io.IOException;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Flow;

/** Reject oversized bodies even when Content-Length is absent or inaccurate. */
final class BoundedBody implements HttpResponse.BodySubscriber<byte[]> {
    static final int LIMIT = 8 * 1024 * 1024;
    private final HttpResponse.BodySubscriber<byte[]> delegate = HttpResponse.BodySubscribers.ofByteArray();
    private Flow.Subscription subscription;
    private int remaining = LIMIT;

    public CompletionStage<byte[]> getBody() { return delegate.getBody(); }
    public void onSubscribe(Flow.Subscription value) {
        subscription = value;
        delegate.onSubscribe(value);
    }
    public void onNext(List<ByteBuffer> buffers) {
        for (ByteBuffer b : buffers) {
            if (b.remaining() > remaining) {
                subscription.cancel();
                delegate.onError(new IOException("Market response exceeds 8 MiB"));
                return;
            }
            remaining -= b.remaining();
        }
        delegate.onNext(buffers);
    }
    public void onComplete() { delegate.onComplete(); }
    public void onError(Throwable error) { delegate.onError(error); }
}
