package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.lang.management.ManagementFactory;
import java.lang.management.RuntimeMXBean;
import java.util.concurrent.TimeUnit;

/** Process-scoped session clock, independent of plugin instances and classloaders. */
final class ClientSession {
    private ClientSession() {}

    static long startedAtMillis() {
        return ManagementFactory.getRuntimeMXBean().getStartTime();
    }

    static long elapsedSeconds() {
        return TimeUnit.MILLISECONDS.toSeconds(Math.max(0L,
                ManagementFactory.getRuntimeMXBean().getUptime()));
    }

    static String identity() {
        RuntimeMXBean runtime = ManagementFactory.getRuntimeMXBean();
        return ProcessHandle.current().pid() + ":" + runtime.getStartTime();
    }
}
