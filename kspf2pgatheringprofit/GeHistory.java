package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import java.io.IOException;
import java.util.UUID;
import net.runelite.client.RuneLite;
import net.runelite.client.plugins.microbot.Microbot;

/** Persist each verified fill before a later purchase can interrupt the restock. */
final class GeHistory
{
    private volatile GeCollectionJournal journal;
    private PerformanceHistory session = new PerformanceHistory();

    PerformanceHistory performance()
    {
        GeCollectionJournal active = journal;
        return active == null ? session : active.performance;
    }

    void pace(String key, int units, long elapsed, long time)
    {
        if (units < 1 || units > 28 || elapsed < 5000 || elapsed > 900000) return;
        try
        {
            if (journal == null) session.observe(key, units, elapsed, time);
            else journal.pace(key, units, elapsed, time);
        }
        catch (IOException | RuntimeException error)
        {
            disable();
        }
    }

    private volatile SessionStats stats;
    private volatile boolean statsFailed;
    private long openingMargin;

    SessionStats stats() { return stats; }
    boolean statsFailed() { return statsFailed; }

    void sample(boolean record, String activity, long elapsed, int projection)
    {
        if (!record || journal == null)
        {
            stats = null;
            statsFailed = false;
            return;
        }
        if (statsFailed) return;
        try
        {
            if (stats == null)
            {
                stats = new SessionStats(RuneLite.RUNELITE_DIR.toPath().resolve("ksp-f2p-history"), account);
                openingMargin = journal.basis.matched();
            }
            if (activity != null) stats.observe(activity, elapsed, projection);
            if (!stats.due()) return;
            long xp = Microbot.getClientThread().runOnClientThreadOptional(() ->
                    Microbot.getClient().getAccountHash() == account
                            ? Microbot.getClient().getOverallExperience() : -1L).orElse(-1L);
            stats.checkpoint(System.currentTimeMillis(), xp, journal.basis.matched() - openingMargin);
        }
        catch (IOException | RuntimeException error)
        {
            statsFailed = true;
            stats = null;
        }
    }

    private volatile boolean failed;
    private long account;
    private boolean enabled;

    void reset()
    {
        journal = null;
        stats = null;
        statsFailed = false;
        session = new PerformanceHistory();
        failed = enabled = false;
        account = 0;
    }

    void configure(boolean active)
    {
        if (!active && enabled) reset();
        enabled = active;
        if (!active || failed) return;
        try
        {
            long current = Microbot.getClientThread().runOnClientThreadOptional(
                    () -> Microbot.getClient().getAccountHash()).orElse(0L);
            if (current == 0 || current == -1 || (account != 0 && current != account))
            {
                disable();
                return;
            }
            if (journal == null)
            {
                account = current;
                journal = new GeCollectionJournal(RuneLite.RUNELITE_DIR.toPath().resolve("ksp-f2p-history"), account);
            }
        }
        catch (IOException | RuntimeException error)
        {
            disable();
        }
    }

    private void disable()
    {
        journal = null;
        stats = null;
        statsFailed = false;
        session = new PerformanceHistory();
        failed = true;
    }

    void collect(GeCollectionJournal.Side side, int item, int filled, int remaining,
                 long amount, int before, long consideration)
    {
        if (journal == null) return;
        try
        {
            journal.append(UUID.randomUUID(), System.currentTimeMillis(), side, item,
                    filled, remaining, amount, before, consideration);
        }
        catch (IOException | RuntimeException error)
        {
            disable();
        }
    }

    void batch(UUID id, ProcessingProfitMethod method, boolean checkpoint, int... values)
    {
        if (journal == null) return;
        try
        {
            journal.recordBatch(id, System.currentTimeMillis(), method, checkpoint, values);
        }
        catch (IOException | RuntimeException error)
        {
            disable();
        }
    }

    GeCollectionJournal journal() { return journal; }
    boolean failed() { return failed; }
}
