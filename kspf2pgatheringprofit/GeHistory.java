package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.UUID;
import net.runelite.client.RuneLite;
import net.runelite.client.plugins.microbot.Microbot;

/** Keep restock entries pending until the entire bank snapshot is verified. */
final class GeHistory
{
    private final Deque<Fill> pending = new ArrayDeque<>();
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

    private volatile boolean failed;
    private long account;
    private boolean enabled;

    private static final class Fill
    {
        final UUID id = UUID.randomUUID();
        final GeCollectionJournal.Side side;
        final int item, filled, remaining;
        final long amount, consideration;
        final int before;

        Fill(GeCollectionJournal.Side side, int item, int filled, int remaining, long amount, int before, long consideration)
        {
            this.side = side;
            this.item = item;
            this.filled = filled;
            this.remaining = remaining;
            this.amount = amount;
            this.before = before;
            this.consideration = consideration;
        }
    }

    void reset()
    {
        journal = null;
        session = new PerformanceHistory();
        failed = enabled = false;
        account = 0;
        pending.clear();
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
        session = new PerformanceHistory();
        failed = true;
        pending.clear();
    }

    void collect(GeCollectionJournal.Side side, int item, int filled, int remaining, long amount, int before, long consideration, boolean defer)
    {
        if (journal == null) return;
        Fill entry = new Fill(side, item, filled, remaining, amount, before, consideration);
        if (defer) pending.addLast(entry);
        else write(entry);
    }

    void batch(ProcessingProfitMethod method, int... values)
    {
        if (journal == null) return;
        try
        {
            journal.batch(UUID.randomUUID(), System.currentTimeMillis(), method, values);
        }
        catch (IOException | RuntimeException error)
        {
            disable();
        }
    }

    void verifyRestock()
    {
        while (!pending.isEmpty()) write(pending.removeFirst());
    }

    private void write(Fill entry)
    {
        try
        {
            journal.append(entry.id, System.currentTimeMillis(), entry.side, entry.item,
                    entry.filled, entry.remaining, entry.amount, entry.before, entry.consideration);
        }
        catch (IOException | RuntimeException error)
        {
            disable();
        }
    }

    GeCollectionJournal journal() { return journal; }
    boolean failed() { return failed; }
}
