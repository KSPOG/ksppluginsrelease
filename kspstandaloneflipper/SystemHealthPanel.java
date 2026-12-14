package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.awt.BorderLayout;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;

/** Read-only system diagnostics rendered from the shared presentation snapshot. */
final class SystemHealthPanel extends JPanel {
    private static final String[] LABELS = {"Plugin version", "Client runtime", "Account data", "Current status", "Market feed", "Market data age", "Journal integrity", "Recovery status", "Entry blocker"};
    private final DefaultTableModel model = new DefaultTableModel(new Object[]{"Component", "Current state"}, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };

    SystemHealthPanel() {
        super(new BorderLayout(8, 8));
        for (String label : LABELS) model.addRow(new Object[]{label, PresentationSnapshot.UNAVAILABLE});
        JTable table = new JTable(model);
        table.setRowHeight(26);
        table.getColumnModel().getColumn(0).setPreferredWidth(180);
        table.getColumnModel().getColumn(1).setPreferredWidth(480);
        add(new JLabel("System Health - read-only diagnostics"), BorderLayout.NORTH);
        add(new JScrollPane(table), BorderLayout.CENTER);
        render(PresentationSnapshot.unavailable(0, "Waiting for account data"));
    }

    void render(PresentationSnapshot data) {
        String[] values = {StandaloneFlipperPlugin.VERSION, data.runtime(), data.verified ? "Verified" : PresentationSnapshot.UNAVAILABLE, data.status, data.marketStatus, data.marketAge < 0 ? PresentationSnapshot.UNAVAILABLE : data.marketAge + " seconds", data.journalStatus, data.recoveryStatus, data.verified ? (data.blocker.isEmpty() ? "None reported" : data.blocker) : PresentationSnapshot.UNAVAILABLE};
        for (int i = 0; i < values.length; i++) {
            if (!values[i].equals(model.getValueAt(i, 1))) model.setValueAt(values[i], i, 1);
        }
    }

    String valueAt(int row) { return String.valueOf(model.getValueAt(row, 1)); }
}
