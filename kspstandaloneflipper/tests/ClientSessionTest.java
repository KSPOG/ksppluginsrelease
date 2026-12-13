package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.lang.management.ManagementFactory;
import java.net.URL;
import java.net.URLClassLoader;

public final class ClientSessionTest {
    public static void main(String[] args) throws Exception {
        long start = ClientSession.startedAtMillis();
        long elapsed = ClientSession.elapsedSeconds();
        String identity = ClientSession.identity();
        assert start == ManagementFactory.getRuntimeMXBean().getStartTime();
        assert start > 0;
        assert elapsed >= 0;
        assert identity.equals(ProcessHandle.current().pid() + ":" + start);

        URL location = ClientSession.class.getProtectionDomain().getCodeSource().getLocation();
        try (URLClassLoader loader = new URLClassLoader(new URL[] {location}, ClassLoader.getPlatformClassLoader())) {
            Class<?> reloaded = Class.forName(ClientSession.class.getName(), true, loader);
            assert reloaded != ClientSession.class;
            var identityMethod = reloaded.getDeclaredMethod("identity");
            var startMethod = reloaded.getDeclaredMethod("startedAtMillis");
            var elapsedMethod = reloaded.getDeclaredMethod("elapsedSeconds");
            identityMethod.setAccessible(true);
            startMethod.setAccessible(true);
            elapsedMethod.setAccessible(true);
            assert identity.equals(identityMethod.invoke(null));
            assert start == (Long) startMethod.invoke(null);
            assert (Long) elapsedMethod.invoke(null) >= elapsed;
        }
        System.out.println("Client process identity, uptime and classloader replacement passed");
    }
}
