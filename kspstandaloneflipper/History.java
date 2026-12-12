package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.awt.BorderLayout;
import java.awt.GraphicsEnvironment;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Collection;
import java.util.Locale;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;

/** All painting and window operations run on the Swing event thread. */
final class History {
    private static final String[] HEAD = {
        "Started UTC",
        "Seconds",
        "Item",
        "ID",
        "Requested",
        "Buy limit GP",
        "Bought",
        "Cost",
        "Sell limit GP",
        "Sold",
        "Sale field",
        "Received",
        "Tax",
        "Net",
        "ROI %",
        "Outstanding",
        "State",
        "Review",
        "Transaction"
    };
    private JFrame frame;
    private DefaultTableModel model;
    private JLabel summary;

    static final class Stats {
        long net, cost, proceeds, wins, losses, count;
        double roi;

        Stats(Collection<Trade> trades, long since) {
            for (Trade t : trades) {
                if (t.phase != Trade.Phase.COMPLETE || t.updated < since) continue;
                net += t.net();
                cost += t.cost;
                proceeds += t.proceeds;
                count++;
                if (t.net() > 0) wins++;
                if (t.net() < 0) losses++;
                roi += 100.0 * t.net() / t.cost;
            }
            if (count > 0) roi /= count;
        }

        long perHour(long seconds) {
            return seconds <= 0 ? 0 : Math.round(net * 3600.0 / seconds);
        }
    }

    static Object[] row(Trade t) {
        boolean done = t.phase == Trade.Phase.COMPLETE;
        return new Object[] {
            Instant.ofEpochMilli(t.created).toString(),
            (t.updated - t.created) / 1000,
            t.name,
            t.item,
            t.requested,
            t.buy,
            t.purchased,
            t.cost,
            t.sell,
            t.sold,
            t.saleValue,
            t.proceeds,
            t.tax < 0 ? null : t.tax,
            done ? t.net() : null,
            done ? 100.0 * t.net() / t.cost : null,
            t.outstanding(),
            t.phase.name(),
            t.reason,
            t.id
        };
    }

    static String csv(Object[] fields) {
        StringBuilder line = new StringBuilder();
        for (Object field : fields) {
            if (line.length() != 0) line.append(',');
            String value = field == null ? "" : field.toString();
            if (field instanceof String && value.stripLeading().matches("[=+@-].*"))
                value = "'" + value;
            line.append('"').append(value.replace("\"", "\"\"")).append('"');
        }
        return line.append("\r\n").toString();
    }

    private void export(JTable table) {
        JFileChooser chooser = new JFileChooser();
        if (chooser.showSaveDialog(frame) != JFileChooser.APPROVE_OPTION) return;
        Path file = chooser.getSelectedFile().toPath();
        StringBuilder data = new StringBuilder(csv(HEAD));
        for (int i = 0; i < table.getRowCount(); i++) {
            Object[] fields = new Object[HEAD.length];
            int index = table.convertRowIndexToModel(i);
            for (int j = 0; j < fields.length; j++) fields[j] = model.getValueAt(index, j);
            data.append(csv(fields));
        }
        try {
            Files.writeString(file, data, java.nio.file.StandardOpenOption.CREATE_NEW);
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(frame, "Choose a new file. " + ex.getMessage());
        }
    }

    void update(Collection<Trade> trades, long start) {
        if (GraphicsEnvironment.isHeadless()) return;
        Object[][] rows = trades.stream().map(History::row).toArray(Object[][]::new);
        long now = System.currentTimeMillis();
        Stats all = new Stats(trades, 0);
        String totals =
                String.format(
                        Locale.ROOT,
                        "Session %d GP    24h %d    7d %d    Lifetime %d    Cost %d    Received %d "
                            + "   Wins/losses %d/%d    Mean %d GP",
                        new Stats(trades, start).net,
                        new Stats(trades, now - 86400000L).net,
                        new Stats(trades, now - 604800000L).net,
                        all.net,
                        all.cost,
                        all.proceeds,
                        all.wins,
                        all.losses,
                        all.count == 0 ? 0 : all.net / all.count);
        SwingUtilities.invokeLater(
                () -> {
                    if (frame == null) create();
                    model.setRowCount(0);
                    for (Object[] row : rows) model.addRow(row);
                    summary.setText(totals);
                });
    }

    private void create() {
        frame = new JFrame("KSP • GE history");
        model =
                new DefaultTableModel(HEAD, 0) {
                    private static final long serialVersionUID = 1L;

                    @Override
                    public boolean isCellEditable(int r, int c) {
                        return false;
                    }
                };
        JTable table = new JTable(model);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        TableRowSorter<DefaultTableModel> sorter = new TableRowSorter<>(model);
        table.setRowSorter(sorter);
        for (int i = 0; i < HEAD.length; i++) {
            table.getColumnModel()
                    .getColumn(i)
                    .setPreferredWidth(i == 0 || i == 2 || i >= 16 ? 245 : 110);
            if (i != 0 && i != 2 && i < 16)
                sorter.setComparator(
                        i,
                        (a, b) ->
                                Double.compare(
                                        ((Number) a).doubleValue(), ((Number) b).doubleValue()));
        }
        JTextField filter = new JTextField(22);
        filter.addActionListener(
                e ->
                        sorter.setRowFilter(
                                RowFilter.regexFilter(
                                        "(?i)" + java.util.regex.Pattern.quote(filter.getText()))));
        JButton save = new JButton("Export visible CSV");
        save.addActionListener(e -> export(table));
        JPanel bar = new JPanel();
        bar.add(new JLabel("Filter + Enter"));
        bar.add(filter);
        bar.add(save);
        frame.add(bar, BorderLayout.NORTH);
        frame.add(new JScrollPane(table));
        summary = new JLabel();
        frame.add(summary, BorderLayout.SOUTH);
        frame.setSize(1050, 420);
        frame.setVisible(true);
    }

    void close() {
        SwingUtilities.invokeLater(
                () -> {
                    if (frame != null) frame.dispose();
                    frame = null;
                });
    }
}
