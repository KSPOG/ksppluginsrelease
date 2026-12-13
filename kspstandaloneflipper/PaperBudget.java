package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.Collection;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.AutoResearch.Profile;

/** One inventory snapshot and one set of reservations for an account simulation. */
final class PaperBudget {
    static final class Balance {
        static final Balance UNKNOWN = new Balance(-1, 0, 0);
        final int coins, slots;
        private final long observed;

        Balance(long coins, int slots, long observed) {
            this.coins = coins >= 0 && coins <= Integer.MAX_VALUE && (slots == 3 || slots == 8)
                    ? (int) coins : -1;
            this.slots = slots;
            this.observed = observed;
        }

        Balance fresh(long now) {
            long elapsed = now - observed;
            return elapsed >= 0 && elapsed <= 15_000_000_000L ? this : UNKNOWN;
        }
    }

    private final Balance balance;
    private long reserved;
    private int positions;

    PaperBudget(Balance balance, Collection<Profile> profiles) {
        this.balance = balance;
        for (Profile p : profiles) account(p.wallet, 1);
    }

    static boolean active(Profile p) {
        return p.wallet.held > 0 || p.wallet.requested > 0;
    }

    private void account(PaperStrategy w, int sign) {
        if (w.held == 0 && w.requested == 0) return;
        long cost = Math.multiplyExact((long) w.bid, Math.max(w.held, w.requested));
        reserved = Math.addExact(reserved, sign * cost);
        positions += sign;
    }

    void observe(Profile profile, StandaloneFlipperMarket.Quote q, MarketTape.Point point) {
        PaperStrategy w = profile.wallet;
        // A missing balance cannot authorize a new bid. Keep the existing reservation
        // intact until a fresh client sample, and allow held stock to settle.
        if (balance.coins <= 0 && w.held == 0) {
            profile.observe(q, point, false);
            return;
        }
        account(w, -1);
        int vacant = balance.slots - positions;
        long free = Math.max(0, balance.coins - reserved);
        long allowance = vacant <= 0 ? 0 : Math.min(balance.coins * 40L / 100, free / vacant);
        profile.observe(q, point, false);
        w.stepShared(point, allowance);
        account(w, 1);
    }

    String describe() {
        String funds = balance.coins < 0 ? "Inventory unavailable"
                : balance.coins + " GP inventory • " + Math.max(0, balance.coins - reserved) + " free";
        return funds + " • " + reserved + " GP reserved";
    }
}
