package net.runelite.client.plugins.microbot.kspaiofighter;

/**
 * Bridges client-thread Slayer observations to the fighter scheduler. A zero
 * on startup or following a session reset is not proof of completion.
 */
final class KspAioFighterSlayerCompletion
{
    private static final long FINAL_LOOT_WINDOW_MS = 2_400L;

    private boolean sawActiveAssignment;
    private long completedAtMs = -1L;
    private boolean bankReached;

    synchronized boolean observe(int remaining, long nowMs)
    {
        if (completedAtMs >= 0L || remaining < 0) return false;
        if (remaining > 0)
        {
            sawActiveAssignment = true;
            return false;
        }
        if (!sawActiveAssignment) return false;

        completedAtMs = nowMs;
        return true;
    }

    synchronized boolean isTriggered() { return completedAtMs >= 0L; }

    synchronized boolean isLootWindow(long nowMs)
    {
        return completedAtMs >= 0L && nowMs - completedAtMs < FINAL_LOOT_WINDOW_MS;
    }

    synchronized boolean isBankReached() { return bankReached; }

    synchronized boolean markBankReached()
    {
        if (completedAtMs < 0L || bankReached) return false;
        bankReached = true;
        return true;
    }

    synchronized void forgetAssignment()
    {
        // A confirmed trip survives a temporary logout; an unconfirmed
        // positive count must be established again once the client is ready.
        sawActiveAssignment = false;
    }

    synchronized void reset()
    {
        sawActiveAssignment = false;
        completedAtMs = -1L;
        bankReached = false;
    }
}
