package net.runelite.client.plugins.microbot.geflipper;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import net.runelite.api.GrandExchangeOffer;
import net.runelite.api.GrandExchangeOfferState;

/** Session-only accounting from observed cumulative GE fills. Unknown cost basis is excluded. */
final class FlipperSessionStats
{
    private final Map<Integer, Fill> slots = new HashMap<>();
    private final Map<Integer, ArrayDeque<Lot>> inventory = new HashMap<>();
    private long started, bought, sold, purchases, sales, margin, unmatched;
    private int active, capacity;
    private String account;

    synchronized void reset()
    {
        started = System.nanoTime();
        bought = sold = purchases = sales = margin = unmatched = 0;
        active = capacity = 0;
        account = null;
        slots.clear();
        inventory.clear();
    }

    synchronized void observe(String name, GrandExchangeOffer[] offers)
    {
        if (name == null || offers == null) return;
        if (account == null || !account.equals(name))
        {
            reset();
            account = name;
            for (int i = 0; i < offers.length; i++)
            {
                Fill fill = Fill.read(offers[i]);
                if (fill != null) slots.put(i, fill);
            }
            updateActive(offers);
            return;
        }
        updateActive(offers);
        // Record buys before sells in a single sample.
        for (boolean buy : new boolean[]{true, false})
        {
            for (int i = 0; i < offers.length; i++)
            {
                Fill now = Fill.read(offers[i]);
                if (now == null)
                {
                    slots.remove(i);
                    continue;
                }
                if (now.buy != buy) continue;
                Fill old = slots.put(i, now);
                if (old != null && (old.item != now.item || old.buy != now.buy
                        || old.quantity > now.quantity || old.value > now.value
                        || (old.terminal && !now.terminal)))
                {
                    // Slot was replaced or reset between samples. No reliable delta.
                    continue;
                }
                int quantity = now.quantity - (old == null ? 0 : old.quantity);
                long value = now.value - (old == null ? 0 : old.value);
                if (quantity <= 0 || value <= 0) continue;
                if (buy)
                {
                    bought += quantity;
                    purchases += value;
                    inventory.computeIfAbsent(now.item, id -> new ArrayDeque<>())
                            .addLast(new Lot(quantity, value));
                }
                else
                {
                    sold += quantity;
                    sales += value;
                    recordSale(now.item, quantity, value);
                }
            }
        }
    }

    private void updateActive(GrandExchangeOffer[] offers)
    {
        active = 0;
        capacity = offers.length;
        for (GrandExchangeOffer offer : offers)
        {
            if (offer != null && (offer.getState() == GrandExchangeOfferState.BUYING
                    || offer.getState() == GrandExchangeOfferState.SELLING)) active++;
        }
    }

    private void recordSale(int item, int quantity, long value)
    {
        ArrayDeque<Lot> lots = inventory.get(item);
        int remaining = quantity;
        long remainingValue = value;
        while (remaining > 0 && lots != null && !lots.isEmpty())
        {
            Lot lot = lots.peekFirst();
            int matched = Math.min(remaining, lot.quantity);
            long cost = lot.cost * matched / lot.quantity;
            long revenue = remainingValue * matched / remaining;
            margin += revenue - cost;
            remaining -= matched;
            remainingValue -= revenue;
            lot.quantity -= matched;
            lot.cost -= cost;
            if (lot.quantity == 0) lots.removeFirst();
        }
        unmatched += remaining;
    }

    synchronized Snapshot snapshot()
    {
        long seconds = Math.max(0, (System.nanoTime() - started) / 1_000_000_000L);
        return new Snapshot(seconds, bought, sold, purchases, sales, margin, unmatched, active, capacity);
    }

    static final class Snapshot
    {
        final long seconds, bought, sold, purchases, sales, margin, unmatched;
        final int active, capacity;
        Snapshot(long seconds, long bought, long sold, long purchases, long sales,
                 long margin, long unmatched, int active, int capacity)
        {
            this.seconds = seconds; this.bought = bought; this.sold = sold;
            this.purchases = purchases; this.sales = sales; this.margin = margin;
            this.unmatched = unmatched; this.active = active; this.capacity = capacity;
        }
        long perHour() { return seconds < 60 ? 0 : Math.round(margin * 3600.0 / seconds); }
    }

    private static final class Lot
    {
        int quantity;
        long cost;
        Lot(int quantity, long cost) { this.quantity = quantity; this.cost = cost; }
    }

    private static final class Fill
    {
        final int item, quantity;
        final long value;
        final boolean buy, terminal;
        Fill(int item, int quantity, long value, boolean buy, boolean terminal)
        {
            this.item = item; this.quantity = quantity; this.value = value;
            this.buy = buy; this.terminal = terminal;
        }
        static Fill read(GrandExchangeOffer offer)
        {
            if (offer == null || offer.getState() == GrandExchangeOfferState.EMPTY) return null;
            GrandExchangeOfferState state = offer.getState();
            boolean buy = state == GrandExchangeOfferState.BUYING
                    || state == GrandExchangeOfferState.BOUGHT
                    || state == GrandExchangeOfferState.CANCELLED_BUY;
            boolean sell = state == GrandExchangeOfferState.SELLING
                    || state == GrandExchangeOfferState.SOLD
                    || state == GrandExchangeOfferState.CANCELLED_SELL;
            if (!buy && !sell) return null;
            return new Fill(offer.getItemId(), offer.getQuantitySold(), offer.getSpent(), buy,
                    state != GrandExchangeOfferState.BUYING && state != GrandExchangeOfferState.SELLING);
        }
    }
}
