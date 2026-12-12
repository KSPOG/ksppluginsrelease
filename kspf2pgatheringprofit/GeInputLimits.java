package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.function.IntUnaryOperator;
import net.runelite.client.plugins.microbot.util.grandexchange.Rs2GrandExchange;

/** Conservative rolling window for buys observed by this plugin session. */
final class GeInputLimits
{
    static final long WINDOW = 4 * 60 * 60 * 1000L;
    private static final long RETRY = 300_000L;

    private static final class Fill
    {
        final long time;
        final int quantity;

        Fill(long time, int quantity)
        {
            this.time = time;
            this.quantity = quantity;
        }
    }

    private static final class Item
    {
        final Deque<Fill> fills = new ArrayDeque<>();
        long refresh;
        int limit;
    }

    private final Map<Integer, Item> items = new HashMap<>();
    private final IntUnaryOperator lookup;

    GeInputLimits()
    {
        this(id ->
        {
            var mapping = Rs2GrandExchange.getItemMappingData(id);
            return mapping != null && mapping.itemId == id && !mapping.members ? mapping.tradeLimitPer4Hours : 0;
        });
    }

    GeInputLimits(IntUnaryOperator lookup) { this.lookup = lookup; }

    void clear() { items.clear(); }

    void purchase(int id, int quantity, long now)
    {
        if (quantity <= 0) return;
        Deque<Fill> fills = items.computeIfAbsent(id, ignored -> new Item()).fills;
        // A journal enabled mid-session may restore older purchases after live fills.
        if (!fills.isEmpty() && fills.peekLast().time > now)
        {
            var ordered = new java.util.ArrayList<>(fills);
            ordered.add(new Fill(now, quantity));
            ordered.sort(java.util.Comparator.comparingLong(fill -> fill.time));
            fills.clear();
            fills.addAll(ordered);
        }
        else fills.addLast(new Fill(now, quantity));
    }

    int remaining(int id, long now)
    {
        Item item = items.computeIfAbsent(id, ignored -> new Item());
        if (now >= item.refresh)
        {
            item.limit = 0;
            item.refresh = now + RETRY;
            try
            {
                item.limit = lookup.applyAsInt(id);
                if (item.limit > 0) item.refresh = now + WINDOW;
            }
            catch (RuntimeException unavailable)
            {
                return 0;
            }
        }
        while (!item.fills.isEmpty() && now - item.fills.peekFirst().time >= WINDOW)
            item.fills.removeFirst();
        long left = item.limit;
        for (Fill fill : item.fills) left -= fill.quantity;
        return (int) Math.max(0, left);
    }

    int constrain(ProductionRecipe recipe, int planned, Map<Integer, Long> owned, long now)
    {
        if (planned <= 0) return 0;
        Map<Integer, Long> possible = new HashMap<>(owned);
        for (var entry : recipe.requirementsFor(planned).entrySet())
        {
            int id = entry.getKey();
            long stock = owned.getOrDefault(id, 0L);
            if (stock < entry.getValue()) possible.put(id, stock + remaining(id, now));
        }
        return Math.min(planned, recipe.ownedUnits(id -> possible.getOrDefault(id, 0L)));
    }
}
