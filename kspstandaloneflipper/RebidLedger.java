package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Session-only evidence. Never rebase a persisted submission or collection balance. */
final class RebidLedger {
    private final Set<String> debits = new HashSet<>();
    private final Map<Integer, Trade> eligible = new HashMap<>();
    private long balance = -1;
    private int world;

    void clear() {
        debits.clear();
        eligible.clear();
        balance = -1;
    }

    void observe(SlotBook positions, int currentWorld, long gp, long now, int limit) {
        if (world != currentWorld) clear();
        world = currentWorld;
        boolean pending =
                positions.open.stream()
                        .anyMatch(t -> t.collecting() || t.phase == Trade.Phase.BUY_INTENT);
        if (!pending && balance >= 0 && balance != gp) clear();
        eligible.values()
                .removeIf(
                        t -> now < t.updated || now - t.updated >= 30000 || t.buyReprices >= limit);
        debits.removeIf(
                id ->
                        positions.open.stream()
                                .noneMatch(
                                        t ->
                                                t.id.equals(id)
                                                        && (t.buying()
                                                                || t.phase
                                                                        == Trade.Phase
                                                                                .COLLECT_BUY)));
    }

    private void movement(long before, long after) {
        if (balance >= 0 && balance != before) clear();
        balance = after;
    }

    void debit(Trade t, long gp) {
        if (t.phase != Trade.Phase.BUYING
                || !t.dispatched
                || t.submissionCoins - gp != (long) t.buy * t.requested) {
            clear();
            return;
        }
        movement(t.submissionCoins, gp);
        debits.add(t.id);
    }

    // Only called after settlement and the durable journal write.
    boolean settled(Trade t, long gp, int limit) {
        if (t.phase == Trade.Phase.REVIEW) {
            clear();
            return false;
        }
        movement(t.coinsBefore, gp);
        boolean tracked = debits.remove(t.id);
        if (!t.refundedBuy(gp, limit, tracked)) return false;
        eligible.put(t.item, t);
        return true;
    }

    Trade get(int item) {
        return eligible.get(item);
    }

    void remove(int item) {
        eligible.remove(item);
    }
}
