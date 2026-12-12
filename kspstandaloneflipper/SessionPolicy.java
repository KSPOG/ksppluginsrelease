package net.runelite.client.plugins.microbot.kspstandaloneflipper;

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

    static Action decide(
            Trade t,
            long now,
            long onlineSince,
            boolean cancel,
            int staleMinutes,
            boolean smart,
            int delay) {
        if ((t.phase != Trade.Phase.BUYING && t.phase != Trade.Phase.SELLING)
                || !t.terminal.isEmpty()) return Action.MONITOR;
        if (t.abortAt > 0) return now - t.abortAt >= 15000 ? Action.REVIEW : Action.CONFIRM_ABORT;
        if (now - t.updated >= minutes(staleMinutes)) return cancel ? Action.ABORT : Action.STALE;
        if (smart && now - Math.max(t.updated, onlineSince) >= minutes(delay)) return Action.LOGOUT;
        return Action.MONITOR;
    }

    static boolean same(Trade t, Trade.Offer o) {
        if (o == null || !t.terminal.isEmpty() || t.item != o.item || t.slot != o.slot)
            return false;
        boolean buy = t.phase == Trade.Phase.BUYING;
        return (buy || t.phase == Trade.Phase.SELLING)
                && t.phase.name().equals(o.state)
                && o.quantity == (buy ? t.requested : t.purchased - t.soldBefore)
                && o.price == (buy ? t.buy : t.sell)
                && o.filled == (buy ? t.purchased : t.sold - t.soldBefore)
                && o.value == (buy ? t.cost : t.saleValue - t.valueBefore);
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
        if (q == null
                || q.id != t.item
                || t.abortAt != 0
                || !t.terminal.isEmpty()
                || (t.phase != Trade.Phase.BUYING && t.phase != Trade.Phase.SELLING)
                || !StandaloneFlipperStrategy.fresh(q.lowTime, now / 1000, ageSeconds)
                || !StandaloneFlipperStrategy.fresh(q.highTime, now / 1000, ageSeconds)
                || q.analysis.blocked(crashPercent)
                || q.analysis.liquidity < Math.max(1, minVolume)) return 0;
        int left = t.buying() ? t.requested - t.purchased : t.outstanding();
        long fill = q.analysis.fillMillis(t.buying(), left);
        long untilStale = minutes(staleMinutes) - (now - t.updated) - 15000;
        long duration = Math.min(minutes(restMinutes), Math.min(fill, untilStale));
        return duration >= 60000 ? duration : 0;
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

        void start(Object profile, int world, long now) {
            start(profile, world, now, Long.MAX_VALUE);
        }

        void start(Object profile, int world, long now, long returnBy) {
            this.returnBy = returnBy;
            if (profile == null || world <= 0 || phase != Phase.ONLINE)
                throw new IllegalStateException();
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

        boolean canReturn(Object current, long now) {
            return phase == Phase.OFFLINE
                    && profile != null
                    && profile.equals(current)
                    && now >= deadline
                    && now < deadline + 60000;
        }

        void clear() {
            phase = Phase.ONLINE;
            profile = null;
            deadline = 0;
            world = 0;
        }
    }
}
