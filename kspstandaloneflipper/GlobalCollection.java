package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.*;

/** Conservative global collection: all terminal offers must have unique owned receipts. */
final class GlobalCollection {
    static boolean terminal(Trade.Offer o) {
        return "BOUGHT".equals(o.state) || "SOLD".equals(o.state)
                || "CANCELLED_BUY".equals(o.state) || "CANCELLED_SELL".equals(o.state);
    }

    // A vanished historical review is not a live collection member.
    // Keep its accounting unresolved; do not let unrelated new receipts
    // reuse its historical cash baseline.
    static boolean detachedReview(Trade t, StandaloneFlipperScript.View v) {
        return t.awaitingReceipt() && !AutomaticReview.matching(t, v);
    }

    static Trade stockOnlyReview(SlotBook book, StandaloneFlipperScript.View v) {
        if (v.coins < 0 || v.coins > Integer.MAX_VALUE || v.world <= 0) return null;
        for (Trade t : book.open) {
            if (!detachedReview(t, v) || t.receiptPhase != Trade.Phase.COLLECT_BUY
                    || t.receiptWorld != v.world || t.purchased <= 0
                    || t.cost != (long) t.buy * t.requested
                    || t.purchased != t.requested || !"BOUGHT".equals(t.terminal)
                    || v.inventory.getOrDefault(t.item, 0) != t.purchased
                    || book.open.stream().anyMatch(other -> !other.id.equals(t.id) && other.item == t.item))
                continue;
            Trade result = Trade.read(t.snapshot());
            result.phase = Trade.Phase.COLLECT_BUY;
            result.receiptPhase = null;
            result.coinsBefore = v.coins;
            result.settle(t.purchased, v.coins);
            result.coinsBefore = t.coinsBefore;
            if (result.phase != Trade.Phase.HELD) continue;
            result.missingStockQuarantined = false;
            result.reason = "Verified historical stock-only purchase; unrelated GP not attributed";
            return result;
        }
        return null;
    }

    static String blocker(SlotBook book, StandaloneFlipperScript.View v) {
        Trade intent = StandaloneFlipperScript.pendingCollectionIntent(book);
        if (intent != null) return "Awaiting " + intent.phase + " confirmation - " + intent.name;
        if (v.coins < 0 || v.coins > Integer.MAX_VALUE) return "Invalid inventory GP balance";
        for (Trade.Offer o : v.offers.values()) {
            if (!terminal(o)) continue;
            List<Trade> owners = new ArrayList<>();
            for (Trade t : book.open)
                if (t.slot == o.slot && t.item == o.item && (t.collecting() || t.awaitingReceipt()
                        || t.phase == Trade.Phase.BUYING || t.phase == Trade.Phase.SELLING)) owners.add(t);
            if (owners.size() != 1) return "Slot " + (o.slot + 1) + " - missing or ambiguous receipt ownership";
            Trade t = owners.get(0);
            if (v.inventory.containsKey(o.item)) return t.name + " - existing inventory stock";
            if (v.offers.values().stream().anyMatch(x -> x.slot != o.slot && x.item == o.item))
                return t.name + " - duplicate GE offers";
            if (t.collecting() || t.awaitingReceipt()) {
                if (!t.sameCollection(o) || t.receiptWorld != v.world)
                    return t.name + " - receipt identity or world mismatch";
            } else {
                if (!t.dispatched || t.offerWorld != v.world) return t.name + " - submission or world unverified";
                Trade observed = Trade.read(t.snapshot());
                observed.observe(o);
                if (observed.phase == Trade.Phase.REVIEW) return t.name + " - " + observed.reason;
            }
            if ("SOLD".equals(o.state) || "CANCELLED_SELL".equals(o.state))
                if (o.value != o.price * o.filled) return t.name + " - ambiguous price-improved proceeds";
        }
        for (Trade t : book.open)
            if ((t.collecting() || (t.awaitingReceipt() && !detachedReview(t, v))) && !t.sameCollection(v.offers.get(t.slot)))
                return t.name + " - earlier receipt still unresolved";
        return "Combined inventory capacity, GP limit or offer state requires verification";
    }

    static List<Trade> prepare(SlotBook book, StandaloneFlipperScript.View v, long now) {
        if (v.coins < 0 || v.coins > Integer.MAX_VALUE) return List.of();
        List<Trade> rows = new ArrayList<>();
        Set<Integer> items = new HashSet<>();
        long total = 0;
        int spaces = 0;
        for (Trade.Offer o : v.offers.values()) {
            if (!terminal(o)) {
                if (!"BUYING".equals(o.state) && !"SELLING".equals(o.state)) return List.of();
                continue;
            }
            Trade match = null;
            for (Trade t : book.open) {
                if (t.slot != o.slot || t.item != o.item) continue;
                if (t.collecting() || t.awaitingReceipt()
                        || t.phase == Trade.Phase.BUYING || t.phase == Trade.Phase.SELLING) {
                    if (match != null) return List.of();
                    match = t;
                }
            }
            if (match == null || !items.add(o.item) || v.inventory.containsKey(o.item)
                    || v.offers.values().stream().anyMatch(x -> x.slot != o.slot && x.item == o.item))
                return List.of();
            Trade t = Trade.read(match.snapshot());
            if (t.collecting() || t.awaitingReceipt()) {
                if (!t.sameCollection(o) || t.receiptWorld != v.world) return List.of();
                if (t.awaitingReceipt()) t.phase = t.receiptPhase;
            } else {
                if (t.offerWorld != v.world || !t.dispatched) return List.of();
                t.observe(o);
                if (t.phase == Trade.Phase.REVIEW) return List.of();
                t.beginCollection(v.coins);
            }
            t.receiptPhase = null;
            t.receiptWorld = v.world;
            t.receiptStarted = now;
            t.coinsBefore = v.coins;
            t.batchBase = v.coins;
            t.batchStock = t.phase == Trade.Phase.COLLECT_BUY ? t.purchased : t.outstanding();
            if (t.phase == Trade.Phase.COLLECT_BUY)
                t.batchCredit = (long) t.buy * t.requested - t.cost;
            else {
                // A price-improved sale may have an ambiguous tax distribution.
                // Only exact listed-price receipts can be partitioned safely.
                long gross = t.saleValue - t.valueBefore;
                int units = t.sold - t.soldBefore;
                if (gross != (long) t.sell * units) return List.of();
                t.batchCredit = gross - StandaloneFlipperStrategy.tax(t.sell) * units - t.earlySaleCredit;
            }
            if (t.batchCredit < 0 || t.batchCredit > Integer.MAX_VALUE - v.coins - total)
                return List.of();
            total += t.batchCredit;
            // GE returns large nonstackable quantities as notes; reserve two
            // slots per item-bearing receipt, plus a shared coin stack below.
            if (t.batchStock > 0) spaces += 2;
            rows.add(t);
        }
        if (rows.isEmpty() || spaces + (total > 0 && v.coins == 0 ? 1 : 0) > v.spaces)
            return List.of();
        for (Trade t : book.open) {
            if (t.phase == Trade.Phase.BUY_INTENT || t.phase == Trade.Phase.SELL_INTENT
                    || ((t.collecting() || (t.awaitingReceipt() && !detachedReview(t, v))) && !t.sameCollection(v.offers.get(t.slot))))
                return List.of();
        }
        String id = UUID.randomUUID().toString();
        for (Trade t : rows) { t.collectBatch = id; t.batchSize = rows.size(); }
        return rows;
    }

    /**
     * Replan an unreceived batch when additional terminal offers appear.
     * Every old leg must still be physically present, with the original
     * account balance and no inventory receipt. Never infer a partial credit.
     */
    static List<Trade> expand(SlotBook book, List<Trade> old,
                              StandaloneFlipperScript.View v, long now) {
        if (old.isEmpty() || old.size() != old.get(0).batchSize) return List.of();
        Trade first = old.get(0);
        if (first.collectBatch == null || v.coins != first.batchBase) return List.of();
        for (Trade t : old) {
            if (!t.collecting() || !first.collectBatch.equals(t.collectBatch)
                    || t.batchBase != first.batchBase || t.batchSize != first.batchSize
                    || t.receiptWorld != v.world || !t.sameCollection(v.offers.get(t.slot))
                    || v.inventory.containsKey(t.item)) return List.of();
        }
        // Recreate only the future receipt plan. Existing checkpoints are immutable
        // evidence: their GP baseline, quantities and identities must survive.
        List<Trade> fresh = prepare(book, v, now);
        if (fresh.size() <= old.size()) return List.of();
        for (Trade t : old) {
            Trade replacement = fresh.stream().filter(n -> n.id.equals(t.id)).findFirst().orElse(null);
            if (replacement == null || replacement.batchCredit != t.batchCredit
                    || replacement.batchStock != t.batchStock) return List.of();
        }
        // Replace the freshly calculated copies of old legs with their recorded
        // receipt checkpoints. Only the new legs receive a new receipt checkpoint.
        for (int i = 0; i < fresh.size(); i++) {
            Trade candidate = fresh.get(i);
            final String candidateId = candidate.id;
            Trade persisted = old.stream().filter(t -> t.id.equals(candidateId)).findFirst().orElse(null);
            if (persisted != null) {
                candidate = Trade.read(persisted.snapshot());
                fresh.set(i, candidate);
            }
            candidate.collectBatch = first.collectBatch;
            candidate.batchSize = fresh.size();
            candidate.receiptStarted = first.receiptStarted;
            candidate.batchBase = first.batchBase;
            candidate.coinsBefore = first.coinsBefore;
        }
        if (!live(fresh, v)) return List.of();
        // Persist old members before newcomers. Mixed batch-size checkpoints are
        // accepted only when they share an identical receipt identity/base.
        fresh.sort(Comparator.comparing(t -> old.stream().noneMatch(o -> o.id.equals(t.id))));
        return fresh;
    }

    /**
     * Verify the subset delivered so far using exact combined GP movement and
     * the absence of the original offers. A still-present GP-bearing offer
     * may have delivered coins partially; do not attribute such a delta.
     * Settled siblings remain part of the proof until the batch is finished.
     */
    static List<Trade> verifiedSubset(List<Trade> rows, StandaloneFlipperScript.View v) {
        return verifiedSubset(rows, v, 0);
    }

    static List<Trade> verifiedSubset(List<Trade> rows, StandaloneFlipperScript.View v, long earlyCredit) {
        if (rows.isEmpty() || rows.size() != rows.get(0).batchSize) return List.of();
        Trade first = rows.get(0);
        if (first.collectBatch == null || v.coins < 0 || v.coins > Integer.MAX_VALUE)
            return List.of();
        List<Trade> delivered = new ArrayList<>();
        Set<Integer> items = new HashSet<>(), slots = new HashSet<>();
        if (earlyCredit < 0 || earlyCredit > Integer.MAX_VALUE - first.batchBase) return List.of();
        long expected = first.batchBase + earlyCredit;
        for (Trade t : rows) {
            if (!Objects.equals(first.collectBatch, t.collectBatch)
                    || t.batchSize != rows.size() || t.batchBase != first.batchBase
                    || t.receiptStarted != first.receiptStarted || t.receiptWorld != v.world
                    || !items.add(t.item) || !slots.add(t.slot) || t.batchCredit < 0)
                return List.of();
            Trade.Offer offer = v.offers.get(t.slot);
            int stock = v.inventory.getOrDefault(t.item, 0);
            if (offer != null) {
                if (!t.collecting() || !t.sameCollection(offer) || stock != 0)
                    return List.of();
                continue;
            }
            if (v.occupied.contains(t.item) || stock != t.batchStock) return List.of();
            if (t.batchCredit > Integer.MAX_VALUE - expected) return List.of();
            expected += t.batchCredit;
            if (t.collecting()) delivered.add(t);
        }
        if (v.coins == expected) return delivered;
        // A single outstanding sale can be reconciled from the exact residual
        // only when all other batch members are fully delivered and their
        // credits are fixed. The residual must satisfy the existing sale
        // receipt constraints and the recorded gross, never exceed either.
        if (rows.stream().noneMatch(t -> v.offers.containsKey(t.slot))) {
            List<Trade> sales = delivered.stream()
                    .filter(t -> t.phase == Trade.Phase.COLLECT_SELL && t.batchCredit > 0)
                    .collect(java.util.stream.Collectors.toList());
            if (sales.size() == 1) {
                Trade sale = sales.get(0);
                long actual = v.coins - (expected - sale.batchCredit);
                long gross = sale.saleValue - sale.valueBefore - sale.earlySaleCredit;
                // Only a plausible tax difference is attributable. A receipt
                // above recorded gross or below the listed net remains disputed.
                int units = sale.sold - sale.soldBefore;
                if (units > 0 && actual >= sale.batchCredit && actual <= gross
                        && actual >= gross - Math.min(5_000_000L * units, gross / 50)) {
                    Trade adjusted = Trade.read(sale.snapshot());
                    adjusted.batchCredit = actual;
                    delivered.set(delivered.indexOf(sale), adjusted);
                    return delivered;
                }
            }
        }
        // Inventory-only purchases have no monetary receipt to allocate.
        // Their exact stock and vanished offer prove delivery independently
        // of a disputed cash movement. Never credit the unexplained balance.
        return delivered.stream()
                .filter(t -> t.phase == Trade.Phase.COLLECT_BUY && t.batchCredit == 0
                        && t.batchStock > 0)
                .collect(java.util.stream.Collectors.toList());
    }

    /**
     * Recover a partial sale collected by the same global button as a
     * terminal batch. Only a uniquely matching persisted fill is accepted.
     * A checkpoint on the seller is durable before the refund is settled.
     */
    static Trade earlySaleReceipt(List<Trade> rows, Collection<Trade> all,
                                  StandaloneFlipperScript.View v) {
        if (rows.isEmpty()) return null;
        Trade first = rows.get(0);
        if (first.collectBatch == null || rows.size() != first.batchSize) return null;
        long expected = first.batchBase;
        for (Trade t : rows) {
            if (v.offers.containsKey(t.slot) || t.batchCredit < 0) return null;
            expected += t.batchCredit;
        }
        long extra = v.coins - expected;
        if (extra <= 0 || verifiedSubset(rows, v, extra).size()
                != rows.stream().filter(Trade::collecting).count()) return null;
        Trade found = null;
        for (Trade t : all) {
            if (t.phase != Trade.Phase.SELLING || t.offerWorld != v.world
                    || !t.dispatched || rows.stream().anyMatch(x -> x.id.equals(t.id))) continue;
            if (first.collectBatch.equals(t.earlySaleBatch)) return null;
            Trade.Offer offer = v.offers.get(t.slot);
            int units = t.sold - t.soldBefore;
            long gross = t.saleValue - t.valueBefore;
            if (offer == null || offer.item != t.item || offer.price != t.sell
                    || offer.quantity != t.units() - t.soldBefore
                    || offer.filled < units || offer.value < gross
                    || !("SELLING".equals(offer.state) || terminal(offer))
                    || units <= 0 || gross != (long) t.sell * units
                    || v.inventory.containsKey(t.item)) continue;
            long unpaid = gross - StandaloneFlipperStrategy.tax(t.sell) * units - t.earlySaleCredit;
            if (unpaid != extra) continue;
            if (found != null) return null;
            found = Trade.read(t.snapshot());
            found.earlySaleCredit += extra;
            found.earlySaleBatchCredit = extra;
            found.earlySaleBatch = first.collectBatch;
        }
        return found;
    }

    /**
     * Recover a disappeared group only when every position is accounted for
     * by exact inventory stock and a common cash checkpoint. No market
     * estimates, balance rebasing, or unverified profit are used.
     */
    static List<Trade> missingReceipts(List<Trade> rows, Collection<Trade> all,
                                      StandaloneFlipperScript.View v, int retries) {
        if (rows.isEmpty() || !v.offers.isEmpty() || !v.occupied.isEmpty()
                || v.coins < 0 || v.coins > Integer.MAX_VALUE) return List.of();
        Trade first = rows.get(0);
        if (first.collectBatch == null || rows.size() != first.batchSize
                || first.batchBase < 0 || first.receiptStarted <= 0) return List.of();
        Set<String> ids = new HashSet<>();
        Set<Integer> items = new HashSet<>(), slots = new HashSet<>();
        List<Trade> candidates = new ArrayList<>();
        long expected = first.batchBase;
        for (Trade t : rows) {
            if (!Objects.equals(first.collectBatch, t.collectBatch)
                    || t.batchBase != first.batchBase || t.batchSize != rows.size()
                    || t.receiptStarted != first.receiptStarted || t.receiptWorld != v.world
                    || !ids.add(t.id) || !items.add(t.item) || !slots.add(t.slot)
                    || t.batchCredit < 0 || v.inventory.getOrDefault(t.item, 0) != t.batchStock)
                return List.of();
            expected += t.batchCredit;
            if (t.collecting()) candidates.add(t);
        }
        // Restrict inference to one vanished sell and one vanished buy,
        // both submitted before the original collection checkpoint.
        Trade seller = null, buyer = null;
        for (Trade t : all) {
            if (ids.contains(t.id)) continue;
            // A previously checkpointed recovery result remains part of the proof.
            if (first.collectBatch.equals(t.missingReceiptBatch)) {
                if (!items.add(t.item) || !slots.add(t.slot)
                        || v.inventory.getOrDefault(t.item, 0) != t.missingReceiptStock
                        || t.missingReceiptCredit < 0
                        || (t.phase != Trade.Phase.COMPLETE && t.phase != Trade.Phase.HELD
                            && t.phase != Trade.Phase.CANCELLED && t.phase != Trade.Phase.ARCHIVED))
                    return List.of();
                expected += t.missingReceiptCredit;
                continue;
            }
            if (t.finished()) continue;
            if (!t.dispatched || t.offerWorld != v.world || t.created > first.receiptStarted
                    || !items.add(t.item) || !slots.add(t.slot) || t.bankUnits != 0
                    || t.earlySaleCredit != 0) return List.of();
            if (t.phase == Trade.Phase.SELLING && seller == null) seller = t;
            else if (t.phase == Trade.Phase.BUYING && buyer == null) buyer = t;
            else return List.of();
        }
        List<Trade> recovered = new ArrayList<>();
        if (buyer != null) {
            int stock = v.inventory.getOrDefault(buyer.item, 0);
            // The missing purchase is fully delivered at its recorded bid.
            // Any price improvement would require additional independent evidence.
            if (stock != buyer.requested || buyer.purchased <= 0
                    || buyer.cost != (long) buyer.buy * buyer.purchased) return List.of();
            Trade t = Trade.read(buyer.snapshot());
            t.observe(new Trade.Offer(t.item, t.slot, t.requested, stock,
                    t.buy, (long) t.buy * stock, "BOUGHT"));
            if (t.phase == Trade.Phase.REVIEW) return List.of();
            t.beginCollection(first.batchBase);
            t.batchCredit = 0;
            t = settle(t, v, retries);
            if (t.phase != Trade.Phase.HELD) return List.of();
            t.missingReceiptBatch = first.collectBatch;
            t.missingReceiptCredit = 0;
            t.missingReceiptStock = stock;
            recovered.add(t);
        }
        if (seller != null) {
            if (v.inventory.getOrDefault(seller.item, 0) != 0
                    || seller.sold <= seller.soldBefore
                    || seller.saleValue - seller.valueBefore != (long) seller.sell * (seller.sold - seller.soldBefore))
                return List.of();
            Trade t = Trade.read(seller.snapshot());
            int units = t.units() - t.soldBefore;
            long gross = (long) t.sell * units;
            long net = gross - StandaloneFlipperStrategy.tax(t.sell) * units;
            t.observe(new Trade.Offer(t.item, t.slot, units, units, t.sell, gross, "SOLD"));
            if (t.phase == Trade.Phase.REVIEW) return List.of();
            t.beginCollection(first.batchBase);
            t.batchCredit = net;
            t = settle(t, v, retries);
            if (t.phase != Trade.Phase.COMPLETE) return List.of();
            t.missingReceiptBatch = first.collectBatch;
            t.missingReceiptCredit = net;
            t.missingReceiptStock = 0;
            expected += net;
            recovered.add(t);
        }
        if (expected != v.coins) return List.of();
        // Keep original pending receipt until all additional results are durable.
        for (Trade t : candidates) {
            Trade settled = settle(t, v, retries);
            if (settled.phase == Trade.Phase.REVIEW || settled.collecting()) return List.of();
            recovered.add(settled);
        }
        return recovered;
    }

    // After a bounded delivery window, detach vanished legs without settling
    // or attributing cash. Preserve the original batch and receipt checkpoint.
    static Trade detachExpired(List<Trade> rows, StandaloneFlipperScript.View v, long now) {
        if (rows.isEmpty() || v.coins < 0 || v.coins > Integer.MAX_VALUE) return null;
        Trade first = rows.get(0);
        if (first.collectBatch == null || rows.size() != first.batchSize
                || first.receiptStarted <= 0 || now - first.receiptStarted < 30000
                || v.world != first.receiptWorld) return null;
        if (rows.stream().anyMatch(t -> !Objects.equals(t.collectBatch, first.collectBatch)
                || t.batchSize != rows.size() || t.batchBase != first.batchBase
                || t.receiptStarted != first.receiptStarted || t.receiptWorld != v.world
                || AutomaticReview.matching(t, v))) return null;
        for (Trade t : rows) {
            if (!t.collecting()) continue;
            Trade result = Trade.read(t.snapshot());
            result.review("Collection unconfirmed");
            result.detachedBatchReceipt = true;
            return result;
        }
        return null;
    }

    static String pendingBlocker(List<Trade> rows, StandaloneFlipperScript.View v) {
        if (rows.isEmpty()) return "No persisted collection members";
        Trade first = rows.get(0);
        if (rows.size() != first.batchSize) return "Incomplete collection checkpoint";
        long expected = first.batchBase;
        for (Trade t : rows) expected += t.batchCredit;
        if (v.coins != first.batchBase && v.coins != expected)
            return "GP mismatch: actual=" + v.coins + " before=" + first.batchBase + " expected=" + expected;
        for (Trade t : rows) {
            Trade.Offer offer = v.offers.get(t.slot);
            int stock = v.inventory.getOrDefault(t.item, 0);
            if (t.receiptWorld != v.world) return t.name + " - receipt world mismatch";
            if (offer != null && !t.sameCollection(offer)) return t.name + " - offer changed";
            if (offer == null && stock != t.batchStock)
                return t.name + " - received stock=" + stock + " expected=" + t.batchStock;
            if (offer != null && stock != 0) return t.name + " - offer and inventory both present";
        }
        if (v.offers.values().stream().filter(GlobalCollection::terminal).count() > rows.size())
            return "Additional completed offers require batch expansion";
        return "Unverified remaining receipts: " + rows.stream().filter(Trade::collecting)
                .map(t -> t.name + " stock=" + v.inventory.getOrDefault(t.item, 0)
                        + "/" + t.batchStock + " credit=" + t.batchCredit)
                .collect(java.util.stream.Collectors.joining("; "))
                + " GP=" + v.coins + " expected=" + expected + " spaces=" + v.spaces;
    }

    static boolean live(List<Trade> rows, StandaloneFlipperScript.View v) {
        if (rows.isEmpty() || rows.size() != rows.get(0).batchSize) return false;
        Trade first = rows.get(0);
        long expected = first.batchBase, credit = 0;
        int spaces = 0, pending = 0;
        Set<Integer> slots = new HashSet<>(), items = new HashSet<>();
        for (Trade t : rows) {
            if (t.batchSize != rows.size() || !Objects.equals(t.collectBatch, first.collectBatch)
                    || t.receiptStarted != first.receiptStarted || t.batchBase != first.batchBase
                    || t.receiptWorld != v.world || !slots.add(t.slot) || !items.add(t.item)
                    || t.batchCredit < 0) return false;
            if (t.collecting()) {
                if (!t.sameCollection(v.offers.get(t.slot)) || v.inventory.containsKey(t.item))
                    return false;
                pending++;
                if (t.batchStock > 0) spaces += 2;
                credit += t.batchCredit;
            } else {
                if (v.offers.containsKey(t.slot) || v.occupied.contains(t.item)
                        || v.inventory.getOrDefault(t.item, 0) != t.batchStock) return false;
                expected += t.batchCredit;
            }
        }
        if (pending == 0 || v.coins != expected || credit > Integer.MAX_VALUE - expected)
            return false;
        int terminal = 0;
        for (Trade.Offer o : v.offers.values()) {
            if (terminal(o)) {
                terminal++;
                if (rows.stream().noneMatch(t -> t.collecting() && t.sameCollection(o))) return false;
            } else if (!"BUYING".equals(o.state) && !"SELLING".equals(o.state)) return false;
        }
        return terminal == pending && spaces + (credit > 0 && v.coins == 0 ? 1 : 0) <= v.spaces;
    }

    static boolean received(List<Trade> rows, StandaloneFlipperScript.View v) {
        if (rows.isEmpty() || rows.size() != rows.get(0).batchSize
                || rows.stream().anyMatch(t -> t.batchSize != rows.size()
                        || !Objects.equals(t.collectBatch, rows.get(0).collectBatch)
                        || t.receiptStarted != rows.get(0).receiptStarted)) return false;
        long base = rows.get(0).batchBase, total = 0;
        Set<Integer> items = new HashSet<>();
        for (Trade t : rows) {
            if (t.batchBase != base || t.batchSize != rows.size() || t.receiptWorld != v.world
                    || !items.add(t.item) || v.occupied.contains(t.item)
                    || v.offers.containsKey(t.slot)
                    || v.inventory.getOrDefault(t.item, 0) != t.batchStock
                    || t.batchCredit < 0 || t.batchCredit > Integer.MAX_VALUE - base - total)
                return false;
            total += t.batchCredit;
        }
        return v.coins == base + total;
    }

    static Trade settle(Trade t, StandaloneFlipperScript.View v, int retries) {
        Trade result = Trade.read(t.snapshot());
        result.coinsBefore = v.coins - t.batchCredit;
        result.settle(v.inventory.getOrDefault(t.item, 0), v.coins, retries);
        result.coinsBefore = t.coinsBefore;
        return result;
    }
}
