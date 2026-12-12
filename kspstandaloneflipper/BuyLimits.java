package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Replayed from committed journal snapshots. Only increases in cumulative fills count. */
final class BuyLimits {
    static final long WINDOW = 4L * 60 * 60 * 1000;

    private static final class Fill {
        final long time;
        final int quantity;

        Fill(long time, int quantity) {
            this.time = time;
            this.quantity = quantity;
        }
    }

    private final Map<Integer, List<Fill>> fills = new HashMap<>();

    private long nextSweep;

    void expire(long now) {
        if (now < nextSweep && nextSweep - now <= 60000) return;
        nextSweep = now + 60000;
        fills.values().removeIf(list -> {
            list.removeIf(fill -> fill.time <= now - WINDOW);
            return list.isEmpty();
        });
    }

    int tracked() { return fills.size(); }

    void record(Trade previous, Trade next, long now) {
        int prior = previous == null ? 0 : previous.purchased;
        if (previous != null
                && (!previous.id.equals(next.id)
                        || previous.item != next.item
                        || next.purchased < prior))
            throw new IllegalArgumentException("Inconsistent purchase history");
        if (next.purchased > prior && next.updated > now - WINDOW)
            fills.computeIfAbsent(next.item, ignored -> new ArrayList<>())
                    .add(new Fill(next.updated, next.purchased - prior));
    }

    int remaining(int item, int limit, long now) {
        List<Fill> itemFills = fills.get(item);
        int left = Math.max(0, limit);
        if (itemFills == null) return left;
        itemFills.removeIf(fill -> fill.time <= now - WINDOW);
        if (itemFills.isEmpty()) fills.remove(item);
        for (Fill fill : itemFills) left = Math.max(0, left - fill.quantity);
        return left;
    }
}
