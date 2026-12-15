package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.List;
import java.util.Locale;

/** Immutable, account-verified presentation data. Never retains mutable trade objects. */
final class PresentationSnapshot {
    static final String UNAVAILABLE = "Unavailable";
    final boolean verified;
    final long seconds, coins, capital, committed, sessionNet, lifetimeNet, profitPerHour;
    final int occupied, free, holds;
    final long sessionCount, lifetimeCount;
    final String status;
    final String utilization, marketStatus, journalStatus, recoveryStatus, blocker;
    final long managedExposure, unresolved, marketAge;
    final List<String> positions;

    PresentationSnapshot(boolean verified, long seconds, long coins, long capital, long committed,
            long sessionNet, long lifetimeNet, long profitPerHour, int occupied, int free, int holds,
            String status, List<String> positions) {
        this(verified, seconds, coins, capital, committed, sessionNet, lifetimeNet, profitPerHour, occupied, free, holds, status, positions, -1, -1, "Unavailable", -1, "Unavailable", "Unavailable", "Unavailable", "Unavailable");
    }

    PresentationSnapshot(boolean verified, long seconds, long coins, long capital, long committed,
            long sessionNet, long lifetimeNet, long profitPerHour, int occupied, int free, int holds,
            String status, List<String> positions, long managedExposure, long unresolved, String utilization,
            long marketAge, String marketStatus, String journalStatus, String recoveryStatus, String blocker) {
        this(verified, seconds, coins, capital, committed, sessionNet, lifetimeNet, profitPerHour, occupied, free, holds, status, positions, managedExposure, unresolved, utilization, marketAge, marketStatus, journalStatus, recoveryStatus, blocker, -1, -1);
    }

    PresentationSnapshot(boolean verified, long seconds, long coins, long capital, long committed,
            long sessionNet, long lifetimeNet, long profitPerHour, int occupied, int free, int holds,
            String status, List<String> positions, long managedExposure, long unresolved, String utilization,
            long marketAge, String marketStatus, String journalStatus, String recoveryStatus, String blocker,
            long sessionCount, long lifetimeCount) {
        this(verified, seconds, coins, capital, committed, sessionNet, lifetimeNet, profitPerHour, occupied, free, holds, status, positions, managedExposure, unresolved, utilization, marketAge, marketStatus, journalStatus, recoveryStatus, blocker, sessionCount, lifetimeCount, RecoverySnapshot.UNAVAILABLE);
    }

    final RecoverySnapshot recovery;

    static final class ExposurePosition {
        final int item, quantity;
        final String name, state;
        final long reserved, risk, remainingCost;
        final boolean unresolved;
        final Double concentration;

        ExposurePosition(Trade trade, long totalRisk) {
            item = trade.item;
            name = trade.name;
            quantity = trade.outstanding();
            state = trade.recoveryHold() ? "Parked recovery" : trade.phase.name();
            reserved = SlotBook.exposure(trade);
            risk = SlotBook.atRisk(trade);
            remainingCost = trade.invested();
            unresolved = trade.phase == Trade.Phase.REVIEW;
            concentration = totalRisk <= 0 ? null : 100.0 * risk / totalRisk;
        }
    }

    static List<ExposurePosition> exposurePositions(SlotBook book) {
        java.util.ArrayList<ExposurePosition> rows = new java.util.ArrayList<>();
        for (Trade trade : book.open) rows.add(new ExposurePosition(trade, book.riskExposure));
        rows.sort(java.util.Comparator.comparingLong((ExposurePosition p) -> p.risk).reversed().thenComparingInt(p -> p.item));
        return List.copyOf(rows);
    }

    Long managedCapital() {
        return verified && coins >= 0 && managedExposure >= 0 ? Math.addExact(coins, managedExposure) : null;
    }

    Double cashAllocation() {
        Long total = managedCapital();
        return total == null || total <= 0 ? null : 100.0 * coins / total;
    }

    Double managedAllocation() {
        Long total = managedCapital();
        return total == null || total <= 0 ? null : 100.0 * managedExposure / total;
    }

    Long recoveryAdjustedCapital() {
        Long total = managedCapital();
        if (total == null || !recovery.verified || recovery.unrealized == null) return null;
        return Math.addExact(total, recovery.unrealized);
    }

    PresentationSnapshot(boolean verified, long seconds, long coins, long capital, long committed,
            long sessionNet, long lifetimeNet, long profitPerHour, int occupied, int free, int holds,
            String status, List<String> positions, long managedExposure, long unresolved, String utilization,
            long marketAge, String marketStatus, String journalStatus, String recoveryStatus, String blocker,
            long sessionCount, long lifetimeCount, RecoverySnapshot recovery) {
        this(verified, seconds, coins, capital, committed, sessionNet, lifetimeNet, profitPerHour, occupied, free, holds, status, positions, managedExposure, unresolved, utilization, marketAge, marketStatus, journalStatus, recoveryStatus, blocker, sessionCount, lifetimeCount, recovery, null);
    }

    final List<ExposurePosition> exposure;
    final boolean exposureVerified;

    PresentationSnapshot(boolean verified, long seconds, long coins, long capital, long committed,
            long sessionNet, long lifetimeNet, long profitPerHour, int occupied, int free, int holds,
            String status, List<String> positions, long managedExposure, long unresolved, String utilization,
            long marketAge, String marketStatus, String journalStatus, String recoveryStatus, String blocker,
            long sessionCount, long lifetimeCount, RecoverySnapshot recovery, List<ExposurePosition> exposure) {
        this.exposureVerified = verified && exposure != null;
        this.exposure = exposureVerified ? List.copyOf(exposure) : List.of();
        this.recovery = verified ? recovery : RecoverySnapshot.UNAVAILABLE;
        this.sessionCount = verified ? sessionCount : -1;
        this.lifetimeCount = verified ? lifetimeCount : -1;
        this.managedExposure = verified ? managedExposure : -1;
        this.unresolved = verified ? unresolved : -1;
        this.utilization = verified ? utilization : UNAVAILABLE;
        this.marketAge = marketAge;
        this.marketStatus = marketStatus;
        this.journalStatus = verified ? journalStatus : UNAVAILABLE;
        this.recoveryStatus = verified ? recoveryStatus : UNAVAILABLE;
        this.blocker = verified ? blocker : "Awaiting verified account data";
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

    String count(long value) {
        return verified ? (value >= 0 ? String.format(Locale.US, "%,d", value) : UNAVAILABLE) : UNAVAILABLE;
    }

    String recoveryHolds() {
        return verified ? Integer.toString(holds) : UNAVAILABLE;
    }
}
