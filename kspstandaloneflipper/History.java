package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.awt.BorderLayout;
import java.awt.GraphicsEnvironment;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Collection;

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
        "Transaction",
        "Avg paid",
        "Avg received",
        "Gross if known"
    };

    static final class ArchiveRequest {
        final String id;
        final long originalGP;
        final ReviewEvidence confirmed;

        ArchiveRequest(String id, long originalGP) {
            this(id, originalGP, null);
        }

        ArchiveRequest(String id, long originalGP, ReviewEvidence confirmed) {
            this.confirmed = confirmed;
            this.id = id;
            this.originalGP = originalGP;
        }
    }

    private java.util.Set<String> legacyIds = java.util.Collections.emptySet();
    private JLabel archiveStatus;

    void feedback(String message) {
        post(
                () -> {
                    if (archiveStatus != null) archiveStatus.setText(message);
                });
    }

    private final java.util.Deque<ArchiveRequest> requests = new java.util.ArrayDeque<>();

    private volatile boolean confirming;

    synchronized void enqueue(ArchiveRequest next) {
        // Keep distinct selections. A confirmation supersedes a repeat inspection of that ID.
        if (next.confirmed != null) {
            requests.removeIf(r -> r.id.equals(next.id));
            requests.addFirst(next);
        } else if (requests.stream().noneMatch(r -> r.id.equals(next.id))) requests.addLast(next);
    }

    synchronized ArchiveRequest takeRequest() {
        return confirming ? null : requests.pollFirst();
    }

    void confirmReview(ReviewEvidence evidence) {
        long ticket = generation.get();
        confirming = true;
        post(ticket, () -> {
            try {
                promptReview(evidence, ticket);
            } finally {
                confirming = false;
            }
        });
    }

    private void promptReview(ReviewEvidence evidence, long ticket) {
        if (frame == null) return;
        String[] options = {"Keep in REVIEW", "I resolved this trade — archive"};
        int choice = JOptionPane.showOptionDialog(frame, evidence.summary,
                "Verify manual resolution", JOptionPane.DEFAULT_OPTION,
                JOptionPane.WARNING_MESSAGE, null, options, options[0]);
        if (ticket != generation.get() || frame == null) return;
        if (choice == 1) {
            enqueue(new ArchiveRequest(evidence.id, 0, evidence));
        } else archiveStatus.setText("Kept in REVIEW");
    }

    private volatile boolean dismissed;
    private long snapshotGeneration = -1;
    private volatile ProfitDashboard.Snapshot cached;
    private JFrame frame;
    private DefaultTableModel model;
    private JLabel scanLabel;
    private ProfitDashboard profits;
    private DefaultTableModel periods, opportunities;
    private final java.util.concurrent.atomic.AtomicLong generation =
            new java.util.concurrent.atomic.AtomicLong();

    boolean dismissed() {
        return dismissed;
    }

    void post(Runnable render) {
        post(generation.get(), render);
    }

    private void post(long ticket, Runnable render) {
        SwingUtilities.invokeLater(
                () -> {
                    if (!dismissed && generation.get() == ticket) render.run();
                });
    }

    static void refreshRows(DefaultTableModel target, Object[][] data) {
        if (target.getRowCount() > data.length) target.setRowCount(data.length);
        for (int i = 0; i < data.length; i++) {
            if (i >= target.getRowCount()) target.addRow(data[i]);
            else
                for (int col = 0; col < data[i].length; col++) {
                    if (!java.util.Objects.equals(target.getValueAt(i, col), data[i][col]))
                        target.setValueAt(data[i][col], i, col);
                }
        }
    }

    void clearOpportunities(String reason) {
        if (dismissed || GraphicsEnvironment.isHeadless()) return;
        post(
                () -> {
                    if (frame == null) return;
                    opportunities.setRowCount(0);
                    refreshRows(effective, new Object[][] {{"Status", reason, ""}});
                    scanLabel.setText(reason);
                    scanLabel.setToolTipText(null);
                });
    }

    static Object[] metrics(String label, Stats stats) {
        return new Object[] {
            label,
            stats.count,
            stats.wins,
            stats.losses,
            stats.cost,
            stats.proceeds,
            stats.net,
            stats.count == 0 ? 0L : stats.net / stats.count,
            Math.round(stats.roi * 100.0) / 100.0,
            stats.weightedRoi()
        };
    }

    void decisions(Object[][] rows) {
        if (dismissed || GraphicsEnvironment.isHeadless()) return;
        post(
                () -> {
                    if (frame != null) refreshRows(effective, rows);
                });
    }

    void rate(Stats session, long seconds, SlotBook book, int inventory, int available) {
        if (dismissed || GraphicsEnvironment.isHeadless()) return;
        post(() -> {
            if (profits == null) return;
            profits.rate(session, seconds);
            profits.balances(book, inventory, available);
        });
    }

    void dashboard(Collection<Trade> trades, Stats session, Stats lifetime, long now, long seconds) {
        if (dismissed || GraphicsEnvironment.isHeadless()) return;
        long epoch = generation.get();
        ProfitDashboard.Snapshot snapshot = new ProfitDashboard.Snapshot(
                trades, snapshotGeneration == epoch ? cached : null);
        cached = snapshot;
        snapshotGeneration = epoch;
        Object[][] data = {
            metrics("Session", session),
            metrics("24 hours", new Stats(trades, now - 86400000L)),
            metrics("7 days", new Stats(trades, now - 604800000L)),
            metrics("Lifetime", lifetime)
        };
        post(epoch,
                () -> {
                    if (frame == null) return;
                    refreshRows(periods, data);
                    profits.render(snapshot, session, seconds);
                });
    }

    void opportunities(MarketScan scan, StandaloneFlipperConfig.Pricing strategy, String evidence) {
        if (dismissed || GraphicsEnvironment.isHeadless()) return;
        post(
                () -> {
                    if (frame == null) return;
                    refreshRows(opportunities, scan.entries.stream()
                            .map(MarketScan.Entry::row).toArray(Object[][]::new));
                    scanLabel.setText(
                            "Snapshot "
                                    + Instant.ofEpochMilli(scan.time)
                                    + "     "
                                    + strategy
                                    + "     Showing "
                                    + scan.entries.size()
                                    + " of "
                                    + scan.eligible
                                    + " eligible from "
                                    + scan.scanned);
                    scanLabel.setToolTipText(scan.filters + " | " + evidence);
                });
    }

    static DefaultTableModel readOnly(String... headers) {
        return new DefaultTableModel(headers, 0) {
            private static final long serialVersionUID = 1L;

            @Override
            public boolean isCellEditable(int r, int c) {
                return false;
            }

            @Override
            public Class<?> getColumnClass(int c) {
                // Sorters can cache column types before any rows arrive or after a null.
                switch (getColumnName(c)) {
                    case "ID": case "Buy": case "Sell": case "Qty": case "Flow floor":
                    case "Limit left": case "Requested": case "Bought": case "Sold":
                    case "5m samples": case "Stability %": case "Confidence":
                    case "Buy GP": case "Sell GP": case "Rebids": case "Resales":
                        return Integer.class;
                    case "Mean ROI %": case "Weighted ROI %":
                        return Double.class;
                    case "Flips": case "Wins": case "Losses": case "Purchases GP":
                    case "Proceeds GP": case "Realized GP": case "Mean GP":
                    case "Est. net GP": case "Est. GP/h": case "Committed GP":
                    case "Est. profit (GP)": case "Est. minutes":
                        return Long.class;
                    default:
                        return String.class;
                }
            }
        };
    }

    private DefaultTableModel items, managed, effective;
    private JLabel committed;

    static Object[] position(Trade t) {
        return new Object[] {
            t.phase == Trade.Phase.HELD ? "-" : Integer.toString(t.slot + 1),
            t.name,
            t.phase.name(),
            t.requested,
            t.purchased,
            t.sold,
            t.buy,
            t.sell,
            SlotBook.exposure(t),
            t.buyReprices,
            t.reprices,
            t.reason,
            t.diagnostic(),
            ProfitDashboard.estimate(t),
            t.id
        };
    }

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

        Double weightedRoi() {
            return cost > 0 ? 100.0 * net / cost : null;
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
            t.id,
            t.purchased == 0 ? null : (double) t.cost / t.purchased,
            t.sold == 0 || t.proceeds == 0 ? null : (double) t.proceeds / t.sold,
            done && t.tax >= 0 ? t.net() + t.tax : null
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

    void update(
            Collection<Trade> trades, Ranking ranking, SlotBook book, java.util.function.BooleanSupplier enabled) {
        if (dismissed || GraphicsEnvironment.isHeadless()) return;
        long epoch = generation.get();
        java.util.Set<String> legacy =
                trades.stream()
                        .filter(OrphanRecovery::legacy)
                        .map(t -> t.id)
                        .collect(java.util.stream.Collectors.toSet());
        Object[][] positions = book.open.stream().map(t -> {
            Object[] row = position(t);
            if (book.isolated.containsKey(t.id)) row[12] = book.isolated.get(t.id);
            return row;
        }).toArray(Object[][]::new);
        Object[][] performance = ranking.itemRows();
        Object[][] rows = trades.stream().map(History::row).toArray(Object[][]::new);
        post(epoch,
                () -> {
                    if (!enabled.getAsBoolean()) return;
                    if (frame == null) create();
                    legacyIds = legacy;
                    refreshRows(model, rows);
                    refreshRows(items, performance);
                    refreshRows(managed, positions);
                    committed.setText(
                            positions.length
                                    + " open transactions     Committed GP "
                                    + ProfitDashboard.number(book.reserved, false)
                                    + "     Reviews "
                                    + book.open.stream()
                                            .filter(t -> t.phase == Trade.Phase.REVIEW)
                                            .count()
                                    + "     Isolated " + book.isolated.size()
                                    + "     Pending collections "
                                    + book.open.stream()
                                            .filter(t -> t.collecting() || t.awaitingReceipt())
                                            .count());
                });
    }

    static int compareNumbers(Object a, Object b) {
        Number x = (Number) a, y = (Number) b;
        if (x instanceof Double || y instanceof Double)
            return Double.compare(x.doubleValue(), y.doubleValue());
        return Long.compare(x.longValue(), y.longValue());
    }

    private void create() {
        frame = new JFrame("KSP • Standalone GE Flipper");
        frame.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        frame.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosing(java.awt.event.WindowEvent event) {
                if (event.getWindow() == frame) dismiss();
            }
        });
        model =
                new DefaultTableModel(HEAD, 0) {
                    private static final long serialVersionUID = 1L;

                    @Override
                    public boolean isCellEditable(int r, int c) {
                        return false;
                    }
                };
        JTable table = new JTable(model);
        table.getColumnModel().getColumn(13).setHeaderValue("Realized GP");
        table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        TableRowSorter<DefaultTableModel> sorter = new TableRowSorter<>(model);
        sorter.setSortsOnUpdates(true);
        table.setRowSorter(sorter);
        for (int i = 0; i < HEAD.length; i++) {
            table.getColumnModel()
                    .getColumn(i)
                    .setPreferredWidth(i == 0 || i == 2 || i >= 16 ? 245 : 110);
            if ((i != 0 && i != 2 && i < 16) || i > 18)
                sorter.setComparator(i, History::compareNumbers);
        }
        ProfitDashboard.format(table, 13, 14, 21);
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
        JButton archive = new JButton("Archive reviewed trade");
        archive.addActionListener(
                e -> {
                    int row = table.getSelectedRow();
                    if (row < 0
                            || !"REVIEW"
                                    .equals(
                                            model.getValueAt(
                                                    table.convertRowIndexToModel(row), 16))) {
                        JOptionPane.showMessageDialog(frame, "Select a REVIEW row.");
                        return;
                    }
                    long ticket = generation.get();
                    int index = table.convertRowIndexToModel(row);
                    String id = model.getValueAt(index, 18).toString();
                    String item = model.getValueAt(index, 2) + " x " + model.getValueAt(index, 4);
                    long gp = 0;
                    if (((Number) model.getValueAt(index, 6)).intValue() > 0) {
                        archiveStatus.setText("Inspecting journal and live bank stock");
                        enqueue(new ArchiveRequest(id, 0));
                        return;
                    }
                    boolean legacy = legacyIds.contains(id);
                    if (legacy) {
                        int option = JOptionPane.showOptionDialog(frame,
                                "Choose how to verify " + item + ". For multiple reviews, verify each"
                                        + " refund independently before using manual settlement.",
                                "Zero-fill review", JOptionPane.DEFAULT_OPTION,
                                JOptionPane.WARNING_MESSAGE, null,
                                new String[] {"Original GP", "Manual settlement", "Cancel"}, "Cancel");
                        if (option != 0 && option != 1) return;
                        legacy = option == 0;
                    }
                    if (legacy) {
                        String input =
                                JOptionPane.showInputDialog(
                                        frame,
                                        item
                                                + " — missing original GP. Enable Execute offers"
                                                + " and close the bank.\n"
                                                + "Confirm no fills and a full refund by entering"
                                                + " inventory GP BEFORE the buy from your logs.\n"
                                                + "If unknown, cancel. Fresh GE and bank checks"
                                                + " must pass before archive.\n"
                                                + "Trading resumes after archive. No profit will be"
                                                + " recorded.",
                                        "Confirm legacy recovery",
                                        JOptionPane.WARNING_MESSAGE);
                        if (input == null) return;
                        try {
                            gp = Integer.parseInt(input.trim());
                            if (gp <= 0) throw new NumberFormatException();
                        } catch (NumberFormatException ex) {
                            JOptionPane.showMessageDialog(
                                    frame,
                                    "Enter a positive GP amount in digits without separators.");
                            return;
                        }
                    } else if (JOptionPane.showConfirmDialog(
                                    frame,
                                    item
                                            + " — confirm you verified no fills and a full refund."
                                            + " Disable Execute offers and reopen the bank.\n"
                                            + "No matching stock or offers may remain. This"
                                            + " excludes the trade from profit.",
                                    "Archive review",
                                    JOptionPane.YES_NO_OPTION)
                            != JOptionPane.YES_OPTION) return;
                    if (ticket == generation.get()) {
                        archiveStatus.setText("Waiting for script verification");
                        enqueue(new ArchiveRequest(id, gp));
                    }
                });
        bar.add(archive);
        JPanel transactions = new JPanel(new BorderLayout());
        transactions.add(bar, BorderLayout.NORTH);
        archiveStatus = new JLabel("Select a REVIEW transaction to inspect recovery options.");
        transactions.add(archiveStatus, BorderLayout.SOUTH);
        transactions.add(new JScrollPane(table));
        items =
                new DefaultTableModel(
                        new String[] {
                            "ID",
                            "Item",
                            "Flips",
                            "Wins",
                            "Losses",
                            "Sold",
                            "Realized GP",
                            "ROI %",
                            "Budget %",
                            "Last exclusion end UTC",
                            "Forecasts",
                            "Forecast GP",
                            "Matched net GP",
                            "Forecast min",
                            "Actual min",
                            "Item score",
                            "Profit accuracy %",
                            "Time accuracy %"
                        },
                        0) {
                    private static final long serialVersionUID = 1L;

                    @Override
                    public boolean isCellEditable(int r, int c) {
                        return false;
                    }

                    @Override
                    public Class<?> getColumnClass(int c) {
                        if (c == 1 || c == 9) return String.class;
                        if (c == 0 || c == 8 || c >= 15) return Integer.class;
                        if (c == 7) return Double.class;
                        return Long.class;
                    }
                };
        JTable performance = new JTable(items);
        performance.setAutoCreateRowSorter(true);
        ((TableRowSorter<?>) performance.getRowSorter()).setSortsOnUpdates(true);
        for (int i = 2; i < 9; i++)
            performance.getColumnModel().getColumn(i).setPreferredWidth(110);
        performance.getColumnModel().getColumn(1).setPreferredWidth(180);
        performance.getColumnModel().getColumn(9).setPreferredWidth(210);
        performance.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        for (int i = 10; i < performance.getColumnCount(); i++)
            performance.getColumnModel().getColumn(i).setPreferredWidth(140);
        ProfitDashboard.format(performance, 6, 7, 11, 12);
        performance.getColumnModel().getColumn(6).setPreferredWidth(145);
        periods =
                readOnly(
                        "Period",
                        "Flips",
                        "Wins",
                        "Losses",
                        "Purchases GP",
                        "Proceeds GP",
                        "Realized GP",
                        "Mean GP",
                        "Mean ROI %",
                        "Weighted ROI %");
        JTable dashboard = new JTable(periods);
        ProfitDashboard.format(dashboard, 6, 7, 8, 9);
        dashboard.setRowHeight(32);
        int[] widths = {92, 56, 56, 68, 144, 144, 134, 105, 108, 141};
        for (int i = 0; i < widths.length; i++) {
            javax.swing.table.TableColumn column = dashboard.getColumnModel().getColumn(i);
            column.setPreferredWidth(widths[i]);
            column.setMinWidth(widths[i] - 8);
        }
        dashboard.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        dashboard.setPreferredScrollableViewportSize(new java.awt.Dimension(960, 128));
        opportunities =
                readOnly(
                        "Item",
                        "ID",
                        "Buy",
                        "Sell",
                        "Qty",
                        "Est. net GP",
                        "Est. GP/h",
                        "Flow floor",
                        "Limit left",
                        "Trend",
                        "History trend",
                        "5m samples",
                        "Stability %",
                        "Confidence",
                        "Est. minutes");
        JTable candidates = new JTable(opportunities);
        candidates.setAutoCreateRowSorter(true);
        candidates.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        for (int i = 1; i < candidates.getColumnCount(); i++)
            candidates.getColumnModel().getColumn(i).setPreferredWidth(i < 5 ? 80 : 125);
        candidates.getColumnModel().getColumn(0).setPreferredWidth(215);
        ProfitDashboard.format(candidates, 5, 6);
        JPanel market = new JPanel(new BorderLayout());
        scanLabel = new JLabel("Waiting for eligible market scan");
        market.add(scanLabel, BorderLayout.NORTH);
        market.add(new JScrollPane(candidates));
        JTabbedPane tabs = new JTabbedPane();
        managed =
                readOnly(
                        "Slot",
                        "Item",
                        "State",
                        "Requested",
                        "Bought",
                        "Sold",
                        "Buy GP",
                        "Sell GP",
                        "Committed GP",
                        "Rebids",
                        "Resales",
                        "Review",
                        "Recovery / accounting",
                        "Est. profit (GP)",
                        "Transaction");
        JTable slots = new JTable(managed);
        slots.setAutoCreateRowSorter(true);
        slots.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        for (int i = 0; i < managed.getColumnCount(); i++)
            slots.getColumnModel()
                    .getColumn(i)
                    .setPreferredWidth(i >= 11 ? 350 : i == 1 ? 190 : i == 2 || i == 8 ? 140 : 85);
        slots.getColumnModel().getColumn(13).setPreferredWidth(140);
        slots.moveColumn(13, 3);
        ProfitDashboard.format(slots, 3);
        JPanel live = new JPanel(new BorderLayout());
        committed = new JLabel();
        live.add(committed, BorderLayout.NORTH);
        live.add(new JScrollPane(slots));
        JButton inspect = new JButton("Review selected purchase");
        inspect.addActionListener(e -> {
            int selected = slots.getSelectedRow();
            int row = selected < 0 ? -1 : slots.convertRowIndexToModel(selected);
            if (row < 0 || !"REVIEW".equals(managed.getValueAt(row, 2))
                    || ((Number) managed.getValueAt(row, 4)).intValue() <= 0) {
                JOptionPane.showMessageDialog(frame, "Select a purchased REVIEW trade. "
                        + "Use Transactions for zero-fill recovery.");
                return;
            }
            String id = managed.getValueAt(row, 14).toString();
            tabs.setSelectedComponent(transactions);
            archiveStatus.setText("Inspecting journal and live bank stock");
            enqueue(new ArchiveRequest(id, 0));
        });
        live.add(inspect, BorderLayout.SOUTH);
        tabs.addTab("Managed slots", live);
        effective = readOnly("Setting", "Effective value", "Reason / source");
        JTable settings = new JTable(effective);
        settings.setRowHeight(24);
        settings.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        settings.getColumnModel().getColumn(0).setPreferredWidth(180);
        settings.getColumnModel().getColumn(1).setPreferredWidth(280);
        settings.getColumnModel().getColumn(2).setPreferredWidth(850);
        TableRowSorter<DefaultTableModel> decisionSorter = new TableRowSorter<>(effective);
        decisionSorter.setComparator(
                1, (java.util.Comparator<String>) ProfitDashboard::compareDecision);
        decisionSorter.setSortsOnUpdates(true);
        settings.setRowSorter(decisionSorter);
        tabs.addTab("Decisions", new JScrollPane(settings));
        profits = new ProfitDashboard();
        JPanel results = new JPanel(new BorderLayout());
        JPanel summary = new JPanel(new BorderLayout());
        summary.add(profits.balances, BorderLayout.NORTH);
        JScrollPane turnover = new JScrollPane(dashboard);
        turnover.setBorder(BorderFactory.createTitledBorder("Completed flips • cumulative purchases and sale proceeds"));
        summary.add(turnover);
        results.add(summary, BorderLayout.NORTH);
        results.add(profits.charts);
        tabs.insertTab("Performance", null, results, null, 0);
        tabs.setSelectedIndex(0);
        tabs.addTab("Opportunities", market);
        tabs.addTab("Transactions", transactions);
        tabs.addTab("Item performance", new JScrollPane(performance));
        frame.add(tabs);
        frame.add(profits.header, BorderLayout.NORTH);
        frame.setSize(1160, 710);
        frame.setMinimumSize(new java.awt.Dimension(970, 625));
        frame.setVisible(true);
    }

    void dismiss() {
        dismissed = true;
        invalidateWindow();
    }

    void close() {
        invalidateWindow();
        dismissed = false;
    }

    private void invalidateWindow() {
        generation.incrementAndGet();
        cached = null;
        synchronized (this) { requests.clear(); confirming = false; }
        if (SwingUtilities.isEventDispatchThread()) disposeWindow();
        else SwingUtilities.invokeLater(this::disposeWindow);
    }

    private void disposeWindow() {
        if (frame != null) frame.dispose();
        frame = null;
        model = items = opportunities = periods = managed = effective = null;
        committed = archiveStatus = scanLabel = null;
        legacyIds = java.util.Collections.emptySet();
        profits = null;
    }
}
