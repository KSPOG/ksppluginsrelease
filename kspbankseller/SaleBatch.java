package net.runelite.client.plugins.microbot.kspbankseller;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/** Pure bank-trip reservation policy: each withdrawn stack reserves one real empty GE slot. */
final class SaleBatch {
    private SaleBatch() { }

    static int nextSlot(BankSellerClient.View view, Collection<SaleJournal.Entry> entries, int configuredLimit) {
        int limit = Math.min(view.capacity, Math.max(1, Math.min(8, configuredLimit)));
        if (entries.size() >= limit || view.offers.size() < view.capacity || view.free <= 0) return -1;
        Set<Integer> reserved = new HashSet<>();
        for (SaleJournal.Entry e : entries) reserved.add(e.slot);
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
