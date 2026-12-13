package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.List;
import java.util.Locale;

/** Immutable, account-verified presentation data. Never retains mutable trade objects. */
final class PresentationSnapshot {
    static final String UNAVAILABLE = "Unavailable";
    final boolean verified;
    final long seconds, coins, capital, committed, sessionNet, lifetimeNet, profitPerHour;
    final int occupied, free, holds;
    final String status;
    final List<String> positions;

    PresentationSnapshot(boolean verified, long seconds, long coins, long capital, long committed,
            long sessionNet, long lifetimeNet, long profitPerHour, int occupied, int free, int holds,
            String status, List<String> positions) {
        this.verified = verified;
        this.seconds = Math.max(0, seconds);
        this.coins = verified ? coins : -1;
        this.capital = verified ? capital : -1;
        this.committed = verified ? committed : -1;
        this.sessionNet = verified ? sessionNet : 0;
        this.lifetimeNet = verified ? lifetimeNet : 0;
        this.profitPerHour = verified ? profitPerHour : 0;
        this.occupied = verified ? occupied : -1;
        this.free = verified ? free : -1;
        this.holds = verified ? holds : -1;
        this.status = status;
        this.positions = verified ? List.copyOf(positions) : List.of();
    }

    static PresentationSnapshot unavailable(long seconds, String status) {
        return new PresentationSnapshot(false, seconds, -1, -1, -1, 0, 0, 0, -1, -1, -1, status, List.of());
    }

    String runtime() {
        return String.format(Locale.ROOT, "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60);
    }

    String gp(long value) {
        return verified ? String.format(Locale.US, "%,d GP", value) : UNAVAILABLE;
    }

    String slots() {
        return verified ? occupied + " / " + free : UNAVAILABLE;
    }

    String recoveryHolds() {
        return verified ? Integer.toString(holds) : UNAVAILABLE;
    }
}
