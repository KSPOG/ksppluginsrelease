package net.runelite.client.plugins.microbot.kspseasonalevents;

/** Distinguishes observed conversation completion from clicks or transient dialogue gaps. */
final class KspChristmasConversation {
    private static final long CLOSED_STABLE_MS = 2_000L;
    private boolean continued;
    private long closedSince = -1L;

    void reset() {
        continued = false;
        closedSince = -1L;
    }

    void visible() { closedSince = -1L; }

    void continued() {
        continued = true;
        visible();
    }

    boolean closed(long now) {
        if (!continued) return false;
        if (closedSince < 0L) closedSince = now;
        return now - closedSince >= CLOSED_STABLE_MS;
    }
}
