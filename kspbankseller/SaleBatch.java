package net.runelite.client.plugins.microbot.kspbankseller;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/** Inventory capacity is independent of GE offer capacity. */
final class SaleBatch {
    static final int INVENTORY_CAPACITY = 28;
    static final int GE_CAPACITY = 8;
    static final int MAX_RECORDS = INVENTORY_CAPACITY + GE_CAPACITY;
    private SaleBatch() { }

    static boolean inventoryQueued(SaleJournal.Entry e) {
        return e.phase == SaleJournal.Phase.WITHDRAW || e.phase == SaleJournal.Phase.HELD
                || e.phase == SaleJournal.Phase.QUEUED;
    }

    static boolean occupiesOffer(SaleJournal.Entry e) { return !inventoryQueued(e); }

    static boolean canQueue(BankSellerClient.View view, Collection<SaleJournal.Entry> entries) {
        if (!view.inventoryReady || view.free <= 0 || entries.size() >= MAX_RECORDS) return false;
        int queued = 0;
        for (SaleJournal.Entry e : entries) {
            if (e.phase == SaleJournal.Phase.QUEUED) return false; // drain this trip before another withdrawal
            if (inventoryQueued(e)) queued++;
        }
        return queued < INVENTORY_CAPACITY;
    }

    static int nextSlot(BankSellerClient.View view, Collection<SaleJournal.Entry> entries, int configuredLimit) {
        int limit = Math.min(view.capacity, Math.max(1, Math.min(GE_CAPACITY, configuredLimit)));
        int active = 0;
        Set<Integer> reserved = new HashSet<>();
        for (SaleJournal.Entry e : entries) if (occupiesOffer(e)) {
            active++;
            reserved.add(e.slot);
        }
        if (active >= limit || view.offers.size() < view.capacity) return -1;
        for (int slot = 0; slot < view.capacity; slot++) {
            SalePolicy.Offer offer = view.offer(slot);
            if (!reserved.contains(slot) && offer != null && offer.empty()) return slot;
        }
        return -1;
    }

    static Set<Integer> occupied(BankSellerClient.View view, Collection<SaleJournal.Entry> entries) {
        Set<Integer> ids = new HashSet<>(view.occupied);
        for (SaleJournal.Entry e : entries) { ids.add(e.id); ids.add(e.rawId); }
        return ids;
    }

    static boolean conflicts(Collection<SaleJournal.Entry> entries, SalePolicy.Stock stock) {
        for (SaleJournal.Entry e : entries)
            if (e.id == stock.id || e.rawId == stock.id || e.id == stock.rawId || e.rawId == stock.rawId) return true;
        return false;
    }
}
