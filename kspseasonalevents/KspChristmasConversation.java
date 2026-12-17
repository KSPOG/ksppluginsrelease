package net.runelite.client.plugins.microbot.kspseasonalevents;

/** Distinguishes observed conversation completion from clicks or transient dialogue gaps. */
final class KspChristmasConversation {
    private static final long CLOSED_STABLE_MS = 2_000L;
    // An inventory update can be visible before the recipient's dialogue opens.
    private static final long RECEIPT_SETTLE_MS = 3_000L;
    private boolean continued;
    private long closedSince = -1L;
    private long receiptClosedSince = -1L;

    void reset() {
        continued = false;
        visible();
    }

    void visible() {
        closedSince = -1L;
        receiptClosedSince = -1L;
    }

    void continued() {
        continued = true;
        visible();
    }

    /**
     * Call only while dialogue/cutscene is absent; visible() invalidates the
     * interval whenever a dialogue page or cutscene appears. Require the item
     * change to persist as well, so a transient inventory sample cannot advance.
     */
    boolean receiptClosed(boolean receipt, long now) {
        if (!receipt) {
            receiptClosedSince = -1L;
            return false;
        }
        if (receiptClosedSince < 0L) receiptClosedSince = now;
        return now - receiptClosedSince >= RECEIPT_SETTLE_MS;
    }

    boolean closed(long now) {
        if (!continued) return false;
        if (closedSince < 0L) closedSince = now;
        return now - closedSince >= CLOSED_STABLE_MS;
    }
}
