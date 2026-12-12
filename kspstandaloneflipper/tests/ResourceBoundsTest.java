package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.nio.ByteBuffer;
import java.nio.file.*;
import java.util.List;
import java.util.concurrent.Flow;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.AutonomousResearchTest.*;

public final class ResourceBoundsTest {
    private static final class Subscription implements Flow.Subscription {
        boolean cancelled;
        public void cancel() { cancelled = true; }
        public void request(long n) {}
    }

    public static void main(String[] args) throws Exception {
        var sub = new Subscription();
        var body = new BoundedBody();
        body.onSubscribe(sub);
        body.onNext(List.of(ByteBuffer.wrap(new byte[]{1, 2})));
        body.onComplete();
        assert body.getBody().toCompletableFuture().join().length == 2 && !sub.cancelled;
        var huge = new BoundedBody();
        huge.onSubscribe(sub);
        huge.onNext(List.of(ByteBuffer.allocate(BoundedBody.LIMIT), ByteBuffer.allocate(1)));
        assert sub.cancelled && huge.getBody().toCompletableFuture().isCompletedExceptionally();
        var dir = Files.createTempDirectory("archive-budget");
        var tape = new MarketTape(dir);
        var old = dir.resolve("999.gz");
        try (var f = new java.io.RandomAccessFile(old.toFile(), "rw")) { f.setLength(MarketTape.MAX_ARCHIVE); }
        var latest = Files.writeString(dir.resolve("1000.gz"), "recent");
        var keep = Files.writeString(dir.resolve("profiles.gz"), "other");
        tape.retain(1000);
        assert Files.notExists(old) && Files.exists(latest) && Files.exists(keep);
        var store = new ResearchStore(dir.resolve("research"));
        var quotes = List.of(quote(42, NOW, 100, 150));
        store.update(quotes, NOW, NOW);
        store.update(quotes, NOW + 60000, NOW);
        assert Files.notExists(dir.resolve("research/previous.gz"));
        assert store.update(List.of(), NOW + AutoResearch.RETENTION, NOW).profiles.isEmpty();
        var risk = new MarketTape(dir);
        risk.risk(quotes, NOW, false);
        var path = dir.resolve("risk-v1.bin");
        byte[] before = Files.readAllBytes(path);
        risk.risk(quotes, NOW + 60000, false);
        assert java.util.Arrays.equals(before, Files.readAllBytes(path));
    }
}
