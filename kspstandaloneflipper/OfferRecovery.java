package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

/** Restore only previously observed managed orders. Never dispatch or collect here. */
final class OfferRecovery {
    private final Map<String, Trade> prior = new HashMap<>();
    private Properties sample;

    // Legacy REVIEW snapshots lack the order side. Keep a prior observed order only if
    // its checksummed GP checkpoint pins the world and the cumulative fields still agree.
    void replay(Trade t, Properties row) {
        if (t.phase == Trade.Phase.REVIEW && t.reviewSide == null && t.offerWorld == 0
                && OrphanRecovery.MISSING.equals(t.reason)) return;
        prior.remove(t.id);
        if (!t.dispatched || (t.phase != Trade.Phase.BUYING && t.phase != Trade.Phase.SELLING)
                || t.offerWorld != 0 || !row.containsKey("gpWorld")) return;
        Trade copy = Trade.read(t.snapshot());
        copy.offerWorld = Integer.parseInt(row.getProperty("gpWorld"));
        prior.put(t.id, copy);
    }

    private Trade withEvidence(Trade t) {
        Trade old = prior.get(t.id);
        if (old == null || t.reviewSide != null || t.offerWorld != 0) return t;
        Trade copy = Trade.read(old.snapshot());
        copy.review(t.reason);
        copy.updated = t.updated;
        copy.sessionStarted = t.sessionStarted;
        copy.elapsedSeconds = t.elapsedSeconds;
        copy.settlementSessionId = t.settlementSessionId;
        copy.reviewSide = null;
        copy.offerWorld = 0;
        if (!copy.snapshot().equals(t.snapshot())) return t;
        copy.reviewSide = old.phase;
        copy.offerWorld = old.offerWorld;
        return copy;
    }
    private long observed;

    void clear() {
        sample = null;
    }

    boolean sampling() {
        return sample != null;
    }

    Trade observe(Trade review, SlotBook book, StandaloneFlipperScript.View v, long now) {
        Trade candidate = match(withEvidence(review), book, v);
        if (candidate == null) {
            clear();
            return null;
        }
        // boughtAt is assigned by observe on the first newly seen fill.
        if (review.boughtAt == 0) candidate.boughtAt = 0;
        Properties key = candidate.snapshot();
        if (!key.equals(sample) || now < observed || now - observed > 4000) {
            sample = key;
            observed = now;
            return null;
        }
        if (now - observed < 750) return null;
        clear();
        if (candidate.purchased > 0 && candidate.boughtAt == 0) candidate.boughtAt = now;
        return candidate;
    }

    private static Trade match(Trade t, SlotBook book, StandaloneFlipperScript.View v) {
        boolean recoverableReason = OrphanRecovery.MISSING.equals(t.reason)
                || "Offer identity or cumulative fill mismatch".equals(t.reason);
        if (t.phase != Trade.Phase.REVIEW || !recoverableReason
                || !t.dispatched || t.offerWorld <= 0 || t.offerWorld != v.world
                || (t.reviewSide != Trade.Phase.BUYING && t.reviewSide != Trade.Phase.SELLING)
                || t.receiptPhase != null || t.abortSent || t.abortAt != 0
                || t.slot >= v.capacity || v.inventory.containsKey(t.item)
                || v.historyOpen || !v.occupied.contains(t.item)) return null;
        Trade.Offer offer = v.offers.get(t.slot);
        if (offer == null || offer.item != t.item || offer.value < 0
                || offer.value > Integer.MAX_VALUE) return null;
        if (!t.terminal.isEmpty() && (!t.terminal.equals(offer.state)
                || offer.filled != (t.reviewSide == Trade.Phase.BUYING ? t.purchased : t.sold - t.soldBefore)
                || offer.value != (t.reviewSide == Trade.Phase.BUYING ? t.cost : t.saleValue - t.valueBefore)))
            return null;
        for (Trade.Offer other : v.offers.values())
            if (other.item == t.item && other.slot != t.slot) return null;
        for (Trade other : book.open)
            if (!other.id.equals(t.id) && other.slot == t.slot && other.phase != Trade.Phase.HELD
                    && other.phase != Trade.Phase.REVIEW)
                return null;
        Trade restored = Trade.read(t.snapshot());
        restored.phase = restored.reviewSide;
        restored.reviewSide = null;
        restored.reason = "";
        restored.observe(offer);
        return restored.phase == Trade.Phase.REVIEW ? null : restored;
    }
}
