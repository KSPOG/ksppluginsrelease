package net.runelite.client.plugins.microbot.kspstandaloneflipper;

/** Single-use proof for one missing buy. No proof survives a restart. */
final class OrphanRecovery {
    static final String MISSING = "Missing offer or unexpected stock";

    enum Action {
        WAIT,
        OPEN_GE,
        CLOSE_GE,
        OPEN_BANK,
        ARCHIVE,
        MANUAL
    }

    private final String id;
    private final String account;
    private final int world;
    private final long coins;
    private final boolean confirmed;
    private final long started;
    private boolean geChecked, requestedGe, requestedBank, requestedClose;
    private long stableSince = -1, previous, bankCoins = -1;
    private int samples;
    private Action last;
    String status = "Checking missing offer";

    OrphanRecovery(Trade trade, String account, int world, long now, int reserve, int budget) {
        this(trade, account, world, now, reserve, budget, 0);
    }

    static boolean legacy(Trade t) {
        return eligible(t) && t.submissionCoins == 0 && t.openingCapital == 0;
    }

    OrphanRecovery(
            Trade trade,
            String account,
            int world,
            long now,
            int reserve,
            int budget,
            long confirmedCoins) {
        confirmed = confirmedCoins > 0;
        if (confirmed && !legacy(trade))
            throw new IllegalArgumentException("Only missing legacy balances may be confirmed");
        id = trade.id;
        this.account = account;
        this.world = world;
        started = previous = now;
        // v2.1.1 stored spendable capital only. A capped value cannot prove a balance.
        coins =
                confirmed
                        ? confirmedCoins
                        : trade.submissionCoins > 0
                                ? trade.submissionCoins
                                : reserve == 0 && trade.openingCapital < budget
                                        ? trade.openingCapital
                                        : 0;
    }

    boolean needsConfirmation() {
        return coins == 0;
    }

    static boolean eligible(Trade t) {
        return t.phase == Trade.Phase.REVIEW
                && MISSING.equals(t.reason)
                && t.purchased == 0
                && t.sold == 0
                && t.cost == 0
                && t.saleValue == 0
                && t.proceeds == 0
                && t.boughtAt == 0
                && t.coinsBefore == 0
                && t.tax == -1
                && t.abortAt == 0
                && !t.abortSent
                && !t.partial
                && t.reprices == 0
                && t.soldBefore == 0
                && t.valueBefore == 0
                && "".equals(t.terminal);
    }

    private Action result(Action action, String message) {
        status = message;
        last = action;
        return action;
    }

    private boolean stable(long now) {
        if (stableSince < 0) stableSince = now;
        return ++samples >= 3 && now - stableSince >= 3000;
    }

    Action observe(
            Trade t,
            StandaloneFlipperScript.View v,
            long now,
            boolean geOpen,
            boolean bankOpen,
            boolean liveBank) {
        if (last == Action.MANUAL) return last;
        if (!eligible(t)
                || !id.equals(t.id)
                || !account.equals(v.name)
                || world <= 0
                || world != v.world
                || t.slot >= v.capacity)
            return result(Action.MANUAL, "Account, world or transaction changed");
        if (confirmed && !legacy(t)) return result(Action.MANUAL, "Legacy record changed");
        if (coins <= 0)
            return result(
                    Action.MANUAL,
                    legacy(t)
                            ? "No GP record - confirm original GP in Transactions > Archive"
                                  + " reviewed trade"
                            : "Opening GP capped or reserved - check capital settings");
        if (coins != v.coins)
            return result(Action.MANUAL, "Expected " + coins + " GP, inventory has " + v.coins);
        if (coins < (long) t.requested * t.buy)
            return result(Action.MANUAL, "Original GP below buy commitment");
        if (!v.offers.isEmpty() || !v.occupied.isEmpty())
            return result(Action.MANUAL, "GE slots occupied - all slots must be empty");
        if (v.inventory.containsKey(t.item))
            return result(Action.MANUAL, "Inventory contains " + t.name);
        if (now < previous || now - started >= 60000)
            return result(Action.MANUAL, "Verification timed out - inspect trade");
        if (now - previous > 5000) {
            samples = 0;
            stableSince = -1;
        }
        previous = now;
        if (now - t.updated < 15000) return result(Action.WAIT, "Waiting for delayed GE updates");
        if (!geChecked) {
            if (bankOpen) {
                samples = 0;
                stableSince = -1;
                return result(Action.WAIT, "Close bank to verify empty GE");
            }
            if (!geOpen) {
                samples = 0;
                stableSince = -1;
                if (requestedGe) return result(Action.WAIT, "Open GE to verify missing buy");
                requestedGe = true;
                return result(Action.OPEN_GE, "Opening GE to verify missing buy");
            }
            if (!stable(now)) return result(Action.WAIT, "Confirming all GE slots empty");
            geChecked = true;
            samples = 0;
            stableSince = -1;
        }
        if (geOpen) {
            samples = 0;
            stableSince = -1;
            if (requestedClose) return result(Action.WAIT, "Close GE to check bank");
            requestedClose = true;
            return result(Action.CLOSE_GE, "GE empty - checking bank");
        }
        if (!bankOpen || !liveBank || v.bank < 0) {
            samples = 0;
            stableSince = -1;
            if (!bankOpen && !requestedBank) {
                requestedBank = true;
                return result(Action.OPEN_BANK, "Opening bank for stock check");
            }
            return result(Action.WAIT, "Waiting for live bank stock");
        }
        if (v.bankItems.getOrDefault(t.item, 0L) != 0)
            return result(Action.MANUAL, "Bank contains " + t.name);
        if (bankCoins >= 0 && bankCoins != v.bank)
            return result(Action.MANUAL, "Bank GP changed during verification");
        bankCoins = v.bank;
        if (!stable(now)) return result(Action.WAIT, "Confirming zero bank stock");
        return result(Action.ARCHIVE, "Verified zero-fill buy");
    }

    void archive(Trade t) {
        if (last != Action.ARCHIVE
                || !id.equals(t.id)
                || !eligible(t)
                || !geChecked
                || bankCoins < 0
                || samples < 3
                || previous - stableSince < 3000)
            throw new IllegalStateException("Unverified orphan");
        last = null;
        t.phase = Trade.Phase.ARCHIVED;
        t.orphanRecovered = true;
        t.reason =
                "Verified empty GE, no inventory or bank stock. "
                        + (confirmed
                                ? "User confirmed original GP " + coins + ", matched inventory. "
                                : "Unchanged GP. ")
                        + t.reason;
    }
}
