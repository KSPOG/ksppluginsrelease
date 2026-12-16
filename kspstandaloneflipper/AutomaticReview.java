package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

/** Session-local bank evidence. Isolation never changes the journal or credits a sale. */
final class AutomaticReview {
    final Map<String, String> isolated = new HashMap<>();
    final Set<Integer> historyItems = new HashSet<>();
    private final Map<String, ReviewEvidence> samples = new HashMap<>();
    private int world;
    private long started, sampled;
    private final ReviewSchedule retries = new ReviewSchedule();
    private final Map<String, Trade> checking = new HashMap<>();
    boolean opening;

    static boolean eligible(Trade t) {
        return t.phase == Trade.Phase.REVIEW && t.dispatched && t.purchased == t.requested
                && t.cost == (long) t.requested * t.buy && t.sold == 0 && t.proceeds == 0
                && t.saleValue == 0 && t.reprices == 0
                && ("BOUGHT".equals(t.terminal) || t.terminal.isEmpty())
                && ((t.receiptPhase == Trade.Phase.COLLECT_BUY && t.awaitingReceipt())
                        || (t.receiptPhase == null && OrphanRecovery.MISSING.equals(t.reason)));
    }

    static boolean matching(Trade t, StandaloneFlipperScript.View v) {
        return v.occupied.contains(t.item)
                || v.offers.values().stream().anyMatch(o -> o.item == t.item);
    }

    // A fully paid terminal purchase has no cash receipt left to allocate.
    // Stable bank evidence may quarantine its missing stock without claiming
    // ownership of pre-existing bank items or inventing a sale.
    static boolean missingPaidPurchase(Trade t, StandaloneFlipperScript.View v) {
        return eligible(t) && t.awaitingReceipt()
                && t.receiptPhase == Trade.Phase.COLLECT_BUY
                && "BOUGHT".equals(t.terminal) && t.receiptWorld == v.world
                && v.freshBank && v.bankEpoch > 0 && v.bank >= 0
                && !matching(t, v) && v.inventory.getOrDefault(t.item, 0) == 0;
    }

    boolean refresh(SlotBook book, StandaloneFlipperScript.View v) {
        int count = isolated.size();
        if (world != v.world) {
            reset();
            world = v.world;
        }
        retries.retain(book);
        historyItems.addAll(v.historyItems);
        historyItems.retainAll(book.items);
        isolated.keySet().removeIf(id -> book.open.stream().noneMatch(t -> id.equals(t.id)
                && eligible(t) && !matching(t, v) && !v.inventory.containsKey(t.item)));
        return count != isolated.size();
    }

    void reset() {
        isolated.clear();
        historyItems.clear();
        cancel();
    }

    void cancel() {
        finish(0);
        retries.clear();
    }

    boolean needed(SlotBook book, StandaloneFlipperScript.View v, long now) {
        checking.clear();
        for (Trade t : book.open) {
            if (eligible(t) && !isolated.containsKey(t.id) && !t.missingStockQuarantined && !matching(t, v)
                    && t.slot < v.capacity && retries.pending(t, v.world, now) == null)
                checking.put(t.id, t);
        }
        return !checking.isEmpty();
    }

    boolean expired(long now) {
        if (started == 0) started = now;
        return now < started || now - started > 15000;
    }

    void finish(long now) {
        opening = false;
        samples.clear();
        sampled = started = 0;
        if (now > 0) for (Trade t : checking.values())
            retries.defer(t, world, now, "Purchase evidence pending");
        checking.clear();
    }

    boolean sampling() {
        return sampled != 0;
    }

    // Sample all affected transactions together. Return at most one state change per write.
    Trade inspect(SlotBook book, StandaloneFlipperScript.View v, long now,
            StandaloneFlipperJournal journal, Properties last, ReceiptRecovery receipts)
            throws IOException {
        if (!v.freshBank || v.bankEpoch <= 0 || v.bank < 0 || v.world != world) {
            samples.clear();
            sampled = 0;
            return null;
        }
        if (v.name == null || v.world <= 0) return null;
        if (sampled == 0 || now < sampled || now - sampled > 5000) {
            samples.clear();
            for (Trade t : book.open) {
                if (!eligible(t) || matching(t, v) || t.slot >= v.capacity
                        || retries.pending(t, v.world, now) != null) continue;
                ReviewEvidence proof = journal.inspect(t, v, now, last, receipts);
                if (proof != null && (proof.buySide || "BOUGHT".equals(t.terminal) || missingPaidPurchase(t, v)))
                    samples.put(t.id, proof);
            }
            sampled = now;
            return null;
        }
        if (now - sampled < 750) return null;
        Trade recovered = null;
        for (Trade t : book.open) {
            ReviewEvidence proof = samples.get(t.id);
            if (proof == null || !proof.matches(t, v) || matching(t, v)) continue;
            int held = v.inventory.getOrDefault(t.item, 0);
            long banked = v.bankItems.getOrDefault(t.item, 0L);
            if (held == 0 && banked == 0 && missingPaidPurchase(t, v) && !t.missingStockQuarantined && recovered == null) {
                recovered = Trade.read(t.snapshot());
                recovered.missingStockQuarantined = true;
            }
            if (held == 0 && (missingPaidPurchase(t, v) || proof.verifiedPurchase)) {
                isolated.put(t.id, "Reserved • inventory 0 • bank " + banked
                        + (historyItems.contains(t.item) ? " • history item seen" : "")
                        + " • outcome unknown");
            } else if (recovered == null && held == t.purchased && banked == 0
                    && t.receiptPhase == null && proof.verifiedPurchase && "BOUGHT".equals(t.terminal)) {
                // A terminal, fully debited buy at the bid has no refund to assign.
                recovered = Trade.read(t.snapshot());
                recovered.phase = Trade.Phase.HELD;
                recovered.reason = "Recovered from terminal buy, verified debit and exact stock";
            }
        }
        samples.clear();
        sampled = 0;
        return recovered;
    }
}
