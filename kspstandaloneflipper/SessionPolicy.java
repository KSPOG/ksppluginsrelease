package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import net.runelite.api.GameState;
import net.runelite.client.plugins.microbot.util.security.LoginIndex;

/** Decisions use observed state. A dispatched interaction is never a receipt. */
final class SessionPolicy {
    enum Action {
        MONITOR,
        LOGOUT,
        STALE,
        ABORT,
        CONFIRM_ABORT,
        REVIEW
    }

    enum Receipt {
        PENDING,
        CONFIRMED,
        MISMATCH
    }

    // A restart may be scheduled while the cancelled tick is still unwinding.
    // Never block the client thread waiting for that tick to finish.
    static final class Workers {
        private long generation;
        private boolean enabled, busy;

        synchronized long start() {
            if (enabled) return 0;
            enabled = true;
            return ++generation;
        }

        synchronized boolean enter(long ticket) {
            if (!enabled || generation != ticket || busy) return false;
            busy = true;
            return true;
        }

        synchronized void leave() {
            busy = false;
        }

        synchronized boolean idle() {
            return !busy;
        }

        synchronized boolean stop() {
            if (!enabled) return false;
            enabled = false;
            return true;
        }
    }

    static String invalid(StandaloneFlipperConfig c) {
        return invalid(c, true, true);
    }

    static String effectiveInvalid(StandaloneFlipperConfig c) {
        if (c.automatic() && c.riskProfile() == null) return "risk profile";
        return invalid(c, !c.automatic() || c.manualCapital(), !c.automatic() || c.manualMarket());
    }

    private static String invalid(StandaloneFlipperConfig c, boolean capital, boolean market) {
        if ((capital || c.fundFromBank())
                && (c.budget() <= 0 || c.itemCap() < 0 || c.reserve() < 0))
            return "budget, cap or reserve";
        if (capital && c.maxQuantity() <= 0) return "maximum quantity";
        if (market) {
            if (c.minVolume() < 0 || c.maxAge() <= 0) return "quantity, volume or quote age";
            if (c.minMargin() < 0 || c.minTotal() < 0 || c.minRoi() < 0)
                return "margin, total or ROI";
            if (c.pricingStrategy() == null
                    || c.volatility() < 0
                    || c.crashPercent() < 1
                    || c.crashPercent() > 100) return "pricing or volatility";
        }
        if (c.maxLossGp() < 0 || c.maxReprices() < 0 || c.maxReprices() > 10)
            return "loss or repricing limit";
        if (c.excludedIds() == null) return "excluded IDs";
        for (String id : c.excludedIds().split(",")) {
            if (id.isBlank()) continue;
            try {
                if (Integer.parseInt(id.trim()) <= 0) return "excluded IDs";
            } catch (NumberFormatException invalid) {
                return "excluded IDs";
            }
        }
        return null;
    }

    static int topUp(long coins, long bank, int budget, int cap, int reserve) {
        long target =
                Math.min(
                        Integer.MAX_VALUE,
                        (long) Math.max(0, reserve) + (cap > 0 ? Math.min(cap, budget) : budget));
        if (budget <= 0 || coins < 0 || bank <= 0 || coins >= target) return 0;
        return (int) Math.min(bank, target - coins);
    }

    static final class Withdrawal {
        final long inventory, bank, deadline;
        final int amount;
        private long firstLive = -1;

        Withdrawal(long inventory, long bank, int amount, long now) {
            if (amount <= 0
                    || amount > bank
                    || inventory < 0
                    || inventory > Integer.MAX_VALUE - amount)
                throw new IllegalArgumentException("Invalid withdrawal");
            this.inventory = inventory;
            this.bank = bank;
            this.amount = amount;
            deadline = now + 12000;
        }

        java.util.Properties snapshot(String state) {
            java.util.Properties p = new java.util.Properties();
            p.setProperty("state", state);
            p.setProperty("inventory", Long.toString(inventory));
            p.setProperty("bank", Long.toString(bank));
            p.setProperty("amount", Integer.toString(amount));
            p.setProperty("deadline", Long.toString(deadline));
            return p;
        }

        static Withdrawal restore(java.util.Properties p) {
            if (!"BANK_PENDING".equals(p.getProperty("state")))
                throw new IllegalArgumentException();
            return new Withdrawal(
                    Long.parseLong(p.getProperty("inventory")),
                    Long.parseLong(p.getProperty("bank")),
                    Integer.parseInt(p.getProperty("amount")),
                    Long.parseLong(p.getProperty("deadline")) - 12000);
        }

        // A restored deadline can already have elapsed before the bank mirror opens.
        Receipt reconcile(long coins, long remaining, long now) {
            if (remaining < 0) {
                firstLive = -1;
                return Receipt.PENDING;
            }
            if (firstLive < 0) firstLive = now;
            Receipt result = check(coins, remaining, now);
            if (result == Receipt.MISMATCH && (now < deadline || now - firstLive < 3000))
                return Receipt.PENDING;
            return result;
        }

        Receipt check(long coins, long remaining, long now) {
            if (coins == inventory + amount && remaining == bank - amount) return Receipt.CONFIRMED;
            if (now >= deadline
                    || (coins != inventory && coins != inventory + amount)
                    || (remaining >= 0 && remaining != bank && remaining != bank - amount))
                return Receipt.MISMATCH;
            return Receipt.PENDING;
        }
    }

    static long minutes(int n) {
        return Math.min(1440, Math.max(1, n)) * 60000L;
    }

    static long checkAt(SlotBook positions, long onlineSince, int delay) {
        // Offer progress is not a new online session. Keep the deadline anchored
        // to login so busy slots cannot postpone the next departure check indefinitely.
        return onlineSince > 0 ? onlineSince + minutes(delay) : Long.MAX_VALUE;
    }

    static String countdown(long deadline, long now) {
        long millis = Math.max(0, deadline - now);
        long seconds = millis / 1000 + (millis % 1000 == 0 ? 0 : 1);
        return String.format(java.util.Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60);
    }

    static Action decide(
            Trade t,
            long now,
            long onlineSince,
            boolean cancel,
            int staleMinutes,
            boolean smart,
            int delay) {
        return decideAt(t, now, cancel, staleMinutes, smart,
                onlineSince > 0 ? onlineSince + minutes(delay) : Long.MAX_VALUE);
    }

    static Action decideAt(Trade t, long now, boolean cancel, int staleMinutes,
            boolean smart, long checkAt) {
        if (t.recoveryHold()) return smart && now >= checkAt ? Action.LOGOUT : Action.MONITOR;
        if ((t.phase != Trade.Phase.BUYING && t.phase != Trade.Phase.SELLING)
                || !t.terminal.isEmpty()) return Action.MONITOR;
        if (t.abortAt > 0) return now - t.abortAt >= 15000 ? Action.REVIEW : Action.CONFIRM_ABORT;
        if (now - t.updated >= minutes(staleMinutes)) return cancel ? Action.ABORT : Action.STALE;
        if (smart && now >= checkAt) return Action.LOGOUT;
        return Action.MONITOR;
    }

    static boolean same(Trade t, Trade.Offer o) {
        if (o == null || !t.terminal.isEmpty() || t.item != o.item || t.slot != o.slot)
            return false;
        boolean buy = t.phase == Trade.Phase.BUYING;
        return (buy || t.phase == Trade.Phase.SELLING)
                && t.phase.name().equals(o.state)
                && o.quantity == (buy ? t.requested : t.units() - t.soldBefore)
                && o.price == (buy ? t.buy : t.sell)
                && o.filled == (buy ? t.purchased : t.sold - t.soldBefore)
                && o.value == (buy ? t.cost : t.saleValue - t.valueBefore);
    }

    static final class Wait {
        final long millis;
        final String reason;

        final boolean urgent;

        Wait(long millis, String reason) {
            this(millis, reason, false);
        }

        private Wait(long millis, String reason, boolean urgent) {
            this.urgent = urgent;
            this.millis = millis;
            this.reason = reason;
        }

        static Wait blocked(Trade t, String reason) {
            return new Wait(0, "Slot " + (t.slot + 1) + " - " + reason);
        }

        static Wait urgent(Trade t, String reason) {
            return new Wait(0, "Slot " + (t.slot + 1) + " - " + reason, true);
        }

        static Wait shortest(SlotBook positions, java.util.function.Function<Trade, Wait> check) {
            Wait best = null;
            for (Trade t : positions.active) {
                Wait candidate = check.apply(t);
                // A departure blocker in one slot must not mask urgent evidence in another.
                if (candidate.urgent) return candidate;
                if (best == null || candidate.millis < best.millis) best = candidate;
            }
            return best == null ? new Wait(0, "No managed offers") : best;
        }
    }

    static Wait precheck(Trade t, StandaloneFlipperMarket.Quote q) {
        if (t.abortAt != 0 || !t.terminal.isEmpty())
            return Wait.urgent(t, "settlement or cancellation pending");
        if (t.phase != Trade.Phase.BUYING && t.phase != Trade.Phase.SELLING)
            return Wait.blocked(t, "offer not active");
        if (q == null || q.id != t.item) return Wait.blocked(t, "no current quote");
        return null;
    }

    /**
     * A departure is permitted only for a separately verified, unchanged standing
     * offer. Price availability is an estimate, never a transaction receipt.
     * An overdue stale check cannot be bypassed when cancellation is actionable.
     */
    static Wait departure(Trade t, StandaloneFlipperMarket.Quote q, long now,
            int ageSeconds, int minVolume, int crashPercent, int staleMinutes,
            int restMinutes, boolean abortStale, boolean deviation, boolean protectedSale) {
        if (t.abortAt != 0 || !t.terminal.isEmpty())
            return Wait.urgent(t, "settlement or cancellation pending");
        if (t.phase != Trade.Phase.BUYING && t.phase != Trade.Phase.SELLING)
            return Wait.blocked(t, "offer not active");
        if (t.bankUnits > 0 || t.awaitingReceipt() || t.uncertainIntent())
            return Wait.blocked(t, "unresolved stock or transaction evidence");
        if (t.outstanding() <= 0 && !t.buying())
            return Wait.blocked(t, "sale completion requires reconciliation");
        long untilStale = minutes(staleMinutes) - (now - t.updated) - 15000;
        boolean actionableStale = abortStale && !protectedSale;
        if (actionableStale && untilStale <= 0)
            return Wait.blocked(t, "stale cancellation due - reconcile slot");
        if (actionableStale && untilStale < 60000)
            return Wait.blocked(t, "stale cancellation approaching - reconcile slot");

        long rest = minutes(restMinutes);
        if (q == null || q.id != t.item)
            return new Wait(Math.min(rest, 60000),
                    "Slot " + (t.slot + 1) + " - no quote; verified standing offer recheck");
        if (q.analysis.fiveMinuteOnly
                || !StandaloneFlipperStrategy.fresh(q.lowTime, now / 1000, ageSeconds)
                || !StandaloneFlipperStrategy.fresh(q.highTime, now / 1000, ageSeconds))
            return new Wait(Math.min(rest, 60000),
                    "Slot " + (t.slot + 1) + " - incomplete or stale quote; recheck");
        if (q.analysis.blocked(crashPercent)) {
            int threshold = Math.max(1, Math.min(100, crashPercent)) * 100;
            return q.analysis.materialDropBps >= threshold
                    ? Wait.urgent(t, "material price drop") : Wait.blocked(t, "price drop");
        }
        if (deviation && !protectedSale) return Wait.blocked(t, "price deviation");
        int left = t.buying() ? t.requested - t.purchased : t.outstanding();
        long fill = q.analysis.fillMillis(t.buying(), left);
        if (fill > 0 && fill < 60000)
            return Wait.blocked(t, "estimated fill under one minute");
        if (fill <= 0) {
            // No usable flow estimate is not proof of an imminent fill.
            // The confirmed standing offer can be rechecked after a bounded rest.
            return new Wait(Math.min(rest, 60000),
                    "Slot " + (t.slot + 1) + " - fill estimate unavailable; recheck");
        }
        long bound = Math.min(rest, fill);
        if (actionableStale) {
            // Reserve at least a minute to return before the next cancellation check.
            if (untilStale < 60000)
                return Wait.blocked(t, "stale cancellation approaching - reconcile slot");
            bound = Math.min(bound, untilStale);
        } else if (protectedSale || q.analysis.liquidity < Math.max(1, minVolume)
                || deviation || untilStale <= 0) {
            bound = Math.min(bound, 60000);
        }
        return new Wait(Math.max(0, bound), "Slot " + (t.slot + 1)
                + (protectedSale ? " - protected standing sale" : " - standing offer"));
    }

    /** Return before the stale check. Avoid logging out for a likely imminent fill. */
    static long restMillis(
            Trade t,
            StandaloneFlipperMarket.Quote q,
            long now,
            int ageSeconds,
            int minVolume,
            int crashPercent,
            int staleMinutes,
            int restMinutes) {
        return waitFor(t, q, now, ageSeconds, minVolume, crashPercent, staleMinutes, restMinutes, false)
                .millis;
    }

    static Wait waitFor(Trade t, StandaloneFlipperMarket.Quote q, long now, int ageSeconds,
            int minVolume, int crashPercent, int staleMinutes, int restMinutes, boolean offline) {
        return waitFor(t, q, now, ageSeconds, minVolume, crashPercent, staleMinutes, restMinutes,
                offline, false, false);
    }

    static Wait waitFor(Trade t, StandaloneFlipperMarket.Quote q, long now, int ageSeconds,
            int minVolume, int crashPercent, int staleMinutes, int restMinutes, boolean offline,
            boolean deviation, boolean protectedSale) {
        Wait blocker = precheck(t, q);
        if (blocker != null) return blocker;
        if (q.analysis.fiveMinuteOnly) return Wait.blocked(t, "hourly feed unavailable");
        if (!StandaloneFlipperStrategy.fresh(q.lowTime, now / 1000, ageSeconds)
                || !StandaloneFlipperStrategy.fresh(q.highTime, now / 1000, ageSeconds))
            return Wait.blocked(t, "stale price");
        if (q.analysis.blocked(crashPercent)) {
            // Retain the strict departure check. A one-tick swing alone cannot recall a session.
            int threshold = Math.max(1, Math.min(100, crashPercent)) * 100;
            return q.analysis.materialDropBps >= threshold
                    ? Wait.urgent(t, "material price drop") : Wait.blocked(t, "price drop");
        }
        if (q.analysis.liquidity < Math.max(1, minVolume)) {
            // Low liquidity alone is not evidence that the offer will fill soon.
            // Still respect a real imminent fill and the next cancellation deadline.
            long untilStale = minutes(staleMinutes) - (now - t.updated) - 15000;
            if (untilStale <= 0 || (!offline && untilStale < 60000))
                return Wait.blocked(t, "stale check due");
            long fill = q.analysis.fillMillis(t.buying(),
                    t.buying() ? t.requested - t.purchased : t.outstanding());
            if (fill < 60000) return Wait.blocked(t, "estimated fill under one minute");
            return new Wait(Math.min(60000L, Math.min(minutes(restMinutes), untilStale)),
                    "Slot " + (t.slot + 1) + " - low liquidity recheck");
        }
        int left = t.buying() ? t.requested - t.purchased : t.outstanding();
        long fill = q.analysis.fillMillis(t.buying(), left);
        long untilStale = minutes(staleMinutes) - (now - t.updated) - 15000;
        // Deviation forbids changing the price. A protected standing sale can wait
        // one feed interval without changing its price, stale timestamp or journal.
        if (protectedSale && t.phase == Trade.Phase.SELLING && t.bankUnits == 0
                && t.outstanding() > 0 && (deviation || untilStale < 60000)) {
            if (fill < 60000) return Wait.blocked(t, "estimated fill under one minute");
            return new Wait(60000, "Slot " + (t.slot + 1) + " - protected sale");
        }
        if (deviation) return Wait.blocked(t, "price deviation");
        // The one-minute minimum applies when leaving, not to the tail of an existing rest.
        if (untilStale <= 0 || (!offline && untilStale < 60000))
            return Wait.blocked(t, "stale check due");
        if (fill < 60000) return Wait.blocked(t, "estimated fill under one minute");
        return new Wait(Math.min(minutes(restMinutes), Math.min(fill, untilStale)),
                "Slot " + (t.slot + 1));
    }

    static boolean nearIdle(int mouse, int keyboard, int limit) {
        return limit > 0 && Math.min(mouse, keyboard) * 10L >= limit * 9L;
    }

    static String unplanned(GameState state, boolean nearIdle) {
        if (state == GameState.CONNECTION_LOST) return "Connection lost - waiting for client";
        if (state == GameState.LOADING || state == GameState.LOGGING_IN)
            return "Client transitioning - waiting for login";
        if (state == GameState.LOGIN_SCREEN_AUTHENTICATOR)
            return "Authentication required - manual login";
        if (state == GameState.HOPPING) return "World hop - waiting for client";
        return nearIdle ? "Possible idle logout - manual login required"
                : "Unplanned logout - manual login required";
    }

    static boolean returnScreen(int index) {
        return index == 0 || LoginIndex.of(index) == LoginIndex.JAGEX_PLAY_NOW;
    }

    static final class Rest {
        enum Phase {
            ONLINE,
            REQUESTED,
            OFFLINE,
            RETURNING
        }

        volatile Phase phase = Phase.ONLINE;
        volatile long deadline;
        Object profile;
        int world;

        private long returnBy;
        private long nextDiagnostic;
        private boolean reportedBlocker;

        // The departure deadline already includes the earliest fill and stale checks.
        // Market estimates and absent data are not evidence of a changed GE position.
        boolean monitor(long now, Wait observation) {
            return observation.urgent && shorten(now, 0);
        }

        boolean diagnosticDue(long now, Wait observation) {
            if (phase != Phase.OFFLINE) return false;
            boolean blocked = observation.millis == 0;
            if (now < nextDiagnostic && (!blocked || reportedBlocker) && now < deadline) return false;
            reportedBlocker |= blocked;
            nextDiagnostic = now + 60000;
            return true;
        }

        void start(Object profile, int world, long now) {
            start(profile, world, now, Long.MAX_VALUE);
        }

        void start(Object profile, int world, long now, long returnBy) {
            if (profile == null || world <= 0 || phase != Phase.ONLINE || returnBy <= now)
                throw new IllegalStateException();
            nextDiagnostic = 0;
            reportedBlocker = false;
            this.returnBy = returnBy;
            this.profile = profile;
            this.world = world;
            deadline = now + 15000;
            phase = Phase.REQUESTED;
        }

        void offline(long now, int duration) {
            if (phase != Phase.REQUESTED || now > deadline) {
                clear();
                return;
            }
            deadline = Math.min(returnBy, now + minutes(duration));
            phase = Phase.OFFLINE;
        }

        boolean shorten(long now, long remaining) {
            if (phase != Phase.OFFLINE || remaining < 0 || remaining >= deadline - now)
                return false;
            deadline = now + remaining;
            return true;
        }

        boolean canReturn(Object current, long now) {
            return phase == Phase.OFFLINE
                    && profile != null
                    && profile.equals(current)
                    && now >= deadline
                    && now < deadline + 60000;
        }

        boolean beginReturn(Object current, long now, int index) {
            if (!canReturn(current, now) || !returnScreen(index)) return false;
            deadline = now + 60000;
            phase = Phase.RETURNING;
            return true;
        }

        void clear() {
            phase = Phase.ONLINE;
            returnBy = 0;
            profile = null;
            deadline = 0;
            world = 0;
        }
    }
}
