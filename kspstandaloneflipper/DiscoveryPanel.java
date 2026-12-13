package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.awt.*;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.*;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;

/** Displays immutable public observations beside account-only settled results. */
final class DiscoveryPanel extends JPanel {
    private static final long serialVersionUID = 1L;
    private final JLabel progress = new JLabel("Waiting for the next healthy hourly-backed refresh");
    final Profiles model = new Profiles();
    final JTable table = new JTable(model);

    static final class Profiles extends AbstractTableModel {
        private static final long serialVersionUID = 1L;
        private static final String[] COLUMNS = {"Item", "ID", "Market", "Samples", "Spread GP",
                "Positive %", "Flow/h", "Volatility %", "Virtual GP", "Closed", "Held",
                "Live flips", "Live GP", "Last UTC", "Virtual bid qty"};
        AutoResearch.Snapshot snapshot;
        Ranking ranking;

        public int getRowCount() { return snapshot == null ? 0 : snapshot.ranked.size(); }
        public int getColumnCount() { return COLUMNS.length; }
        public String getColumnName(int col) { return COLUMNS[col]; }
        public Class<?> getColumnClass(int col) {
            switch (col) {
                case 0: case 2: case 13: return String.class;
                case 1: case 9: case 10: case 14: return Integer.class;
                case 4: case 5: case 6: case 7: return Double.class;
                default: return Long.class;
            }
        }

        public Object getValueAt(int row, int col) {
            var p = snapshot.ranked.get(row);
            switch (col) {
                case 0: return p.name;
                case 1: return p.id;
                case 2: return p.members ? "Members" : "F2P";
                case 3: return p.samples;
                case 4: return p.meanMargin;
                case 5: return 100.0 * p.positive / p.samples;
                case 6: return p.meanFlow;
                case 7: return p.volatility();
                case 8: return p.wallet.realized;
                case 9: return p.wallet.count;
                case 10: return p.wallet.held;
                case 11: return ranking.settlements(p.id);
                case 12: return ranking.settledProfit(p.id);
                case 13: return java.time.Instant.ofEpochMilli(p.lastObservation()).toString().substring(0, 19).replace('T', ' ');
                case 14: return p.wallet.requested;
                default: throw new IndexOutOfBoundsException();
            }
        }
    }

    private final AtomicReference<Runnable> pending = new AtomicReference<>();
    private AutoResearch.Snapshot last;
    private Ranking ledger;
    private String feed;
    private boolean closed;

    DiscoveryPanel(JTextField item) {
        super(new BorderLayout(0, 5));
        add(progress, BorderLayout.NORTH);
        table.setAutoCreateRowSorter(true);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        table.setFillsViewportHeight(true);
        int[] widths = {148, 64, 78, 70, 85, 83, 86, 91, 95, 64, 62, 76, 91, 150, 112};
        for (int i = 0; i < table.getColumnCount(); i++)
            table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        table.setDefaultRenderer(Double.class, new DefaultTableCellRenderer() {
            private static final long serialVersionUID = 1L;
            @Override protected void setValue(Object value) {
                setHorizontalAlignment(RIGHT);
                setText(value == null ? "—" : String.format(java.util.Locale.ROOT, "%,.2f", value));
            }
        });
        add(new JScrollPane(table));
        JPanel footer = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JButton inspect = new JButton("Use selected ID");
        inspect.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row >= 0) {
                item.setText(table.getValueAt(row, table.convertColumnIndexToView(1)).toString());
                item.postActionEvent();
            }
        });
        footer.add(inspect);
        footer.add(new JLabel("Then Refresh report for fill evidence. Virtual GP is simulated net. Live GP is settled account profit."));
        add(footer, BorderLayout.SOUTH);
    }

    // Only the script thread submits updates. A busy EDT needs just the newest snapshot.
    void publish(AutoResearch.Snapshot snapshot, Ranking ranking, String status) {
        if (last == snapshot && ledger == ranking && status.equals(feed)) return;
        last = snapshot;
        ledger = ranking;
        feed = status;
        Runnable render = () -> render(snapshot, ranking, status);
        if (pending.getAndSet(render) == null) SwingUtilities.invokeLater(() -> {
            Runnable latest = pending.getAndSet(null);
            if (latest != null) latest.run();
        });
    }

    void render(AutoResearch.Snapshot snapshot, Ranking ranking, String status) {
        if (closed) return;
        progress.setText(status + " • " + snapshot.status);
        progress.setToolTipText(progress.getText());
        if (model.snapshot == snapshot && model.ranking == ranking) return;
        int selected = table.getSelectedRow();
        int id = selected < 0 ? -1 : model.snapshot.ranked.get(table.convertRowIndexToModel(selected)).id;
        model.snapshot = snapshot;
        model.ranking = ranking;
        model.fireTableDataChanged();
        if (id > 0) {
            int index = snapshot.profiles.containsKey(id) ? snapshot.ranked.indexOf(snapshot.profiles.get(id)) : -1;
            if (index >= 0) {
                int row = table.convertRowIndexToView(index);
                table.setRowSelectionInterval(row, row);
            }
        }
    }

    void close() {
        closed = true;
        pending.set(null);
    }
}
