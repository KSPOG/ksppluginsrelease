package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;

/** Read-only recovery dashboard. All financial values originate in RecoverySnapshot. */
final class RecoveryPanel extends JPanel {
    private final JLabel summary = new JLabel(PresentationSnapshot.UNAVAILABLE);
    private final JLabel coverage = new JLabel(PresentationSnapshot.UNAVAILABLE);
    private final DefaultTableModel model = new DefaultTableModel(new Object[]{
        "Item", "Quantity", "Recorded location", "Remaining cost", "Collected proceeds",
        "Estimated net value", "Unrealized P/L", "Recovery target", "Held duration",
        "Average acquisition price", "Original cost", "Purchased", "Sold", "Status",
        "Valuation status", "Quote age", "Journal reason", "Transaction ID"
    }, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    private List<List<String>> previous = List.of();

    RecoveryPanel() {
        super(new BorderLayout(8, 8));
        JTable table = new JTable(model);
        table.setRowHeight(26);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        javax.swing.table.TableRowSorter<DefaultTableModel> sorter = new javax.swing.table.TableRowSorter<>(model);
        java.util.function.Function<Object, java.math.BigDecimal> numeric = value -> {
            if (value == null) return null;
            String text = value.toString().replace(",", "").replace(" GP", "").replaceFirst("s$", "").trim();
            try {
                if (text.contains(":")) {
                    String[] parts = text.split(":", -1);
                    if (parts.length != 3) return null;
                    return new java.math.BigDecimal(parts[0]).multiply(java.math.BigDecimal.valueOf(3600))
                            .add(new java.math.BigDecimal(parts[1]).multiply(java.math.BigDecimal.valueOf(60)))
                            .add(new java.math.BigDecimal(parts[2]));
                }
                return new java.math.BigDecimal(text);
            } catch (NumberFormatException ignored) {
                return null;
            }
        };
        java.util.Comparator<Object> comparator = (first, second) -> {
            java.math.BigDecimal a = numeric.apply(first);
            java.math.BigDecimal b = numeric.apply(second);
            if (a == null) return b == null ? 0 : 1;
            return b == null ? -1 : a.compareTo(b);
        };
        for (int column : new int[]{1, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 15}) {
            sorter.setComparator(column, comparator);
        }
        sorter.setSortsOnUpdates(true);
        table.setRowSorter(sorter);
        for (int i = 0; i < table.getColumnCount(); i++) {
            table.getColumnModel().getColumn(i).setPreferredWidth(i == 16 || i == 17 ? 280 : i == 0 ? 180 : 145);
        }
        JPanel header = new JPanel(new GridLayout(0, 1, 0, 4));
        header.add(summary);
        header.add(coverage);
        header.add(new JLabel("Parked positions only. Estimates are after fees; stock locations are journal records."));
        add(header, BorderLayout.NORTH);
        add(new JScrollPane(table), BorderLayout.CENTER);
    }

    void render(PresentationSnapshot data) {
        RecoverySnapshot recovery = data.recovery;
        if (!recovery.verified) {
            summary.setText("Recovery data unavailable");
            coverage.setText(PresentationSnapshot.UNAVAILABLE);
            previous = List.of();
            if (model.getRowCount() != 0) model.setRowCount(0);
            return;
        }
        summary.setText("Positions: " + recovery.positions.size() + " | Remaining cost: " + RecoverySnapshot.gp(recovery.cost)
                + " | Estimated net value: " + RecoverySnapshot.gp(recovery.estimatedNetValue)
                + " | Unrealized P/L: " + RecoverySnapshot.gp(recovery.unrealized));
        coverage.setText("Valued positions: " + recovery.coverage()
                + " | Covered cost: " + RecoverySnapshot.gp(recovery.valuedCost)
                + " | Oldest holding: " + (recovery.positions.isEmpty() ? "None" : RecoverySnapshot.duration(recovery.oldestAgeSeconds)));
        List<List<String>> rows = new ArrayList<>();
        for (RecoverySnapshot.Position position : recovery.positions) {
            rows.add(List.of(position.name == null ? Integer.toString(position.item) : position.name,
                    Integer.toString(position.quantity), position.recordedLocation, RecoverySnapshot.gp(position.cost),
                    RecoverySnapshot.gp(position.collectedProceeds), RecoverySnapshot.gp(position.estimatedNetValue),
                    RecoverySnapshot.gp(position.unrealized),
                    position.target > 0 ? RecoverySnapshot.gp((long) position.target) : PresentationSnapshot.UNAVAILABLE,
                    RecoverySnapshot.duration(position.ageSeconds),
                    position.averageAcquisitionPrice == null ? PresentationSnapshot.UNAVAILABLE
                            : String.format(Locale.US, "%,.2f GP", position.averageAcquisitionPrice),
                    RecoverySnapshot.gp(position.originalCost), Integer.toString(position.purchased),
                    Integer.toString(position.sold), position.status, position.valuationStatus,
                    position.quoteAgeSeconds < 0 ? PresentationSnapshot.UNAVAILABLE : position.quoteAgeSeconds + "s",
                    position.reason, position.transactionId == null ? PresentationSnapshot.UNAVAILABLE : position.transactionId));
        }
        if (previous.equals(rows)) return;
        previous = List.copyOf(rows);
        int common = Math.min(model.getRowCount(), rows.size());
        for (int row = 0; row < common; row++) {
            for (int column = 0; column < model.getColumnCount(); column++) {
                String value = rows.get(row).get(column);
                if (!value.equals(model.getValueAt(row, column))) model.setValueAt(value, row, column);
            }
        }
        while (model.getRowCount() > rows.size()) model.removeRow(model.getRowCount() - 1);
        for (int row = common; row < rows.size(); row++) model.addRow(rows.get(row).toArray());
    }

    String summaryText() { return summary.getText(); }
    String coverageText() { return coverage.getText(); }
    int rowCount() { return model.getRowCount(); }
    Object valueAt(int row, int column) { return model.getValueAt(row, column); }
}
