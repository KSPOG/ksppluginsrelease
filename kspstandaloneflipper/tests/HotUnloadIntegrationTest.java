package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.concurrent.*;
import net.runelite.client.plugins.microbot.Script;
import net.runelite.client.plugins.Plugin;

public final class HotUnloadIntegrationTest {
    static void set(Object instance, String name, Object value) throws Exception {
        var field = instance.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(instance, value);
    }

    public static void main(String[] args) throws Exception {
        var clientThread = net.runelite.client.plugins.microbot.Microbot.class.getDeclaredField("clientThread");
        clientThread.setAccessible(true);
        Object previous = clientThread.get(null);
        clientThread.set(null, new net.runelite.client.callback.ClientThread());
        var script = new StandaloneFlipperScript(null, new StandaloneFlipperConfig() {});
        var plugin = new StandaloneFlipperPlugin();
        set(plugin, "script", script);
        var field = Script.class.getDeclaredField("scheduledExecutorService");
        field.setAccessible(true);
        var pool = (ScheduledExecutorService) field.get(script);
        var fetching = new CountDownLatch(1);
        var interrupted = new CountDownLatch(1);
        try (var feed = new StandaloneFlipperMarket(path -> {
            fetching.countDown();
            try {
                new CountDownLatch(1).await();
                throw new AssertionError();
            } finally {
                interrupted.countDown();
            }
        })) {
            var loader = Class.forName("net.runelite.client.plugins.microbot.loader.KspSourceLoaderPlugin");
            var hook = loader.getDeclaredMethod("prepareUnload", Plugin.class);
            hook.setAccessible(true);
            var instance = loader.getConstructor().newInstance();
            // The monitor prevents the scheduled tick from touching a game client.
            synchronized (script) {
                assert script.run() && !script.run();
                plugin.shutDown();
                assert !pool.isShutdown() && script.run();
                set(script, "market", feed);
                feed.start();
                assert fetching.await(5, TimeUnit.SECONDS);
                hook.invoke(instance, plugin);
            }
            assert interrupted.await(5, TimeUnit.SECONDS);
            assert pool.awaitTermination(5, TimeUnit.SECONDS);
            feed.start();
            assert feed.quotes().isEmpty();
            plugin.prepareHotUnload();
        } finally {
            pool.shutdownNow();
            clientThread.set(null, previous);
        }
    }
}
