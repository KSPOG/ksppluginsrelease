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

    private final java.util.Set<Integer> inventorySeen = new java.util.HashSet<>();
    private final java.util.Set<Integer> offersSeen = new java.util.HashSet<>();
    private boolean debitChanged;
    private SlotBook positions;
    private long observedCoins;
    private RefundGroup group;
    private Trade selected;
    private java.util.Map<Integer, Long> bankStock;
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

    void monitor(SlotBook book, long inventory, java.util.Properties evidence) {
        positions = book;
        observedCoins = inventory;
        if (book.open.size() > 1 || evidence.containsKey("reviewBalance"))
            group = new RefundGroup(book, evidence, world, inventory);
    }

    boolean current(SlotBook book) {
        return positions == null || positions == book;
    }

    Trade target(SlotBook book) {
        return book.open.stream().filter(t -> id.equals(t.id)).findFirst().orElse(null);
    }

    Trade selected(Trade fallback) {
        return selected == null ? fallback : selected;
    }

    RefundGroup group() {
        return group;
    }

    boolean needsConfirmation() {
        return coins == 0;
    }

    static boolean eligible(Trade t) {
        return t.phase == Trade.Phase.REVIEW
                && MISSING.equals(t.reason)
                && t.bankUnits == 0 && t.purchased == 0
                && t.sold == 0
                && t.cost == 0
                && t.saleValue == 0
                && t.proceeds == 0
                && t.boughtAt == 0
                && t.coinsBefore == 0
                && t.receiptPhase == null
                && t.receiptStarted == 0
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
        if ((positions == null ? !eligible(t) : t.phase != Trade.Phase.REVIEW)
                || !id.equals(t.id)
                || !account.equals(v.name)
                || world <= 0
                || world != v.world
                || t.slot >= v.capacity)
            return result(Action.MANUAL, "Account, world or transaction changed");
        if (confirmed && !legacy(t)) return result(Action.MANUAL, "Legacy record changed");
        if (positions != null && v.coins != observedCoins)
            return result(Action.MANUAL, "Inventory GP changed during review");
        if (positions == null && coins <= 0)
            return result(
                    Action.MANUAL,
                    legacy(t)
                            ? "No GP record - confirm original GP in Transactions > Archive"
                                  + " reviewed trade"
                            : "Opening GP capped or reserved - check capital settings");
        if (positions == null && coins != v.coins)
            return result(Action.MANUAL, "Expected " + coins + " GP, inventory has " + v.coins);
        if (positions == null && coins < (long) t.requested * t.buy)
            return result(Action.MANUAL, "Original GP below buy commitment");
        if (positions != null) {
            inventorySeen.addAll(v.inventory.keySet());
            for (Trade candidate : positions.open) {
                if (AutomaticReview.matching(candidate, v)) offersSeen.add(candidate.item);
                if (candidate.phase == Trade.Phase.BUYING
                        && !SessionPolicy.same(candidate, v.offers.get(candidate.slot)))
                    debitChanged = true;
            }
        } else if (AutomaticReview.matching(t, v))
            return result(Action.MANUAL, "Matching GE offer still present");
        if (positions == null && v.inventory.containsKey(t.item))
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
                return result(Action.WAIT, "Close bank to check matching offers");
            }
            if (!geOpen) {
                samples = 0;
                stableSince = -1;
                if (requestedGe) return result(Action.WAIT, "Open GE to verify missing buy");
                requestedGe = true;
                return result(Action.OPEN_GE, "Opening GE to verify missing buy");
            }
            if (!stable(now)) return result(Action.WAIT, "Checking GE slots");
            geChecked = true;
            samples = 0;
            stableSince = -1;
        }
        if (geOpen) {
            samples = 0;
            stableSince = -1;
            if (requestedClose) return result(Action.WAIT, "Close GE to check bank");
            requestedClose = true;
            return result(Action.CLOSE_GE, "GE checked - checking bank");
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
        if (positions == null && v.bankItems.getOrDefault(t.item, 0L) != 0)
            return result(Action.MANUAL, "Bank contains " + t.name);
        if (bankCoins >= 0 && bankCoins != v.bank)
            return result(Action.MANUAL, "Bank GP changed during verification");
        bankCoins = v.bank;
        if (positions != null) {
            java.util.Map<Integer, Long> stock = new java.util.HashMap<>();
            for (Trade candidate : positions.open)
                stock.put(candidate.item, v.bankItems.getOrDefault(candidate.item, 0L));
            if (bankStock != null && !stock.equals(bankStock))
                return result(Action.MANUAL, "Bank stock changed during review");
            bankStock = stock;
        }
        if (!stable(now)) return result(Action.WAIT, "Confirming live bank stock");
        if (positions != null) {
            if (debitChanged)
                return result(Action.MANUAL, "Managed buy changed during refund verification");
            if (group == null) {
                if (!eligible(t)) return result(Action.MANUAL, t.name + " - " + t.reason);
                if (coins <= 0) return result(Action.MANUAL, "Original GP unknown - check Transactions");
                if (coins != v.coins || coins < SlotBook.exposure(t))
                    return result(Action.MANUAL, "Expected " + coins + " GP, inventory has " + v.coins);
            } else if (group.reason != null) return result(Action.MANUAL, group.reason);
            if (group == null ? offersSeen.contains(t.item)
                    : group.matches.stream().anyMatch(x -> offersSeen.contains(x.item)))
                return result(Action.MANUAL, "Matching GE offer observed for proposed refund");
            Trade clear = null;
            for (Trade candidate : group == null ? java.util.List.of(t) : group.matches) {
                if (candidate.slot < v.capacity && now - candidate.updated >= 15000
                        && !inventorySeen.contains(candidate.item) && bankStock.get(candidate.item) == 0
                        && (selected == null || selected == candidate)) {
                    clear = candidate;
                    break;
                }
            }
            if (clear == null) return result(Action.MANUAL, "Stock conflict or delayed offer - see Transactions");
            selected = clear;
        }
        return result(Action.ARCHIVE, "Verified zero-fill buy");
    }

    void archive(Trade t) {
        if (last != Action.ARCHIVE
                || !(selected == null ? id : selected.id).equals(t.id)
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
                "Verified no matching offer, no inventory or bank stock. "
                        + (group != null
                                ? "Verified shared GP refund " + SlotBook.exposure(t) + ". "
                                : confirmed
                                ? "User confirmed original GP " + coins + ", matched inventory. "
                                : "Unchanged GP. ")
                        + t.reason;
    }
}
