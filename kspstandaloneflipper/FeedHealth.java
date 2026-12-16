package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.concurrent.TimeUnit;

/** Monotonic time only. Never replace a live worker or interrupt a storage commit. */
final class FeedHealth {
    static final long STALL = TimeUnit.SECONDS.toNanos(90);
    private Thread owner;
    private long started, due;
    private boolean scheduled, downloading, overdue;
    private int streak;
    private long stalls;
    private volatile long tickStart;
    private volatile boolean ticking;

    synchronized boolean begin(long now) {
        if (owner != null || scheduled && now - due < 0) return false;
        owner = Thread.currentThread();
        started = now;
        downloading = true;
        overdue = false;
        return true;
    }

    /** Provider changes and newly connected streams may request one immediate refresh. */
    synchronized void refreshSoon() {
        if (owner == null) scheduled = false;
    }

    synchronized boolean finishDownload() {
        downloading = false;
        return !overdue;
    }

    synchronized void finish(long now, boolean success) {
        owner = null;
        downloading = false;
        streak = success ? 0 : Math.min(5, streak + 1);
        int delay = Math.min(900, 60 << Math.max(0, streak - 1));
        due = now + TimeUnit.SECONDS.toNanos(delay);
        scheduled = true;
    }

    synchronized boolean check(long now) {
        if (owner == null || overdue || now - started < STALL) return false;
        overdue = true;
        stalls++;
        if (downloading) owner.interrupt();
        return true;
    }

    void tickStarted(long now) { tickStart = now; ticking = true; }
    void tickFinished() { ticking = false; }
    boolean stalledTick(long now) { return ticking && now - tickStart >= STALL; }

    synchronized String describe(long now) {
        long left = scheduled ? Math.max(0, due - now) : 0;
        String state = owner == null ? "next in " + ((left + 999999999) / 1000000000) + " s"
                : (downloading ? "downloading" : "processing") + (overdue ? " (overdue)" : "");
        return "Feed " + state + " • failed streak " + streak + " • stalls " + stalls
                + " • script " + (stalledTick(now) ? "overdue" : ticking ? "busy" : "between ticks");
    }
}
