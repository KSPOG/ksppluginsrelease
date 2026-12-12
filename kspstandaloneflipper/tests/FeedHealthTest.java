package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import java.io.IOException;

public final class FeedHealthTest {
    public static void main(String[] args) throws Exception {
        FeedHealth feed = new FeedHealth();
        long now = 0;
        for (int delay : new int[]{60, 120, 240, 480, 900, 900, 60}) {
            assert feed.begin(now) && !feed.begin(now);
            feed.finish(now, delay == 60 && now != 0);
            now += TimeUnit.SECONDS.toNanos(delay);
            assert !feed.begin(now - 1);
        }
        assert feed.begin(now);
        assert !feed.check(now + FeedHealth.STALL - 1);
        assert feed.check(now + FeedHealth.STALL);
        assert Thread.interrupted() && !feed.finishDownload();
        assert !feed.check(now + FeedHealth.STALL * 2);
        feed.finish(now, false);
        now += 2 * FeedHealth.STALL;
        assert feed.begin(now) && feed.finishDownload();
        assert feed.check(now + FeedHealth.STALL) && !Thread.currentThread().isInterrupted();
        feed.tickStarted(now);
        assert feed.stalledTick(now + FeedHealth.STALL);
        feed.tickFinished();
        assert !feed.stalledTick(now + FeedHealth.STALL);
        CountDownLatch entered = new CountDownLatch(1), stopped = new CountDownLatch(1);
        AtomicInteger calls = new AtomicInteger();
        var market = new StandaloneFlipperMarket(path -> {
            calls.incrementAndGet();
            entered.countDown();
            try { new CountDownLatch(1).await(); }
            finally { stopped.countDown(); }
            throw new IOException("closed");
        });
        try {
            market.start();
            market.start();
            assert entered.await(5, TimeUnit.SECONDS);
            assert market.health.check(System.nanoTime() + FeedHealth.STALL);
            assert stopped.await(5, TimeUnit.SECONDS);
            assert calls.get() == 1;
        } finally {
            market.close();
        }
        market.start();
        assert market.quotes().isEmpty() && calls.get() == 1;
    }
}
