package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.List;
import javax.swing.SwingUtilities;

public final class RecoverySnapshotTest {
    private static PresentationSnapshot presentation(RecoverySnapshot recovery) {
        return new PresentationSnapshot(true, 60, 4588, 4000, 412, 0, 0, 0,
                0, 3, 1, "Ready", List.of(), 600, 0, "10%", 1,
                "Connected", "Verified", "Ready", "", 0, 0, recovery);
    }

    public static void main(String[] args) throws Exception {
        long now = HoldRecoveryTest.NOW + 60000;
        Trade trade = HoldRecoveryTest.held();
        SlotBook book = new SlotBook(List.of(trade));
        RecoverySnapshot loss = RecoverySnapshot.capture(book,
                id -> HoldRecoveryTest.quote(90, now), now, 120);
        assert loss.verified && loss.positions.size() == 1;
        assert loss.cost == 600 && loss.estimatedNetValue == 504L;
        assert loss.unrealized == -96L;
        RecoverySnapshot.Position position = loss.positions.get(0);
        assert position.quantity == 6 && position.collectedProceeds == 588;
        assert position.target == 103 && position.ageSeconds == 60;
        assert position.recordedLocation.equals("Inventory (recorded)");
        assert book.reserved == 412 && book.riskExposure == 600;
        assert book.active.isEmpty();

        RecoverySnapshot gain = RecoverySnapshot.capture(book,
                id -> HoldRecoveryTest.quote(150, now), now, 120);
        assert gain.estimatedNetValue == 858L && gain.unrealized == 258L;
        RecoverySnapshot stale = RecoverySnapshot.capture(book,
                id -> HoldRecoveryTest.quote(150, now - 121000), now, 120);
        assert stale.cost == 600 && stale.estimatedNetValue == null && stale.unrealized == null;
        RecoverySnapshot missing = RecoverySnapshot.capture(book, id -> null, now, 120);
        assert missing.estimatedNetValue == null && missing.positions.size() == 1;
        RecoverySnapshot future = RecoverySnapshot.capture(book,
                id -> HoldRecoveryTest.quote(150, now + 1000), now, 120);
        assert future.estimatedNetValue == null;

        trade.bankedStock = true;
        RecoverySnapshot banked = RecoverySnapshot.capture(new SlotBook(List.of(trade)),
                id -> null, now, 120);
        assert banked.positions.get(0).recordedLocation.equals("Bank (recorded)");
        assert position.recordedLocation.equals("Inventory (recorded)");
        trade.bankedStock = false;
        trade.beginSale(2, 150);
        RecoverySnapshot active = RecoverySnapshot.capture(new SlotBook(List.of(trade)),
                id -> HoldRecoveryTest.quote(150, now), now, 120);
        assert active.positions.isEmpty() && active.cost == 0;
        assert active.estimatedNetValue == 0L && active.unrealized == 0L;

        SwingUtilities.invokeAndWait(() -> {
            RecoveryPanel panel = new RecoveryPanel();
            panel.render(presentation(loss));
            assert panel.rowCount() == 1;
            assert panel.valueAt(0, 3).equals("600 GP");
            assert panel.valueAt(0, 5).equals("504 GP");
            assert panel.valueAt(0, 6).equals("-96 GP");
            panel.render(presentation(stale));
            assert panel.valueAt(0, 5).equals(PresentationSnapshot.UNAVAILABLE);
            assert panel.valueAt(0, 6).equals(PresentationSnapshot.UNAVAILABLE);
            panel.render(PresentationSnapshot.unavailable(61, "Disconnected"));
            assert panel.rowCount() == 0;
            assert panel.summaryText().equals("Recovery data unavailable");
        });
        System.out.println("Recovery cost basis, valuation freshness, slot isolation and UI invalidation passed");
    }
}
