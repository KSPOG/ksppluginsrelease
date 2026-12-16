package net.runelite.client.plugins.microbot.kspseasonalevents;

/** Timeout measures a lack of travel/search progress, not the length of the journey. */
final class KspChristmasSearchWatchdog {
    private final long timeout;
    private long lastProgress;

    KspChristmasSearchWatchdog(long timeout) {
        this.timeout = timeout;
    }

    void reset(long now) { lastProgress = now; }

    void observe(long now, boolean positionChanged) {
        if (positionChanged) lastProgress = now;
    }

    boolean expired(long now) { return now - lastProgress >= timeout; }
}
