package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.awt.BorderLayout;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;
import javax.swing.table.AbstractTableModel;

/** Five-minute public comparisons. The live strategy is still subject to the Decisions checks. */
final class StrategyPanel extends JPanel {
    private static final long serialVersionUID = 1L;
    private final JLabel status = new JLabel("Waiting for five-minute observations");
    final Rows model = new Rows();
    private StrategyBook last;
    private boolean closed;

    static final class Rows extends AbstractTableModel {
        private static final long serialVersionUID = 1L;
        private static final String[] HEADERS = {"Item", "ID", "5m samples", "Profile", "75% GP",
                "100% GP", "125% GP", "Passes", "Evaluation"};
        private final List<Object[]> rows = new ArrayList<>();
        public int getRowCount() { return rows.size(); }
        public int getColumnCount() { return HEADERS.length; }
        public String getColumnName(int col) { return HEADERS[col]; }
        public Class<?> getColumnClass(int col) {
            if (col == 1 || col == 2 || col == 7) return Integer.class;
            return col >= 4 && col <= 6 ? Long.class : String.class;
        }
        public Object getValueAt(int row, int col) { return rows.get(row)[col]; }

        void update(StrategyBook book) {
            rows.clear();
            book.items.forEach((id, item) -> {
                if (item.results.isEmpty()) rows.add(new Object[]{item.name, id, item.samples,
                        "—", null, null, null, null, "Need 48 consecutive 5m samples"});
                for (var test : item.results) rows.add(new Object[]{item.name, id, item.samples,
                        test.profile.name(), test.scores[0], test.scores[1], test.scores[2],
                        test.passed, test.reason});
            });
            fireTableDataChanged();
        }
    }

    StrategyPanel() {
        super(new BorderLayout(0, 5));
        add(status, BorderLayout.NORTH);
        JTable table = new JTable(model);
        table.setAutoCreateRowSorter(true);
        table.setFillsViewportHeight(true);
        table.getColumnModel().getColumn(0).setPreferredWidth(180);
        table.getColumnModel().getColumn(3).setPreferredWidth(120);
        table.getColumnModel().getColumn(8).setPreferredWidth(240);
        add(new JScrollPane(table));
        add(new JLabel("Virtual risk-adjusted scores across three tests. 100% is baseline. "
                + "See Decisions for actual pricing."), BorderLayout.SOUTH);
    }

    void publish(StrategyBook book) {
        if (last == book) return;
        last = book;
        SwingUtilities.invokeLater(() -> {
            if (closed) return;
            status.setText(book.status);
            model.update(book);
        });
    }

    void close() { closed = true; }
}
