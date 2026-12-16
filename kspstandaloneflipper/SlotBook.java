package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.*;
import java.util.function.ToLongFunction;

/** Committed positions only. The worker edits a detached copy for one GE action at a time. */
final class SlotBook {
    static final SlotBook EMPTY = new SlotBook(List.of());
    final List<Trade> open;
    // Open is the accounting ledger. Only active records compete for GE capacity.
    final List<Trade> active;
    private final int saleReservations;
    final long outsideManaged, heldCost;
    final Set<Integer> items;
    final long reserved, managedExposure, unresolved, riskExposure;

    final Map<String, String> isolated;

    SlotBook(Collection<Trade> latest) {
        this(latest, Map.of());
    }

    SlotBook(Collection<Trade> latest, Map<String, String> reviews) {
        Map<String, String> checked = new HashMap<>();
        List<Trade> positions = new ArrayList<>();
        Set<Integer> ids = new HashSet<>(), slots = new HashSet<>();
        long gp = 0, managed = 0, review = 0, basisAdjustment = 0, held = 0;
        List<Trade> activePositions = new ArrayList<>();
        int reservations = 0;
        int collecting = 0;
        Trade firstReceipt = null;
        for (Trade t : latest) {
            if (t.finished()) continue;
            if (positions.size() >= 16)
                throw new IllegalStateException("Too many open transactions");
            if (!ids.add(t.item)
                    || (t.phase != Trade.Phase.HELD
                            && t.phase != Trade.Phase.REVIEW
                            && !slots.add(t.slot)))
                throw new IllegalStateException("Conflicting open GE transactions");
            if (t.collecting()) {
                collecting++;
                if (firstReceipt == null) firstReceipt = t;
                if (t.collectBatch != null && (t.collectBatch.isBlank() || t.batchSize < 1
                        || t.batchSize > 8 || t.batchBase < 0 || t.batchBase > Integer.MAX_VALUE
                        || t.batchCredit < 0 || t.batchStock < 0 || t.receiptWorld <= 0))
                    throw new IllegalStateException("Invalid collection batch");
                if (collecting > 1 && (firstReceipt.collectBatch == null
                        || !firstReceipt.collectBatch.equals(t.collectBatch)
                        || collecting > Math.max(firstReceipt.batchSize, t.batchSize)
                        || firstReceipt.batchBase != t.batchBase
                        || firstReceipt.receiptWorld != t.receiptWorld
                        || firstReceipt.receiptStarted != t.receiptStarted))
                    throw new IllegalStateException("Ambiguous collection receipts");
            }
            if (AutomaticReview.eligible(t) && (reviews.containsKey(t.id) || t.missingStockQuarantined))
                checked.put(t.id, reviews.getOrDefault(t.id, "Missing stock quarantined; cost reserved"));
            positions.add(t);
            if (t.recoveryHold()) {
                held = Math.addExact(held, t.invested());
            } else {
                activePositions.add(t);
                if (t.phase == Trade.Phase.HELD || t.stockReview()) reservations++;
            }
            long amount = exposure(t);
            gp = Math.addExact(gp, amount);
            // Net committed GP falls when proceeds arrive. The unsold units are
            // still an asset at cost and are charged against the same budget.
            if (t.recoveryHold() || (t.recoveryRelisted && t.phase != Trade.Phase.REVIEW))
                basisAdjustment = Math.addExact(basisAdjustment, atRisk(t) - amount);
            if (t.phase == Trade.Phase.REVIEW) review = Math.addExact(review, amount);
            // Pending bids may still be in inventory. Isolated stock is unverified.
            if (t.phase != Trade.Phase.BUY_INTENT && !checked.containsKey(t.id)
                    && !(t.phase == Trade.Phase.REVIEW && t.purchased == 0))
                managed = Math.addExact(managed, t.phase == Trade.Phase.REVIEW
                        ? Math.min(amount, t.cost) : amount);
        }
        isolated = Map.copyOf(checked);
        // Eight active slots plus up to eight detached recovery records. A receipt
        // dispute must remain loadable even if another offer has reused its slot.
        if (positions.stream().filter(t -> t.holdAt == 0 && !t.missingStockQuarantined).count() > 8
                || positions.stream().filter(Trade::recoveryHold).count() > 8)
            throw new IllegalStateException("Too many active transactions");
        open = List.copyOf(positions);
        active = List.copyOf(activePositions);
        saleReservations = reservations;
        heldCost = held;
        items = Set.copyOf(ids);
        reserved = gp;
        // Realized proceeds can cover the original outlay while unsold units still carry risk.
        riskExposure = open.stream().mapToLong(SlotBook::atRisk).sum();
        outsideManaged = gp - managed;
        managedExposure = Math.addExact(managed, basisAdjustment);
        unresolved = review;
    }

    static long atRisk(Trade t) {
        if (t.finished()) return 0;
        // A relisted partial fill has not released capital until its receipt settles.
        boolean pending = t.recoveryRelisted && (t.phase == Trade.Phase.SELL_INTENT
                || t.phase == Trade.Phase.SELLING || t.phase == Trade.Phase.COLLECT_SELL
                || t.awaitingReceipt());
        long basis = pending ? t.costOf(t.purchased - t.soldBefore) : t.invested();
        return Math.max(exposure(t), basis);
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
                Math.max(0, Math.min(inventory - Math.max(0, reserve), (long) budget - riskExposure));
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
                && entrySlots(v) > 0
                && !items.contains(item)
                && !v.inventory.containsKey(item)
                && !v.occupied.contains(item)
                && v.offers.values().stream().noneMatch(o -> o.item == item)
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

    boolean canPark() {
        // Count unresolved cancellations too. Their stock may be confirmed later.
        return open.stream().filter(t -> t.holdAt > 0).count() < 8;
    }

    int parked() {
        return open.size() - active.size();
    }

    // Ordinary stock needs a sale slot. Recovery stock competes again only when profitable.
    int entrySlots(int free, int capacity) {
        int room = Math.min(8, capacity + isolated.size()) - active.size();
        return Math.max(0, Math.min(room, free - saleReservations));
    }

    int entrySlots(StandaloneFlipperScript.View v) {
        return entrySlots(v.freeSlots(), v.capacity);
    }

    boolean safeForEntry(StandaloneFlipperScript.View v) {
        for (Trade t : open) {
            if (isolated.containsKey(t.id) || t.bankedStock) {
                if (v.inventory.containsKey(t.item) || AutomaticReview.matching(t, v)) return false;
                if (t.recoveryHold() && v.freshBank && (t.bankStockBefore == null
                        || v.bankItems.getOrDefault(t.item, 0L) != t.bankStockBefore + t.outstanding()))
                    return false;
                continue;
            }
            if (t.phase == Trade.Phase.HELD || t.stockReview()) {
                if (t.outstanding() <= 0
                        || v.inventory.getOrDefault(t.item, 0) != t.outstanding()
                        || AutomaticReview.matching(t, v)) return false;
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
                && active.stream().noneMatch(t -> t.phase == Trade.Phase.HELD || t.phase == Trade.Phase.REVIEW)
                && safeForEntry(v);
    }

    long shortestWait(ToLongFunction<Trade> delay) {
        long minimum = Long.MAX_VALUE;
        for (Trade t : active) minimum = Math.min(minimum, delay.applyAsLong(t));
        return active.isEmpty() ? 0 : minimum;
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
        return next(v, now, stale, cancel, cursor, retryAfter, t -> false);
    }

    Trade next(StandaloneFlipperScript.View v, long now, java.util.function.ToIntFunction<Trade> stale,
            boolean cancel, int cursor, Map<String, Long> retryAfter,
            java.util.function.Predicate<Trade> protectedSale) {
        return next(v, now, stale, cancel, cursor, retryAfter, protectedSale, t -> false);
    }

    Trade next(StandaloneFlipperScript.View v, long now, java.util.function.ToIntFunction<Trade> stale,
            boolean cancel, int cursor, Map<String, Long> retryAfter,
            java.util.function.Predicate<Trade> protectedSale, java.util.function.Predicate<Trade> relist) {
        Trade best = null;
        int priority = Integer.MAX_VALUE;
        for (int i = 0; i < open.size(); i++) {
            Trade t = open.get(Math.floorMod(cursor + i, open.size()));
            if (t.collecting()) return t;
            if ((isolated.containsKey(t.id) || t.bankedStock) && !v.inventory.containsKey(t.item)
                    && !AutomaticReview.matching(t, v)) continue;
            if (t.slot >= v.capacity && t.phase != Trade.Phase.HELD) continue;
            if (t.recoveryHold() && !t.bankedStock && v.inventory.getOrDefault(t.item, 0) == t.outstanding()
                    && !AutomaticReview.matching(t, v)) {
                // Relist only into spare capacity. Never preempt a collection, an
                // ordinary sale reservation or reconciliation of a changed slot.
                if (priority > 4 && entrySlots(v) > 0 && retryAfter.getOrDefault(t.id, 0L) <= now
                        && relist.test(t)) {
                    best = t;
                    priority = 4;
                }
                continue;
            }
            int p =
                    priority(
                            t,
                            v,
                            now,
                            stale.applyAsInt(t),
                            cancel,
                            retryAfter.getOrDefault(t.id, 0L) > now);
            // Only skip unchanged stale sales. Slot changes, fills and receipts win first.
            if (p == 4 && t.phase == Trade.Phase.SELLING && protectedSale.test(t)) continue;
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
            if (deferred) return Integer.MAX_VALUE;
            if (t.stockReview() && !t.awaitingReceipt()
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

    static MarketScan allocate(MarketScan pool, int cash, int slots, long minTotal, Ranking ranking) {
        return new PortfolioPlan(pool, cash, slots, minTotal, ranking, EMPTY,
                new Concentration.Remaining(Concentration.OFF, cash, EMPTY),
                PortfolioHistory.EMPTY, false).build();
    }
}
