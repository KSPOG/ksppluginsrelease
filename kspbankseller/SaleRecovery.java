package net.runelite.client.plugins.microbot.kspbankseller;

import java.util.HashMap;
import java.util.Map;

/** Per-record reconciliation: tolerate transient client updates, never invent a sale receipt. */
final class SaleRecovery {
    enum Decision { VALID, UNAVAILABLE, WAIT, RETIRE }
    enum CollectionDecision { CREDIT, RESUME, RETIRE }

    /** Called only after stable observations of an interrupted collection. */
    static CollectionDecision collection(BankSellerClient.View view, SaleJournal.Entry e) {
        SalePolicy.Offer offer = view.offer(e.slot);
        if (!view.same(e) || !view.absent(e) || offer == null) return CollectionDecision.RETIRE;
        if (e.phase == SaleJournal.Phase.COLLECT && offer.empty()) return CollectionDecision.CREDIT;
        if (offer.owns(e)) return CollectionDecision.RESUME;
        return CollectionDecision.RETIRE;
    }
    /** After stable observations, a failed submit with the entire exact stack still held
     * and no matching open order can safely return to the queue. Do not retry partial/unknown stock. */
    static boolean canRequeueSubmit(BankSellerClient.View view, SaleJournal.Entry e) {
        if (view == null || e == null || e.phase != SaleJournal.Phase.SUBMIT
                || !view.same(e) || !view.usable || !view.nearGe || view.pin
                || !view.inventoryReady || !view.held(e) || view.setup || view.prompt || view.gePopup
                || view.capacity <= 0 || view.offers.size() < view.capacity
                || e.slot < 0 || e.slot >= view.capacity || view.offer(e.slot) == null
                || !view.offer(e.slot).empty()
                || view.occupied.contains(e.id) || view.occupied.contains(e.rawId)) return false;
        for (int i = 0; i < view.capacity; i++) {
            SalePolicy.Offer offer = view.offer(i);
            if (offer == null || (!offer.empty() && (offer.id == e.id || offer.id == e.rawId))) return false;
        }
        return true;
    }

    private static final long MIN_STABLE_NANOS = 1_200_000_000L;
    private static final class Observation {
        final String key;
        final long since;
        int reads;
        Observation(String key, long now) { this.key = key; since = now; reads = 1; }
    }
    private final Map<Integer,Observation> observations = new HashMap<>();

    Decision inspect(BankSellerClient.View view, SaleJournal.Entry e, long now) {
        if (view == null || !view.same(e) || !view.inventoryReady) { clear(e.id); return Decision.UNAVAILABLE; }
        if (e.phase == SaleJournal.Phase.LIVE) {
            SalePolicy.Offer offer = view.offer(e.slot);
            if (view.offers.size() < view.capacity || view.capacity <= 0) { clear(e.id); return Decision.UNAVAILABLE; }
            // A persistent missing slot entry in an otherwise complete array is
            // uncertain ownership, not a confirmed empty/free offer slot.
            if (offer != null && offer.owns(e) && view.absent(e)) { clear(e.id); return Decision.VALID; }
            return confirm(e.id, stableKey(view,e),now) ? Decision.RETIRE : Decision.WAIT;
        }
        if (e.phase == SaleJournal.Phase.HELD || e.phase == SaleJournal.Phase.QUEUED) {
            if (view.held(e) && !view.occupied.contains(e.id) && !view.occupied.contains(e.rawId)) {
                clear(e.id); return Decision.VALID;
            }
            if (view.offers.size() < view.capacity) { clear(e.id); return Decision.UNAVAILABLE; }
            return confirm(e.id,stableKey(view,e),now) ? Decision.RETIRE : Decision.WAIT;
        }
        return Decision.UNAVAILABLE;
    }

    boolean confirm(int id, String key, long now) {
        Observation previous = observations.get(id);
        if (previous == null || !previous.key.equals(key)) {
            observations.put(id, new Observation(key, now));
            return false;
        }
        previous.reads++;
        return previous.reads >= 3 && now - previous.since >= MIN_STABLE_NANOS;
    }

    void clear(int id) { observations.remove(id); }

    /** Hold identity stable, not changing fill counters on a foreign/active offer. */
    static String stableKey(BankSellerClient.View v, SaleJournal.Entry e) {
        return describe(v,e,false);
    }

    static String fingerprint(BankSellerClient.View v, SaleJournal.Entry e) {
        return describe(v,e,true);
    }

    private static String describe(BankSellerClient.View v, SaleJournal.Entry e, boolean progress) {
        SalePolicy.Offer o = v.offer(e.slot);
        return "expected=" + e.id + "/" + e.quantity + "@" + e.price + " slot=" + (e.slot+1)
                + " actual=" + (o == null ? "unavailable" : o.state + ":" + o.id + "/" + o.quantity
                + "@" + o.price + (progress ? " sold=" + o.sold + " spent=" + o.spent : ""))
                + " invOriginal=" + v.count(e.id) + " invRaw=" + v.count(e.rawId)
                + " listed=" + (v.occupied.contains(e.id) || v.occupied.contains(e.rawId));
    }
}
