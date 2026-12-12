package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.concurrent.atomic.AtomicInteger;

public final class StartupRecoveryTest {
    public static void main(String[] args) throws Exception {
        var attempts = new AtomicInteger();
        var script = new StandaloneFlipperScript(null, new StandaloneFlipperConfig() {
            @Override public boolean automatic() {
                attempts.incrementAndGet();
                throw new IllegalStateException("Injected settings failure");
            }
        });
        var field = script.getClass().getDeclaredField("workers");
        field.setAccessible(true);
        var workers = (SessionPolicy.Workers) field.get(script);
        var tick = script.getClass().getDeclaredMethod("tick", long.class);
        tick.setAccessible(true);
        try {
            long ticket = workers.start();
            HotUnloadIntegrationTest.set(script, "currentTicket", ticket);
            tick.invoke(script, ticket);
            assert script.status().contains("retry") && attempts.get() == 1;
            tick.invoke(script, ticket);
            assert attempts.get() == 1;
            HotUnloadIntegrationTest.set(script, "retryStart", System.nanoTime() - 1);
            tick.invoke(script, ticket);
            assert attempts.get() == 2;
            workers.stop();
            HotUnloadIntegrationTest.set(script, "retryStart", 0L);
            tick.invoke(script, ticket);
            assert attempts.get() == 2;
        } finally {
            workers.stop();
            script.disposeForUnload();
        }
    }
}
