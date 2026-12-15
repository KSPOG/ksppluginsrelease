package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.ArrayList;
import java.util.List;

public final class PresentationSnapshotTest {
    public static void main(String[] args) {
        List<String> positions = new ArrayList<>();
        positions.add("Original position");
        PresentationSnapshot data = new PresentationSnapshot(true, 3661, 123456, 100000, 23456, -250, 9000, -245, 2, 6, 1, "Ready", positions);
        assert data.verified;
        assert data.runtime().equals("01:01:01");
        assert data.gp(data.coins).equals("123,456 GP");
        assert data.gp(data.sessionNet).equals("-250 GP");
        assert data.slots().equals("2 / 6");
        assert data.recoveryHolds().equals("1");
        positions.clear();
        assert data.positions.size() == 1;
        boolean immutable = false;
        try { data.positions.add("Unexpected"); } catch (UnsupportedOperationException expected) { immutable = true; }
        assert immutable;
        PresentationSnapshot unavailable = PresentationSnapshot.unavailable(3662, "Waiting for login");
        assert !unavailable.verified;
        assert unavailable.coins == -1;
        assert unavailable.positions.isEmpty();
        assert unavailable.gp(data.sessionNet).equals("Unavailable");
        assert unavailable.slots().equals("Unavailable");
        assert unavailable.recoveryHolds().equals("Unavailable");
        assert unavailable.runtime().equals("01:01:02");
        assert unavailable.status.equals("Waiting for login");
        PresentationSnapshot sanitized = new PresentationSnapshot(false, 0, 123456, 100000, 23456, 100, 9000, 200, 2, 6, 1, "Account changed", List.of("Old position"));
        assert sanitized.coins == -1 && sanitized.capital == -1 && sanitized.committed == -1;
        assert sanitized.sessionNet == 0 && sanitized.lifetimeNet == 0 && sanitized.profitPerHour == 0;
        assert sanitized.occupied == -1 && sanitized.free == -1 && sanitized.holds == -1;
        assert sanitized.positions.isEmpty();
        PresentationSnapshot extended = new PresentationSnapshot(true, 3600, 100000, 80000, 20000, 500, 9000, 500, 2, 6, 1, "Ready", List.of(), 20000, 3000, "16.7%", 4, "Connected", "Healthy", "Ready", "", 0, 1234);
        assert extended.managedExposure == 20000;
        assert extended.sessionCount == 0;
        assert extended.lifetimeCount == 1234;
        assert extended.count(extended.sessionCount).equals("0");
        assert extended.count(extended.lifetimeCount).equals("1,234");
        assert data.count(data.sessionCount).equals("Unavailable");
        assert extended.unresolved == 3000;
        assert extended.marketAge == 4;
        assert extended.journalStatus.equals("Healthy");
        PresentationSnapshot hidden = new PresentationSnapshot(false, 3600, 100000, 80000, 20000, 500, 9000, 500, 2, 6, 1, "Offline", List.of(), 20000, 3000, "16.7%", 4, "Connected", "Healthy", "Ready", "Private blocker", 50, 1234);
        assert hidden.managedExposure == -1;
        assert hidden.sessionCount == -1;
        assert hidden.lifetimeCount == -1;
        assert hidden.count(1234).equals("Unavailable");
        assert hidden.unresolved == -1;
        assert hidden.utilization.equals(PresentationSnapshot.UNAVAILABLE);
        assert hidden.journalStatus.equals(PresentationSnapshot.UNAVAILABLE);
        assert hidden.recoveryStatus.equals(PresentationSnapshot.UNAVAILABLE);
        assert hidden.blocker.equals("Awaiting verified account data");
        assert !hidden.recovery.verified;
        assert RecoverySnapshot.gp(hidden.recovery.verified ? hidden.recovery.cost : null).equals(PresentationSnapshot.UNAVAILABLE);
        System.out.println("Presentation immutability, shared formatting and unavailable-account sanitization passed");
    }
}
