package net.runelite.client.plugins.microbot.kspbankseller;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.HashSet;
import java.util.Set;

/** The overview button is global. Verify managed slots; permit collecting unmanaged results only when configured. */
final class SaleCollection {
    private SaleCollection() { }

    static boolean pending(SaleJournal.Entry e) {
        return e.phase == SaleJournal.Phase.COLLECT || e.phase == SaleJournal.Phase.COLLECT_WATCH;
    }

    /** All live offers are journaled, including active sales that might finish during the request. */
    static List<SaleJournal.Entry> prepare(BankSellerClient.View view, Collection<SaleJournal.Entry> entries) {
        return prepare(view, entries, false);
    }

    static List<SaleJournal.Entry> prepare(BankSellerClient.View view, Collection<SaleJournal.Entry> entries, boolean allowExternal) {
        if (!view.overview() || !ownedOverview(view, entries, allowExternal)) return List.of();
        List<SaleJournal.Entry> result = new ArrayList<>();
        boolean hasTerminal = false;
        for (SaleJournal.Entry e : entries) {
            if (e.phase == SaleJournal.Phase.QUEUED || e.phase == SaleJournal.Phase.HELD) {
                result.add(e); continue;
            }
            if (e.phase != SaleJournal.Phase.LIVE) return List.of();
            SalePolicy.Offer offer = view.offer(e.slot);
            if (offer.terminal()) { result.add(e.collect(offer)); hasTerminal = true; }
            else result.add(e.watchCollection(offer));
        }
        return hasTerminal || allowExternal && !externalTerminalSlots(view, entries).isEmpty()
                ? List.copyOf(result) : List.of();
    }

    /** Recheck after the atomic journal write; strict mode rejects any unmanaged offer. */
    static boolean canDispatch(BankSellerClient.View view, Collection<SaleJournal.Entry> entries) {
        return canDispatch(view, entries, false);
    }

    static boolean canDispatch(BankSellerClient.View view, Collection<SaleJournal.Entry> entries, boolean allowExternal) {
        if (!view.overview() || !ownedOverview(view, entries, allowExternal)) return false;
        boolean terminal = false;
        for (SaleJournal.Entry e : entries) {
            if (e.phase == SaleJournal.Phase.QUEUED || e.phase == SaleJournal.Phase.HELD) continue;
            SalePolicy.Offer offer = view.offer(e.slot);
            if (!pending(e) || e.sold != offer.sold || e.spent != offer.spent) return false;
            if (e.phase == SaleJournal.Phase.COLLECT) {
                if (!offer.terminal()) return false;
                terminal = true;
            } else if (offer.terminal()) return false;
        }
        return terminal || allowExternal && !externalTerminalSlots(view, entries).isEmpty();
    }

    static Set<Integer> externalTerminalSlots(BankSellerClient.View view, Collection<SaleJournal.Entry> entries) {
        Set<Integer> managed = new HashSet<>(), terminal = new HashSet<>();
        if (view == null || view.capacity <= 0 || view.offers.size() < view.capacity) return terminal;
        for (SaleJournal.Entry e : entries) if (SaleBatch.occupiesOffer(e)) managed.add(e.slot);
        for (int i = 0; i < view.capacity; i++) {
            SalePolicy.Offer o = view.offer(i);
            if (!managed.contains(i) && o != null && o.collectableTerminal()) terminal.add(i);
        }
        return terminal;
    }

    private static boolean ownedOverview(BankSellerClient.View view, Collection<SaleJournal.Entry> entries, boolean allowExternal) {
        if (!view.inventoryReady || view.capacity <= 0 || view.offers.size() < view.capacity
                || entries.isEmpty() && !allowExternal) return false;
        Map<Integer, SaleJournal.Entry> bySlot = new HashMap<>();
        for (SaleJournal.Entry e : entries) {
            if (!view.same(e)) return false;
            if (e.phase == SaleJournal.Phase.QUEUED || e.phase == SaleJournal.Phase.HELD) {
                if (!view.held(e)) return false;
                continue;
            }
            if (!view.absent(e) || e.slot < 0 || e.slot >= view.capacity || bySlot.put(e.slot,e) != null)
                return false;
        }
        for (int i = 0; i < view.offers.size(); i++) {
            SalePolicy.Offer o = view.offer(i);
            SaleJournal.Entry owned = bySlot.get(i);
            if (owned != null) {
                if (o == null || !o.owns(owned)) return false;
            } else if (o == null ? i < view.capacity : !allowExternal && !o.empty()) return false;
        }
        return true;
    }

    /** Every initially terminal slot must be empty; watched active slots may still be live.
     * An active slot which disappeared without a proven terminal receipt cannot be accounted for. */
    static boolean complete(BankSellerClient.View view, Collection<SaleJournal.Entry> entries) {
        return complete(view, entries, Set.of());
    }

    static boolean complete(BankSellerClient.View view, Collection<SaleJournal.Entry> entries, Set<Integer> externalSlots) {
        boolean terminal = false;
        for (int slot : externalSlots) {
            SalePolicy.Offer offer = view.offer(slot);
            if (offer == null || !offer.empty()) return false;
            terminal = true;
        }
        for (SaleJournal.Entry e : entries) {
            if (e.phase == SaleJournal.Phase.QUEUED || e.phase == SaleJournal.Phase.HELD) {
                if (!view.same(e) || !view.held(e)) return false;
                continue;
            }
            if (!pending(e)) continue; // Supports a legacy single-slot COLLECT record.
            SalePolicy.Offer offer = view.offer(e.slot);
            if (!view.same(e) || !view.absent(e) || offer == null) return false;
            if (e.phase == SaleJournal.Phase.COLLECT) {
                terminal = true;
                if (!offer.empty()) return false;
            } else if (!offer.owns(e)) return false;
        }
        return terminal;
    }
}
