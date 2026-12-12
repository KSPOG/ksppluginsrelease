package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.*;
import java.util.function.ToLongFunction;

/** Committed positions only. The worker edits a detached copy for one GE action at a time. */
final class SlotBook {
    static final SlotBook EMPTY = new SlotBook(List.of());
    final List<Trade> open;
    final Set<Integer> items;
    final long reserved, managedExposure, unresolved;

    final Map<String, String> isolated;

    SlotBook(Collection<Trade> latest) {
        this(latest, Map.of());
    }

    SlotBook(Collection<Trade> latest, Map<String, String> reviews) {
        Map<String, String> checked = new HashMap<>();
        List<Trade> positions = new ArrayList<>();
        Set<Integer> ids = new HashSet<>(), slots = new HashSet<>();
        long gp = 0, managed = 0, review = 0;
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
            if (AutomaticReview.eligible(t) && reviews.containsKey(t.id))
                checked.put(t.id, reviews.get(t.id));
            positions.add(t);
            long amount = exposure(t);
            gp = Math.addExact(gp, amount);
            if (t.phase == Trade.Phase.REVIEW) review = Math.addExact(review, amount);
            // Pending bids may still be in inventory. Isolated stock is unverified.
            if (t.phase != Trade.Phase.BUY_INTENT && !checked.containsKey(t.id)
                    && !(t.phase == Trade.Phase.REVIEW && t.purchased == 0))
                managed = Math.addExact(managed, t.phase == Trade.Phase.REVIEW
                        ? Math.min(amount, t.cost) : amount);
        }
        isolated = Map.copyOf(checked);
        open = List.copyOf(positions);
        items = Set.copyOf(ids);
        reserved = gp;
        managedExposure = managed;
        unresolved = review;
    }

    static long exposure(Trade t) {
        if (t.finished()) return 0;
        if ((t.receiptPhase == Trade.Phase.COLLECT_BUY || t.reviewSide == Trade.Phase.BUYING)
                && t.phase == Trade.Phase.REVIEW && !t.bankedStock)
            return (long) t.requested * t.buy;
        if (t.buying()
                || t.phase == Trade.Phase.COLLECT_BUY
                || (t.phase == Trade.Phase.REVIEW && t.purchased == 0))
            return (long) t.requested * t.buy;
        return Math.max(0, t.cost - t.proceeds);
    }

    String utilization(long inventory) {
        if (inventory < 0 || inventory + managedExposure == 0) return "—";
        return String.format(Locale.ROOT, "%.1f%%", 100.0 * managedExposure / (inventory + managedExposure));
    }

    int available(long inventory, int budget, int reserve) {
        // Inventory already excludes bids held by the GE. Only subtract exposure from the budget.
        return (int)
                Math.max(0, Math.min(inventory - Math.max(0, reserve), (long) budget - reserved));
    }

    // Two missing GP-bearing receipts cannot independently claim the same inventory delta.
    boolean ambiguousCredit(Trade receipt, StandaloneFlipperScript.View v) {
        if (!receipt.expectsCredit()) return false;
        for (Trade other : open) {
            if (other.id.equals(receipt.id) || !other.awaitingReceipt() || !other.expectsCredit())
                continue;
            // An unrelated or replaced offer cannot rule out a competing receipt.
            if (!other.sameCollection(v.offers.get(other.slot))) return true;
        }
        return false;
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
                && entrySlots(
                                v.capacity
                                        - (int)
                                                v.offers.keySet().stream()
                                                        .filter(slotId -> slotId < v.capacity)
                                                        .count(),
                                v.capacity)
                        > 0
                && !items.contains(item)
                && !v.inventory.containsKey(item)
                && !v.occupied.contains(item)
                && safeForEntry(v);
    }

    int owned(StandaloneFlipperScript.View v) {
        int count = 0;
        for (Trade t : open) {
            Trade.Offer offer = v.offers.get(t.slot);
            if (SessionPolicy.same(t, offer) || t.sameCollection(offer)) count++;
        }
        return count;
    }

    // Keep room for each verified inventory position to return to the GE.
    int entrySlots(int free, int capacity) {
        long held =
                open.stream().filter(t -> t.phase == Trade.Phase.HELD || t.stockReview()).count();
        return Math.max(0, Math.min(Math.min(8, capacity + isolated.size()) - open.size(),
                free - (int) held));
    }

    boolean safeForEntry(StandaloneFlipperScript.View v) {
        for (Trade t : open) {
            if (isolated.containsKey(t.id) || t.bankedStock) {
                if (v.inventory.containsKey(t.item) || AutomaticReview.matching(t, v)) return false;
                continue;
            }
            if (t.phase == Trade.Phase.HELD || t.stockReview()) {
                if (t.outstanding() <= 0
                        || v.inventory.getOrDefault(t.item, 0) != t.outstanding()
                        || v.occupied.contains(t.item)) return false;
            } else if (t.slot >= v.capacity
                    || t.abortAt > 0
                    || v.inventory.containsKey(t.item)
                    || !SessionPolicy.same(t, v.offers.get(t.slot))) return false;
        }
        for (Trade.Offer o : v.offers.values())
            if (items.contains(o.item)
                    && open.stream().noneMatch(t -> t.item == o.item && t.slot == o.slot))
                return false;
        return true;
    }

    boolean stable(StandaloneFlipperScript.View v) {
        return v != null
                && !open.isEmpty()
                && open.stream()
                        .noneMatch(
                                t -> t.phase == Trade.Phase.HELD || t.phase == Trade.Phase.REVIEW)
                && safeForEntry(v);
    }

    long shortestWait(ToLongFunction<Trade> delay) {
        long minimum = Long.MAX_VALUE;
        for (Trade t : open) minimum = Math.min(minimum, delay.applyAsLong(t));
        return open.isEmpty() ? 0 : minimum;
    }

    boolean hasReadyCollection(StandaloneFlipperScript.View v) {
        for (Trade t : open) {
            if (t.collecting()) return true;
            if (t.phase != Trade.Phase.BUYING && t.phase != Trade.Phase.SELLING) continue;
            Trade.Offer o = v.offers.get(t.slot);
            if (o != null && o.item == t.item && terminal(o) && canCollect(o, v)) return true;
        }
        return false;
    }

    private static boolean terminal(Trade.Offer o) {
        return "BOUGHT".equals(o.state) || "SOLD".equals(o.state)
                || "CANCELLED_BUY".equals(o.state) || "CANCELLED_SELL".equals(o.state);
    }

    // Receipts and unconfirmed submissions have exclusive use of the inventory balance.
    Trade next(
            StandaloneFlipperScript.View v,
            long now,
            int staleMinutes,
            boolean cancel,
            int cursor) {
        return next(v, now, staleMinutes, cancel, cursor, Map.of());
    }

    Trade next(
            StandaloneFlipperScript.View v,
            long now,
            int staleMinutes,
            boolean cancel,
            int cursor,
            Map<String, Long> retryAfter) {
        return next(v, now, t -> staleMinutes, cancel, cursor, retryAfter);
    }

    Trade next(
            StandaloneFlipperScript.View v,
            long now,
            java.util.function.ToIntFunction<Trade> stale,
            boolean cancel,
            int cursor,
            Map<String, Long> retryAfter) {
        Trade best = null;
        int priority = Integer.MAX_VALUE;
        for (int i = 0; i < open.size(); i++) {
            Trade t = open.get(Math.floorMod(cursor + i, open.size()));
            if (t.collecting()) return t;
            if ((isolated.containsKey(t.id) || t.bankedStock) && !v.inventory.containsKey(t.item)
                    && !AutomaticReview.matching(t, v)) continue;
            if (t.slot >= v.capacity && t.phase != Trade.Phase.HELD) continue;
            int p =
                    priority(
                            t,
                            v,
                            now,
                            stale.applyAsInt(t),
                            cancel,
                            retryAfter.getOrDefault(t.id, 0L) > now);
            if (p < priority) {
                best = t;
                priority = p;
            }
        }
        return best;
    }

    private static int priority(
            Trade t,
            StandaloneFlipperScript.View v,
            long now,
            int staleMinutes,
            boolean cancel,
            boolean deferred) {
        if (t.phase == Trade.Phase.BUY_INTENT || t.phase == Trade.Phase.SELL_INTENT) return 0;
        if (t.phase == Trade.Phase.REVIEW) {
            if (t.stockReview()
                    && v.inventory.getOrDefault(t.item, 0) == t.outstanding()
                    && !v.occupied.contains(t.item)) return Integer.MAX_VALUE;
            return 7;
        }
        if (t.phase == Trade.Phase.HELD) {
            if (v.inventory.getOrDefault(t.item, 0) != t.outstanding()
                    || v.occupied.contains(t.item)) return v.spaces < 2 ? 1 : 3;
            return deferred ? Integer.MAX_VALUE : v.spaces < 2 ? 1 : 4;
        }
        Trade.Offer offer = v.offers.get(t.slot);
        if (offer == null) return now - t.updated < 10000 ? 6 : 3;
        if (offer.item != t.item) return 3;
        if (terminal(offer)) {
            if (!t.terminal.isEmpty() && deferred) return Integer.MAX_VALUE;
            return canCollect(offer, v) ? 1 : 5;
        }
        if (!SessionPolicy.same(t, offer)
                || v.inventory.containsKey(t.item)
                || v.offers.values().stream().anyMatch(o -> o.item == t.item && o.slot != t.slot))
            return 3;
        if (t.abortAt > 0) return now - t.abortAt >= 15000 ? 2 : 6;
        if (cancel && t.bankUnits == 0 && now - t.updated >= SessionPolicy.minutes(staleMinutes) && !deferred) return 4;
        return Integer.MAX_VALUE;
    }

    // A fully sold offer returns only GP. Do not wait for two empty item slots
    // when the receipt fits the inventory coin stack.
    static boolean canCollect(Trade.Offer offer, StandaloneFlipperScript.View v) {
        if (offer == null) return false;
        if (!"SOLD".equals(offer.state)) return v.spaces >= 2;
        return offer.filled == offer.quantity
                && offer.value > 0
                && offer.value <= Integer.MAX_VALUE - v.coins
                && (v.coins > 0 || v.spaces > 0);
    }

    private static long minimumUnits(MarketScan.Entry e, long minTotal) {
        long margin = e.profit / e.quantity;
        return Math.max(1, (minTotal + margin - 1) / margin);
    }

    // Cheapest cost of filling k slots from the remaining ranked candidates.
    private static long[][] minimumCosts(List<MarketScan.Entry> entries, int slots, long minTotal) {
        long[][] costs = new long[entries.size() + 1][slots + 1];
        Arrays.fill(costs[entries.size()], 1, slots + 1, Long.MAX_VALUE);
        for (int i = entries.size() - 1; i >= 0; i--) {
            MarketScan.Entry e = entries.get(i);
            long units = minimumUnits(e, minTotal);
            for (int k = 1; k <= slots; k++) {
                long rest = costs[i + 1][k - 1];
                costs[i][k] = costs[i + 1][k];
                if (units <= e.quantity && rest <= Integer.MAX_VALUE)
                    costs[i][k] = Math.min(costs[i][k], rest + units * e.prices.buy);
            }
        }
        return costs;
    }

    // Fund the minimum viable quantity first. Only the highest ranked order is dispatched.
    // Recompute the plan after its debit so GP is never promised twice.
    static MarketScan allocate(
            MarketScan pool, int cash, int slots, long minTotal, Ranking ranking) {
        if (slots < 2 || pool.entries.size() < 2) return pool;
        slots = Math.min(slots, pool.entries.size());
        long[][] costs = minimumCosts(pool.entries, slots, minTotal);
        while (slots > 1 && costs[0][slots] > cash) slots--;
        if (slots == 1) return pool;
        // A cheaper F2P combination must not displace every eligible members bid.
        if (pool.best().quote.members) {
            long first = minimumUnits(pool.best(), minTotal) * pool.best().prices.buy;
            while (slots > 1 && costs[1][slots - 1] > cash - first) slots--;
            if (slots == 1) return pool;
        }
        long remaining = cash;
        double total = 0;
        Map<MarketScan.Entry, Integer> minimum = new LinkedHashMap<>();
        for (int i = 0; i < pool.entries.size(); i++) {
            MarketScan.Entry e = pool.entries.get(i);
            long needed = minimumUnits(e, minTotal);
            if (needed > e.quantity) continue;
            int units = (int) needed;
            long cost = needed * e.prices.buy;
            if (cost > remaining || costs[i + 1][slots - minimum.size() - 1] > remaining - cost)
                continue;
            remaining -= cost;
            minimum.put(e, units);
            total += weight(e);
            if (minimum.size() == slots) break;
        }
        if (minimum.size() < 2) return pool;
        // Cap the allocation weight of an outlier at twice the average of its peers.
        // Leave the original minimum quantities and redistribute any unused GP below.
        double ceiling = Double.MAX_VALUE;
        if (minimum.size() >= 4) {
            double largest = minimum.keySet().stream().mapToDouble(SlotBook::weight).max().orElse(0);
            ceiling = 2 * (total - largest) / (minimum.size() - 1);
            total = 0;
            for (MarketScan.Entry e : minimum.keySet()) total += Math.min(weight(e), ceiling);
        }
        // Redistribute unused shares when a quantity, liquidity or item cap binds.
        // Each pass either exhausts a candidate or leaves only rounding remainders.
        while (remaining > 0 && total > 0) {
            long start = remaining;
            double weights = total;
            boolean capped = false;
            for (Map.Entry<MarketScan.Entry, Integer> plan : minimum.entrySet()) {
                MarketScan.Entry e = plan.getKey();
                int room = e.quantity - plan.getValue();
                if (room <= 0) continue;
                long share = Math.min(remaining, (long) (start * Math.min(weight(e), ceiling) / weights));
                int extra = (int) Math.min(room, share / e.prices.buy);
                plan.setValue(plan.getValue() + extra);
                remaining -= (long) extra * e.prices.buy;
                if (extra == room) capped = true;
            }
            total = 0;
            for (Map.Entry<MarketScan.Entry, Integer> plan : minimum.entrySet()) {
                MarketScan.Entry e = plan.getKey();
                if (plan.getValue() < e.quantity && remaining >= e.prices.buy) total += Math.min(weight(e), ceiling);
            }
            if (!capped && start == remaining) break;
        }
        MarketScan.Top top = new MarketScan.Top();
        for (Map.Entry<MarketScan.Entry, Integer> plan : minimum.entrySet()) {
            MarketScan.Entry e = plan.getKey();
            long margin = e.profit / e.quantity;
            int qty = plan.getValue();
            int extra = (int) Math.min(e.quantity - qty, remaining / e.prices.buy);
            qty += extra;
            remaining -= (long) extra * e.prices.buy;
            top.add(
                    new MarketScan.Entry(
                            e.quote,
                            e.prices,
                            qty,
                            e.remaining,
                            margin * qty,
                            ranking.hourly(e.quote, margin, qty), ranking.cycleFactor(e.quote.id), e.signal));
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
