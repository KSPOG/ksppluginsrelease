package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;

/** Only verified debit evidence survives a restart. Replacement permissions stay session-local. */
final class RebidLedger {
    private final Set<String> debits = new HashSet<>();
    private final Map<Integer, Trade> eligible = new HashMap<>();
    private long balance = -1;
    private int world;

    RebidLedger copy() {
        RebidLedger result = new RebidLedger();
        result.debits.addAll(debits);
        result.eligible.putAll(eligible);
        result.balance = balance;
        result.world = world;
        return result;
    }

    // Include the movement and its open debit IDs in the same checksummed row as the trade.
    void checkpoint(Properties row) {
        if (world <= 0 || balance < 0) return;
        row.setProperty("gpWorld", Integer.toString(world));
        row.setProperty("gpBalance", Long.toString(balance));
        row.setProperty("gpDebits", String.join(",", new TreeSet<>(debits)));
    }

    boolean restore(Properties row, SlotBook positions, int currentWorld, long gp) {
        clear();
        world = currentWorld;
        if (world <= 0 || !Integer.toString(world).equals(row.getProperty("gpWorld"))) return false;
        long expected = gp;
        // A crash between dispatch and reconciliation leaves the prior GP balance on disk.
        for (Trade t : positions.open) {
            if (t.collecting()) expected = t.coinsBefore;
            if (t.phase == Trade.Phase.BUY_INTENT) expected = t.submissionCoins;
        }
        if (expected < 0 || !Long.toString(expected).equals(row.getProperty("gpBalance")))
            return false;
        Set<String> valid = new HashSet<>();
        for (Trade t : positions.open) {
            if ((t.phase == Trade.Phase.BUYING || t.phase == Trade.Phase.COLLECT_BUY)
                    && t.dispatched
                    && t.submissionCoins >= (long) t.buy * t.requested) valid.add(t.id);
        }
        for (String id : row.getProperty("gpDebits", "").split(","))
            if (valid.contains(id)) debits.add(id);
        balance = expected;
        return !debits.isEmpty();
    }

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

    // Called on a staged copy after settlement, before the atomic journal write.
    boolean settled(Trade t, long gp, int limit) {
        if (t.phase == Trade.Phase.REVIEW && !t.stockReview()) {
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
