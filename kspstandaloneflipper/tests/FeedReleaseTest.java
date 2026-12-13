package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.callback.ClientThread;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.HotUnloadIntegrationTest.set;

public final class FeedReleaseTest {
    public static void main(String[] args) throws Exception {
        var thread = Microbot.class.getDeclaredField("clientThread");
        thread.setAccessible(true);
        var previous = thread.get(null);
        thread.set(null, new ClientThread());
        var script = new StandaloneFlipperScript(null, new StandaloneFlipperConfig() {});
        var workers = script.getClass().getDeclaredField("workers");
        workers.setAccessible(true);
        var lifecycle = (SessionPolicy.Workers) workers.get(script);
        var market = script.getClass().getDeclaredField("market");
        market.setAccessible(true);
        try {
            for (int i = 0; i < 10; i++) {
                long ticket = lifecycle.start();
                assert ticket != 0 && lifecycle.idle();
                set(script, "currentTicket", ticket);
                var feed = new StandaloneFlipperMarket(path -> { throw new AssertionError(); });
                set(script, "market", feed);
                script.shutdown();
                assert market.get(script) == null && script.marketStatus().equals("Stopped");
                assert script.marketAgeSeconds() == -1 && !lifecycle.enter(ticket);
            }
        } finally {
            script.disposeForUnload();
            thread.set(null, previous);
        }
    }
}
