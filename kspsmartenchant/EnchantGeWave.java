package net.runelite.client.plugins.microbot.kspsmartenchant;

import net.runelite.client.plugins.microbot.util.grandexchange.GrandExchangeSlots;

import java.util.Map;

/** Pure scheduling and ownership policy for one wave of independent GE offers. */
final class EnchantGeWave {
    private EnchantGeWave() {}

    static EnchantGeOrder nextUnsubmitted(Iterable<EnchantGeOrder> orders) {
        for (EnchantGeOrder order : orders)
            if (order.submittedAt == 0) return order;
        return null;
    }

    static long queuedCost(Iterable<EnchantGeOrder> orders) {
        long total=0;
        for (EnchantGeOrder order : orders)
            if (order.buy && order.submittedAt == 0) total+=(long)order.quantity*order.price;
        return total;
    }

    static long outstandingCost(Iterable<EnchantGeOrder> orders) {
        long total=0;
        for (EnchantGeOrder order : orders)
            if (order.buy) total+=(long)order.quantity*order.price;
        return total;
    }

    static GrandExchangeSlots freeSlot(Map<GrandExchangeSlots,EnchantGeOrder.Snapshot> slots,
                                       Map<GrandExchangeSlots,EnchantGeOrder> owned, int maxSlots) {
        for (GrandExchangeSlots slot : GrandExchangeSlots.values()) {
            if (slot.ordinal() >= maxSlots) break;
            EnchantGeOrder.Snapshot s=slots.get(slot);
            if (s!=null && s.empty() && !owned.containsKey(slot)) return slot;
        }
        return null;
    }

    static boolean coversSlots(Map<GrandExchangeSlots,EnchantGeOrder.Snapshot> slots,int maxSlots) {
        if (maxSlots<=0 || maxSlots>GrandExchangeSlots.values().length) return false;
        for (GrandExchangeSlots slot:GrandExchangeSlots.values()) {
            if (slot.ordinal()>=maxSlots) break;
            if (slots.get(slot)==null) return false;
        }
        return true;
    }

    static boolean validOwned(EnchantGeOrder o,EnchantGeOrder.Snapshot s) {
        return o.matches(s) && s.filled>=o.lastFilled && s.filled<=o.quantity && s.spent>=o.lastSpent
            && (o.terminal==null || sameSnapshot(o.terminal,s));
    }

    static boolean allTerminal(Map<GrandExchangeSlots,EnchantGeOrder.Snapshot> slots,
                               Map<GrandExchangeSlots,EnchantGeOrder> owned) {
        if (owned.isEmpty()) return false;
        for (Map.Entry<GrandExchangeSlots,EnchantGeOrder> e : owned.entrySet()) {
            EnchantGeOrder o=e.getValue();
            EnchantGeOrder.Snapshot s=slots.get(e.getKey());
            if (o.pendingPrice>0 || !validOwned(o,s) || o.active(s)) return false;
        }
        return true;
    }

    /** Overview Collect can collect partial fills of other offers too. Refuse all foreign offers. */
    static boolean hasForeignOffer(Map<GrandExchangeSlots,EnchantGeOrder.Snapshot> slots,
                                   Map<GrandExchangeSlots,EnchantGeOrder> owned) {
        for (Map.Entry<GrandExchangeSlots,EnchantGeOrder.Snapshot> e : slots.entrySet())
            if (!e.getValue().empty() && !owned.containsKey(e.getKey())) return true;
        return false;
    }

    static boolean mayCollect(Map<GrandExchangeSlots,EnchantGeOrder.Snapshot> slots,
                              Map<GrandExchangeSlots,EnchantGeOrder> owned) {
        return allTerminal(slots,owned) && !hasForeignOffer(slots,owned);
    }

    static boolean sameSnapshot(EnchantGeOrder.Snapshot a, EnchantGeOrder.Snapshot b) {
        return a!=null && b!=null && a.id==b.id && a.quantity==b.quantity && a.price==b.price
            && a.filled==b.filled && a.spent==b.spent && a.state==b.state;
    }

    static boolean confirmedCollected(EnchantGeOrder order, EnchantGeOrder.Snapshot observed) {
        return order.collectionStarted && order.terminal!=null && observed!=null && observed.empty();
    }
}
