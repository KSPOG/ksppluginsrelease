package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.awt.BorderLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;

/** Read-only recovery dashboard. All financial values originate in RecoverySnapshot. */
final class RecoveryPanel extends JPanel {
    private final JLabel summary = new JLabel(PresentationSnapshot.UNAVAILABLE);
    private final DefaultTableModel model = new DefaultTableModel(new Object[]{
        "Item", "Quantity", "Recorded location", "Remaining cost", "Collected proceeds",
        "Estimated net value", "Unrealized P/L", "Recovery target", "Held duration"
    }, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    private List<List<String>> previous = List.of();

    RecoveryPanel() {
        super(new BorderLayout(8, 8));
        JTable table = new JTable(model);
        table.setRowHeight(26);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        table.setAutoCreateRowSorter(true);
        for (int i = 0; i < table.getColumnCount(); i++) {
            table.getColumnModel().getColumn(i).setPreferredWidth(i == 0 ? 180 : 145);
        }
        JPanel header = new JPanel(new BorderLayout(4, 4));
        header.add(summary, BorderLayout.NORTH);
        header.add(new JLabel("Parked positions only. Values are estimates after fees, not realized profit. Stock locations are journal records."), BorderLayout.SOUTH);
        add(header, BorderLayout.NORTH);
        add(new JScrollPane(table), BorderLayout.CENTER);
    }

    private static String gp(Long amount) {
        return amount == null ? PresentationSnapshot.UNAVAILABLE : String.format(Locale.US, "%,d GP", amount);
    }

    void render(PresentationSnapshot data) {
        RecoverySnapshot recovery = data.recovery;
        if (!recovery.verified) {
            summary.setText("Recovery data unavailable");
            previous = List.of();
            if (model.getRowCount() != 0) model.setRowCount(0);
            return;
        }
        summary.setText("Positions: " + recovery.positions.size() + " | Remaining cost: " + gp(recovery.cost)
                + " | Estimated net value: " + gp(recovery.estimatedNetValue)
                + " | Unrealized P/L: " + gp(recovery.unrealized));
        List<List<String>> rows = new ArrayList<>();
        for (RecoverySnapshot.Position position : recovery.positions) {
            rows.add(List.of(position.name == null ? Integer.toString(position.item) : position.name,
                    Integer.toString(position.quantity), position.recordedLocation, gp(position.cost),
                    gp(position.collectedProceeds), gp(position.estimatedNetValue), gp(position.unrealized),
                    position.target > 0 ? gp((long) position.target) : PresentationSnapshot.UNAVAILABLE,
                    String.format(Locale.ROOT, "%02d:%02d:%02d", position.ageSeconds / 3600,
                            position.ageSeconds / 60 % 60, position.ageSeconds % 60)));
        }
        if (previous.equals(rows)) return;
        previous = List.copyOf(rows);
        model.setRowCount(0);
        for (List<String> row : rows) model.addRow(row.toArray());
    }

    String summaryText() { return summary.getText(); }
    int rowCount() { return model.getRowCount(); }
    Object valueAt(int row, int column) { return model.getValueAt(row, column); }
}
