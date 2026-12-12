package net.runelite.client.plugins.microbot.kspstandaloneflipper;

/** Funding is checked only between positions. A failed check cannot spin on bank widgets. */
final class FundingWindow {
    private long nextCheck, nextOpen;
    private int attempts;

    void reset() {
        nextCheck = nextOpen = 0;
        attempts = 0;
    }

    void completed(long now) {
        nextCheck = now + 300000;
        attempts = 0;
        nextOpen = 0;
    }

    boolean due(long now, long coins, int budget, int cap, int reserve, boolean enabled) {
        if (!enabled || now < nextCheck) return false;
        int needed = SessionPolicy.topUp(coins, Integer.MAX_VALUE, budget, cap, reserve);
        int target = cap > 0 ? Math.min(cap, budget) : budget;
        return needed > 0 && (coins <= reserve || 5L * needed >= target);
    }

    boolean canOpen(long now) {
        if (now < nextOpen || attempts >= 3) return false;
        nextOpen = now + (3000L << attempts++);
        return true;
    }
}
