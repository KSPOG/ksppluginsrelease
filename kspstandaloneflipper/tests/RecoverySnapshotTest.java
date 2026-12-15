package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.List;
import javax.swing.SwingUtilities;

public final class RecoverySnapshotTest {
    private static PresentationSnapshot presentation(RecoverySnapshot recovery) {
        return new PresentationSnapshot(true, 60, 4588, 4000, 412, 0, 0, 0,
                0, 3, 1, "Ready", List.of(), 600, 0, "10%", 1,
                "Connected", "Verified", "Ready", "", 0, 0, recovery);
    }

    private static String balanceValue(ProfitDashboard dashboard, int index) {
        javax.swing.JPanel cell = (javax.swing.JPanel) dashboard.balances.getComponent(index);
        return ((javax.swing.JLabel) cell.getComponent(1)).getText();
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
        assert loss.valuedPositions == 1;
        assert loss.valuedCost == 600;
        assert loss.oldestAgeSeconds == 60;
        assert loss.coverage().equals("1 / 1");
        RecoverySnapshot.Position position = loss.positions.get(0);
        assert position.quantity == 6 && position.collectedProceeds == 588;
        assert position.purchased == 10;
        assert position.sold == 4;
        assert position.originalCost == 1000;
        assert position.averageAcquisitionPrice == 100.0;
        assert position.transactionId.equals(trade.id);
        assert position.valuationStatus.equals("Fresh");
        assert position.quoteAgeSeconds == 0;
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
        assert future.positions.get(0).valuationStatus.equals("Invalid quote timestamp");
        assert stale.valuedPositions == 0;
        assert stale.valuedCost == 0;
        assert stale.positions.get(0).valuationStatus.equals("Stale quote");
        assert stale.positions.get(0).quoteAgeSeconds == 121;
        assert missing.positions.get(0).valuationStatus.equals("No usable quote");
        Trade second = HoldRecoveryTest.held();
        second.item = 559;
        second.holdAt = second.abortAt = HoldRecoveryTest.NOW - 30000;
        RecoverySnapshot mixed = RecoverySnapshot.capture(new SlotBook(List.of(trade, second)),
                id -> id == 558 ? HoldRecoveryTest.quote(90, now) : null, now, 120);
        assert mixed.cost == 1200;
        assert mixed.valuedCost == 600;
        assert mixed.valuedPositions == 1;
        assert mixed.coverage().equals("1 / 2");
        assert mixed.oldestAgeSeconds == 90;
        assert mixed.estimatedNetValue == null;
        assert mixed.unrealized == null;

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
            javax.swing.JScrollPane scroll = (javax.swing.JScrollPane) ((java.awt.BorderLayout) panel.getLayout()).getLayoutComponent(java.awt.BorderLayout.CENTER);
            javax.swing.JTable table = (javax.swing.JTable) scroll.getViewport().getView();
            javax.swing.table.TableRowSorter<?> sorter = (javax.swing.table.TableRowSorter<?>) table.getRowSorter();
            java.util.Comparator<Object> numeric = (java.util.Comparator<Object>) sorter.getComparator(3);
            assert numeric.compare("900 GP", "1,200 GP") < 0;
            assert numeric.compare("-1,200 GP", "-96 GP") < 0;
            assert numeric.compare("0 GP", "-96 GP") > 0;
            assert numeric.compare("100.00 GP", "99.99 GP") > 0;
            assert numeric.compare("9", "10") < 0;
            assert numeric.compare("9s", "121s") < 0;
            assert numeric.compare("99:59:59", "100:00:00") < 0;
            assert numeric.compare("600 GP", PresentationSnapshot.UNAVAILABLE) < 0;
            assert numeric.compare(PresentationSnapshot.UNAVAILABLE, PresentationSnapshot.UNAVAILABLE) == 0;
            assert sorter.getSortsOnUpdates();
            for (int column : new int[]{1, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 15}) {
                assert sorter.getComparator(column) == numeric;
            }
            panel.render(presentation(mixed));
            sorter.setSortKeys(List.of(new javax.swing.RowSorter.SortKey(8, javax.swing.SortOrder.DESCENDING)));
            assert table.convertRowIndexToModel(0) == 1;
            sorter.setSortKeys(List.of(new javax.swing.RowSorter.SortKey(8, javax.swing.SortOrder.ASCENDING)));
            assert table.convertRowIndexToModel(0) == 0;
            sorter.setSortKeys(List.of());
            panel.render(presentation(loss));
            assert panel.rowCount() == 1;
            assert panel.valueAt(0, 3).equals("600 GP");
            assert panel.valueAt(0, 5).equals("504 GP");
            assert panel.valueAt(0, 6).equals("-96 GP");
            assert panel.valueAt(0, 9).equals("100.00 GP");
            assert panel.valueAt(0, 14).equals("Fresh");
            assert panel.coverageText().contains("1 / 1");
            panel.render(presentation(mixed));
            assert panel.rowCount() == 2;
            assert panel.coverageText().contains("1 / 2");
            panel.render(presentation(stale));
            assert panel.rowCount() == 1;
            assert panel.valueAt(0, 14).equals("Stale quote");
            assert panel.valueAt(0, 5).equals(PresentationSnapshot.UNAVAILABLE);
            assert panel.valueAt(0, 6).equals(PresentationSnapshot.UNAVAILABLE);
            panel.render(PresentationSnapshot.unavailable(61, "Disconnected"));
            assert panel.rowCount() == 0;
            assert panel.summaryText().equals("Recovery data unavailable");
            assert panel.coverageText().equals(PresentationSnapshot.UNAVAILABLE);
            ProfitDashboard dashboard = new ProfitDashboard();
            dashboard.presentation(presentation(loss));
            assert balanceValue(dashboard, 9).equals("600 GP");
            assert balanceValue(dashboard, 10).equals("504 GP");
            assert balanceValue(dashboard, 11).equals("-96 GP");
            dashboard.presentation(presentation(mixed));
            assert balanceValue(dashboard, 9).equals("1,200 GP");
            assert balanceValue(dashboard, 10).equals(PresentationSnapshot.UNAVAILABLE);
            dashboard.presentation(PresentationSnapshot.unavailable(61, "Disconnected"));
            assert balanceValue(dashboard, 9).equals(PresentationSnapshot.UNAVAILABLE);
            assert balanceValue(dashboard, 11).equals(PresentationSnapshot.UNAVAILABLE);
        });
        System.out.println("Recovery cost basis, valuation freshness, slot isolation and UI invalidation passed");
    }
}
