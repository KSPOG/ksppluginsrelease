package net.runelite.client.plugins.microbot.kspstandaloneflipper;

/** A cancellation intent becomes a parked position only through verified collection. */
final class HoldRecovery {
    private HoldRecovery() {}

    static boolean profitable(Trade t, int price) {
        if (price <= 0 || t.bankUnits != 0 || t.purchased <= 0 || t.cost <= 0 || t.outstanding() <= 0)
            return false;
        long unit = price - StandaloneFlipperStrategy.tax(price);
        // Earlier gains cannot subsidize selling the remaining units below average cost.
        return unit * t.purchased > t.cost && unit * t.outstanding() > t.cost - t.proceeds;
    }

    static int floor(Trade t) {
        int lo = 1, hi = Integer.MAX_VALUE;
        if (!profitable(t, hi)) return 0;
        while (lo < hi) {
            int mid = lo + (hi - lo) / 2;
            if (profitable(t, mid)) hi = mid;
            else lo = mid + 1;
        }
        return lo;
    }

    static boolean drop(Trade t, StandaloneFlipperMarket.Quote q, long now,
            int age, int volume, int crash, int retries) {
        if (t.phase != Trade.Phase.SELLING || t.bankUnits != 0 || t.cost <= 0 || !t.dispatched
                || t.outstanding() <= 0 || t.reprices >= retries || !t.terminal.isEmpty()
                || q == null || q.id != t.item || q.analysis.fiveMinuteOnly || q.low <= 0
                || q.high < q.low || q.high >= t.sell || q.analysis.liquidity < Math.max(1, volume)
                || !q.analysis.blocked(crash)) return false;
        // Fills in the current leg have no verified GP receipt yet. Compare only
        // the quoted net unit price with the actual weighted acquisition cost.
        if ((q.high - StandaloneFlipperStrategy.tax(q.high)) * t.purchased > t.cost) return false;
        long leg = Math.max(t.created, t.legStarted);
        return now - leg >= 60000 && Math.min(q.lowTime, q.highTime) > leg / 1000
                && StandaloneFlipperStrategy.fresh(q.lowTime, now / 1000, age)
                && StandaloneFlipperStrategy.fresh(q.highTime, now / 1000, age);
    }

    static boolean finalListing(Trade t, int price, int retries) {
        return retries > 0 && t.reprices >= retries && !t.recoveryRelisted
                && price >= t.sell && profitable(t, price);
    }

    static boolean ready(Trade t, StandaloneFlipperMarket.Quote q, int price, long now,
            int retries, long coins) {
        return t.recoveryHold() && !t.bankedStock && (t.reprices < retries || finalListing(t, price, retries))
                && now - t.holdAt >= 60000 && q != null && q.id == t.item
                && !q.analysis.fiveMinuteOnly && Math.min(q.lowTime, q.highTime) > t.holdAt / 1000
                && price <= q.high && profitable(t, price) && coins >= 0
                && (long) price * t.outstanding() <= Integer.MAX_VALUE - coins;
    }
}
