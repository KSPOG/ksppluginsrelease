package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.*;
import java.util.function.ToLongFunction;

/** Committed positions only. The worker edits a detached copy for one GE action at a time. */
final class SlotBook {
    static final SlotBook EMPTY = new SlotBook(List.of());
    final List<Trade> open;
    final Set<Integer> items;
    final long reserved;

    SlotBook(Collection<Trade> latest) {
        List<Trade> positions = new ArrayList<>();
        Set<Integer> ids = new HashSet<>(), slots = new HashSet<>();
        long gp = 0;
        int collecting = 0;
        for (Trade t : latest) {
            if (t.finished()) continue;
            if (positions.size() >= 8)
                throw new IllegalStateException("Too many open transactions");
            if (!ids.add(t.item)
                    || (t.phase != Trade.Phase.HELD
                            && t.phase != Trade.Phase.REVIEW
                            && !slots.add(t.slot)))
                throw new IllegalStateException("Conflicting open GE transactions");
            if (t.collecting() && ++collecting > 1)
                throw new IllegalStateException("Ambiguous collection receipts");
            positions.add(t);
            gp = Math.addExact(gp, exposure(t));
        }
        open = List.copyOf(positions);
        items = Set.copyOf(ids);
        reserved = gp;
    }

    static long exposure(Trade t) {
        if (t.finished()) return 0;
        if (t.buying()
                || t.phase == Trade.Phase.COLLECT_BUY
                || (t.phase == Trade.Phase.REVIEW && t.purchased == 0))
            return (long) t.requested * t.buy;
        return Math.max(0, t.cost - t.proceeds);
    }

    int available(long inventory, int budget, int reserve) {
        // Inventory already excludes bids held by the GE. Only subtract exposure from the budget.
        return (int)
                Math.max(0, Math.min(inventory - Math.max(0, reserve), (long) budget - reserved));
    }

    boolean vacant(StandaloneFlipperScript.View v, int slot) {
        if (slot < 0 || slot >= v.capacity || v.offers.containsKey(slot)) return false;
        // A held position has released its old slot. An observed order must reconcile first.
        for (Trade t : open)
            if (t.slot == slot && t.phase != Trade.Phase.HELD && t.phase != Trade.Phase.REVIEW)
                return false;
        return true;
    }

    boolean canOpen(StandaloneFlipperScript.View v, int slot, int item) {
        return vacant(v, slot)
                && open.size() < v.capacity
                && !items.contains(item)
                && !v.inventory.containsKey(item)
                && !v.occupied.contains(item)
                && (open.isEmpty() || stable(v));
    }

    int owned(StandaloneFlipperScript.View v) {
        int count = 0;
        for (Trade t : open) {
            Trade.Offer offer = v.offers.get(t.slot);
            if (SessionPolicy.same(t, offer) || t.sameCollection(offer)) count++;
        }
        return count;
    }

    boolean stable(StandaloneFlipperScript.View v) {
        if (v == null || open.isEmpty()) return false;
        for (Trade t : open)
            if (t.abortAt > 0
                    || t.slot >= v.capacity
                    || v.inventory.containsKey(t.item)
                    || !SessionPolicy.same(t, v.offers.get(t.slot))) return false;
        for (Trade.Offer o : v.offers.values())
            if (items.contains(o.item)
                    && open.stream().noneMatch(t -> t.item == o.item && t.slot == o.slot))
                return false;
        return true;
    }

    long shortestWait(ToLongFunction<Trade> delay) {
        long minimum = Long.MAX_VALUE;
        for (Trade t : open) minimum = Math.min(minimum, delay.applyAsLong(t));
        return open.isEmpty() ? 0 : minimum;
    }

    // A pending receipt owns the inventory balance until reconciled. Never interleave collections.
    Trade next(
            StandaloneFlipperScript.View v,
            long now,
            int staleMinutes,
            boolean cancel,
            int cursor) {
        Trade best = null;
        int priority = Integer.MAX_VALUE;
        for (int i = 0; i < open.size(); i++) {
            Trade t = open.get(Math.floorMod(cursor + i, open.size()));
            if (t.collecting()) return t;
            if (t.slot >= v.capacity && t.phase != Trade.Phase.HELD) continue;
            int p;
            if (t.phase == Trade.Phase.REVIEW) p = 6;
            else if (t.phase == Trade.Phase.BUY_INTENT || t.phase == Trade.Phase.SELL_INTENT) p = 0;
            else if (t.phase == Trade.Phase.HELD) p = v.spaces < 2 ? 1 : 2;
            else if (!v.offers.containsKey(t.slot)) p = 1;
            else if (!SessionPolicy.same(t, v.offers.get(t.slot))
                    || v.inventory.containsKey(t.item)
                    || v.offers.values().stream()
                            .anyMatch(o -> o.item == t.item && o.slot != t.slot)) p = 2;
            else if (t.abortAt > 0) p = 2;
            else if (cancel && now - t.updated >= SessionPolicy.minutes(staleMinutes)) p = 2;
            else continue;
            if (p < priority) {
                best = t;
                priority = p;
            }
        }
        return best;
    }

    // Fund the minimum viable quantity first. Only the highest ranked order is dispatched.
    // Recompute the plan after its debit so GP is never promised twice.
    static MarketScan allocate(
            MarketScan pool, int cash, int slots, long minTotal, Ranking ranking) {
        if (slots < 2 || pool.entries.size() < 2) return pool;
        long remaining = cash;
        double total = 0;
        Map<MarketScan.Entry, Integer> minimum = new LinkedHashMap<>();
        for (MarketScan.Entry e : pool.entries) {
            long margin = e.profit / e.quantity;
            int units = (int) Math.max(1, (minTotal + margin - 1) / margin);
            long cost = (long) units * e.prices.buy;
            if (units > e.quantity || cost > remaining) continue;
            remaining -= cost;
            minimum.put(e, units);
            total += weight(e);
            if (minimum.size() == slots) break;
        }
        if (minimum.size() < 2) return pool;
        MarketScan.Top top = new MarketScan.Top();
        for (Map.Entry<MarketScan.Entry, Integer> plan : minimum.entrySet()) {
            MarketScan.Entry e = plan.getKey();
            long margin = e.profit / e.quantity;
            long share = (long) (remaining * weight(e) / total);
            int qty = (int) Math.min(e.quantity, plan.getValue() + share / e.prices.buy);
            top.add(
                    new MarketScan.Entry(
                            e.quote,
                            e.prices,
                            qty,
                            e.remaining,
                            margin * qty,
                            ranking.hourly(e.quote, margin, qty)));
        }
        return top.snapshot(pool.time, pool.scanned, pool.eligible, pool.filters);
    }

    private static double weight(MarketScan.Entry e) {
        double roi = e.profit / ((double) e.quantity * e.prices.buy);
        return Math.pow(
                Math.max(1, e.hourly)
                        * (1 + Math.min(1, roi))
                        * Math.sqrt(Math.max(1, e.quote.analysis.liquidity)),
                0.25);
    }
}
