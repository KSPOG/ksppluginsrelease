package net.runelite.client.plugins.microbot.kspseasonalevents;

/** Distinguishes observed conversation completion from clicks or transient dialogue gaps. */
final class KspChristmasConversation {
    private static final long CLOSED_STABLE_MS = 2_000L;
    // An inventory update can be visible before the recipient's dialogue opens.
    private static final long RECEIPT_SETTLE_MS = 3_000L;
    enum CutsceneTransition { NONE, STARTED, ENDED }

    private boolean continued, cutsceneActive;
    private long cutsceneEndedAt = -1L;
    private long closedSince = -1L;
    private long receiptClosedSince = -1L;

    void reset() {
        continued = false;
        cutsceneActive = false;
        cutsceneEndedAt = -1L;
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

    boolean hasContinued() { return continued; }

    /** Observe the client's cutscene flag on every tick, including dialogue pages. */
    CutsceneTransition observeCutscene(boolean active, long now) {
        if (active) {
            visible();
            if (!cutsceneActive) {
                cutsceneActive = true;
                return CutsceneTransition.STARTED;
            }
        } else if (cutsceneActive) {
            cutsceneActive = false;
            cutsceneEndedAt = now;
            visible();
            return CutsceneTransition.ENDED;
        }
        return CutsceneTransition.NONE;
    }

    /** A cutscene is active progress, not an idle interaction timeout. */
    boolean actionTimedOut(long now, long actionAt, long lastDialogueAt, long timeout) {
        if (cutsceneActive) return false;
        long waitFrom = Math.max(Math.max(actionAt, lastDialogueAt), cutsceneEndedAt);
        return now - waitFrom >= timeout;
    }

    /**
     * Call only while dialogue/cutscene is absent; visible() invalidates the
     * interval whenever a dialogue page or cutscene appears. Require the item
     * change to persist as well, so a transient inventory sample cannot advance.
     */
    boolean receiptClosed(boolean receipt, long now) {
        if (!receipt || cutsceneActive) {
            receiptClosedSince = -1L;
            return false;
        }
        if (receiptClosedSince < 0L) receiptClosedSince = now;
        return now - receiptClosedSince >= RECEIPT_SETTLE_MS;
    }

    boolean closed(long now) {
        if (!continued || cutsceneActive) return false;
        if (closedSince < 0L) closedSince = now;
        return now - closedSince >= CLOSED_STABLE_MS;
    }
}
