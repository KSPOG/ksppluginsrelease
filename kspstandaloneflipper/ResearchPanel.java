package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.awt.*;
import java.nio.file.Files;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.*;

/** UI requests are consumed only on the owning script thread. */
final class ResearchPanel extends JPanel {
    private static final long serialVersionUID = 1L;
    enum Action { UPDATE, START, RESUME, STOP, LIMIT, CAPS }
    static final class Request {
        final Action action;
        final int[] items;
        final int cash, limit;
        final Concentration caps;
        final boolean followsInventory;
        Request(Action action, int[] items, int cash, int limit, Concentration caps, boolean followsInventory) {
            this.followsInventory = followsInventory;
            this.caps = caps;
            this.action = action;
            this.items = items;
            this.cash = cash;
            this.limit = limit;
        }
    }
    final AtomicReference<Request> pending = new AtomicReference<>();
    private final JTextArea text = new JTextArea("Enter up to eight comma-separated item IDs and refresh to inspect the account and compare virtual strategies.");
    final DiscoveryPanel discovery, paper;
    final StrategyPanel strategies = new StrategyPanel();
    final Charts charts = new Charts();
    final JLabel state = new JLabel("Automatic paper follows configuration. Start, Resume and Stop control only the manual experiment.");
    private final JButton refresh = new JButton("Refresh report");
    private final JButton export = new JButton("Export report");
    private SwingWorker<Research.Report, Void> worker;
    private boolean closed;
    private final JPanel marketIntelligenceView = new JPanel(new BorderLayout(8, 8));
    private final JPanel paperTradingView = new JPanel(new BorderLayout(8, 8));
    private final JPanel riskManagementView = new JPanel(new BorderLayout(8, 8));
    private final JLabel riskFeedback = new JLabel("Awaiting verified account settings");

    JPanel riskManagementView() { return riskManagementView; }
    private final JTextArea marketOverview = new JTextArea("Awaiting verified market observations");
    private final JTextArea paperOverview = new JTextArea("Awaiting account simulation records");

    JPanel marketIntelligenceView() { return marketIntelligenceView; }
    JPanel paperTradingView() { return paperTradingView; }

    private void initializeDedicatedViews() {
        marketOverview.setEditable(false);
        paperOverview.setEditable(false);
        marketOverview.setLineWrap(true);
        marketOverview.setWrapStyleWord(true);
        paperOverview.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        marketIntelligenceView.add(new JLabel("Market Intelligence | Observed market data and research estimates"), BorderLayout.NORTH);
        JTable observations = new JTable(marketObservations);
        observations.setRowHeight(26);
        observations.setAutoCreateRowSorter(true);
        ((javax.swing.table.TableRowSorter<?>) observations.getRowSorter()).setSortsOnUpdates(true);
        javax.swing.table.DefaultTableCellRenderer utc = new javax.swing.table.DefaultTableCellRenderer() {
            @Override protected void setValue(Object value) {
                setText(value instanceof Number ? java.time.Instant.ofEpochMilli(((Number) value).longValue()).toString() : "Unavailable");
            }
        };
        observations.getColumnModel().getColumn(8).setCellRenderer(utc);
        observations.getColumnModel().getColumn(9).setCellRenderer(utc);
        JTabbedPane marketSections = new JTabbedPane();
        marketSections.addTab("Recorded Observations", new JScrollPane(observations));
        marketSections.addTab("Feed Health", new JScrollPane(marketOverview));
        marketIntelligenceView.add(marketSections, BorderLayout.CENTER);
        marketIntelligenceView.add(new JLabel("Market observations and strategy estimates are not confirmed trade executions."), BorderLayout.SOUTH);
        paperTradingView.add(new JLabel("Paper Trading | Virtual experiments only"), BorderLayout.NORTH);
        JTable paperTable = new JTable(paperPerformance);
        paperTable.setRowHeight(26);
        paperTable.setAutoCreateRowSorter(true);
        ((javax.swing.table.TableRowSorter<?>) paperTable.getRowSorter()).setSortsOnUpdates(true);
        JTabbedPane paperSections = new JTabbedPane();
        paperSections.addTab("Strategy Performance", new JScrollPane(paperTable));
        paperSections.addTab("Experiment Details", new JScrollPane(paperOverview));
        paperTradingView.add(paperSections, BorderLayout.CENTER);
        paperTradingView.add(new JLabel("Virtual strategies are independent. Reserved bids are included in cash. No simulated results enter real accounting."), BorderLayout.SOUTH);
    }

    private String lastMarketSnapshot, lastPaperSnapshot;
    private Object[][] lastPaperRows;
    private Object[][] lastMarketRows;
    private AutoResearch.Snapshot observationSource;
    private Object[][] cachedObservationRows;

    synchronized Object[][] marketObservationRows(AutoResearch.Snapshot snapshot) {
        if (cachedObservationRows == null || observationSource != snapshot) {
            cachedObservationRows = snapshot == null ? new Object[0][] : snapshot.observationRows();
            observationSource = snapshot;
        }
        return cachedObservationRows;
    }
    private final javax.swing.table.DefaultTableModel marketObservations = new javax.swing.table.DefaultTableModel(new Object[] {"Item ID", "Item", "Membership", "Samples", "Mean after-tax spread GP", "Mean flow/h", "Positive spread %", "Return volatility %", "First observation", "Last observation"}, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
        @Override public Class<?> getColumnClass(int column) {
            if (column == 0) return Integer.class;
            if (column == 1 || column == 2) return String.class;
            if (column >= 4 && column <= 7) return Double.class;
            return Long.class;
        }
    };
    private final javax.swing.table.DefaultTableModel paperPerformance = new javax.swing.table.DefaultTableModel(new Object[] {"Strategy", "Initial virtual GP", "Cash GP", "Reserved GP", "Held cost GP", "Virtual net GP", "Fees GP", "Completed", "Wins", "Win rate %", "ROI %", "Max drawdown GP"}, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
        @Override public Class<?> getColumnClass(int column) {
            return column == 0 ? String.class : column == 9 || column == 10 ? Double.class : Long.class;
        }
    };

    synchronized void publishDedicatedViews(String marketSnapshot, String paperSnapshot, Object[][] paperRows, Object[][] marketRows) {
        if (java.util.Objects.equals(lastMarketSnapshot, marketSnapshot)
                && java.util.Objects.equals(lastPaperSnapshot, paperSnapshot)
                && java.util.Arrays.deepEquals(lastPaperRows, paperRows)
                && java.util.Arrays.deepEquals(lastMarketRows, marketRows)) return;
        lastMarketSnapshot = marketSnapshot;
        lastPaperSnapshot = paperSnapshot;
        lastPaperRows = paperRows;
        lastMarketRows = marketRows;
        SwingUtilities.invokeLater(() -> {
            if (closed) return;
            replaceReport(marketOverview, marketSnapshot == null ? "Market observations unavailable" : marketSnapshot);
            replaceReport(paperOverview, paperSnapshot == null ? "Simulation records unavailable" : paperSnapshot);
            History.refreshRows(paperPerformance, paperRows == null ? new Object[0][] : paperRows);
            History.refreshRows(marketObservations, marketRows == null ? new Object[0][] : marketRows);
        });
    }
    final JTextArea executionText = new JTextArea("Waiting for the account journal");
    final JTextArea riskText = new JTextArea("Waiting for market observations");
    private long nextRisk;
    private RiskModel lastRisk;
    private int lastSwitches = -1;
    private SlotBook lastBook;

    final JTextField item = new JTextField("558", 15), cash = new JTextField(10);
    private ResearchSettings settings;
    private volatile ResearchSettings attached;
    private boolean itemEdited, cashEdited;
    private boolean initialized;
    private int appliedLimit = -1;
    private Concentration appliedCaps;

    void bind(ResearchSettings account) {
        if (account == null || attached != null) return;
        attached = account;
        SwingUtilities.invokeLater(() -> {
            if (closed || attached != account) return;
            settings = account;
            ResearchSettings.Inputs inputs = account.inputs();
            updating = true;
            try {
                if (!itemEdited) item.setText(inputs.ids);
                if (!cashEdited && inputs.manualGp > 0) {
                    override = true;
                    cash.setText(Integer.toString(inputs.manualGp));
                    cash.setToolTipText("Manual amount. Press Escape to follow inventory GP again.");
                }
            } finally {
                updating = false;
            }
            if (account.invalid()) state.setText("Saved research inputs unavailable. Check IDs and Virtual GP.");
        });
    }

    private void remember() {
        if (closed || settings == null || (!itemEdited && !cashEdited)) return;
        try {
            int gp = override ? Integer.parseInt(cash.getText().trim()) : 0;
            if (override && gp <= 0) return;
            int[] ids = parse(item.getText(), gp == 0 ? Integer.MAX_VALUE : gp);
            settings.remember(new ResearchSettings.Inputs(ids, gp)).exceptionally(error -> {
                status("Could not save research inputs. Reopen after checking the account files.");
                return null;
            });
            itemEdited = cashEdited = false;
        } catch (IllegalArgumentException incomplete) {
            // Keep the draft in the editor. Partial or invalid input never replaces a saved selection.
        }
    }

    private void track(JTextField field, Runnable changed) {
        field.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            private void edit() { if (!updating) changed.run(); }
            public void insertUpdate(javax.swing.event.DocumentEvent e) { edit(); }
            public void removeUpdate(javax.swing.event.DocumentEvent e) { edit(); }
            public void changedUpdate(javax.swing.event.DocumentEvent e) { edit(); }
        });
    }
    private boolean override, updating;
    private int displayedCoins = -1;
    private volatile int published = -1;

    void publishInventory(long coins) {
        int value = coins >= 0 && coins <= Integer.MAX_VALUE ? (int) coins : -1;
        if (published == value) return;
        published = value;
        SwingUtilities.invokeLater(() -> {
            if (closed) return;
            displayedCoins = published;
            if (!override) followInventory();
        });
    }

    private void followInventory() {
        updating = true;
        try {
            override = false;
            cash.setText(displayedCoins < 0 ? "" : Integer.toString(displayedCoins));
            cash.setToolTipText("Tracks inventory GP. Type a custom amount or press Escape to follow inventory.");
        } finally {
            updating = false;
        }
    }

    private void configureCash() {
        followInventory();
        track(cash, () -> {
            override = cashEdited = true;
            cash.setToolTipText("Manual amount. Press Escape to follow inventory GP again.");
        });
        track(item, () -> itemEdited = true);
        for (JTextField field : List.of(item, cash)) {
            field.addActionListener(event -> remember());
            field.addFocusListener(new java.awt.event.FocusAdapter() {
                @Override public void focusLost(java.awt.event.FocusEvent event) { remember(); }
            });
        }
        cash.getInputMap().put(KeyStroke.getKeyStroke("ESCAPE"), "inventory");
        cash.getActionMap().put("inventory", new AbstractAction() {
            public void actionPerformed(java.awt.event.ActionEvent event) {
                followInventory();
                cashEdited = true;
                remember();
            }
        });
    }

    final JTextField limit = new JTextField(9), perItem = new JTextField(3), perGroup = new JTextField(3);
    final JLabel saved = new JLabel("Reading account limits");
    private final java.util.Set<JTextField> dirty = new java.util.HashSet<>();
    private String lastSettings;

    private void restoreField(JTextField field, int value) {
        String text = value < 0 ? "" : Integer.toString(value);
        if (dirty.contains(field) && !field.getText().equals(text)) return;
        dirty.remove(field);
        if (!field.getText().equals(text)) field.setText(text);
    }

    void publishSettings(int gp, Concentration caps, String status) {
        String summary = status + (caps == null ? " • caps unavailable"
                : " • saved item " + caps.item + "% / category " + caps.group + "%");
        String key = gp + "|" + summary;
        if (key.equals(lastSettings)) return;
        lastSettings = key;
        SwingUtilities.invokeLater(() -> {
            if (closed) return;
            initialized = true;
            appliedLimit = gp;
            appliedCaps = caps;
            saved.setText(summary);
            saved.setToolTipText(summary);
            updating = true;
            try {
                restoreField(limit, gp);
                restoreField(perItem, caps == null ? -1 : caps.item);
                restoreField(perGroup, caps == null ? -1 : caps.group);
            } finally {
                updating = false;
            }
        });
    }

    void confirmRisk(Request request) {
        if (closed) return;
        if (settings == null || !initialized) {
            state.setText("Waiting for verified account settings. Try again after login.");
        } else if (settings.submit(request, appliedLimit, appliedCaps)) {
            state.setText("Saving account limits. New entries paused until verified.");
        } else state.setText("Previous account settings are still being verified.");
    }

    private static void replaceReport(JTextArea area, String snapshot) {
        JViewport view = area.getParent() instanceof JViewport ? (JViewport) area.getParent() : null;
        Point position = view == null ? null : view.getViewPosition();
        int caret = area.getCaretPosition();
        area.setText(snapshot);
        area.setCaretPosition(Math.min(caret, snapshot.length()));
        if (view != null) view.setViewPosition(position);
    }

    void publishRisk(AdaptivePolicy policy, SlotBook book, long now) {
        if (lastRisk == policy.observedRisk && lastSwitches == policy.intelligence.mask
                && book == lastBook && now < nextRisk) return;
        lastSwitches = policy.intelligence.mask;
        nextRisk = now + 5000;
        lastRisk = policy.observedRisk;
        lastBook = book;
        String snapshot = policy.protection.report(policy, book);
        SwingUtilities.invokeLater(() -> {
            if (closed || snapshot.equals(riskText.getText())) return;
            replaceReport(riskText, snapshot);
        });
    }

    private ExecutionModel displayed;
    private long nextExecution;
    private String currentOffers;

    void publishExecution(ExecutionModel model, long now, String offers) {
        if (model == displayed && now < nextExecution && offers.equals(currentOffers)) return;
        currentOffers = offers;
        displayed = model;
        nextExecution = now + 60000;
        String snapshot = offers + model.report(now);
        SwingUtilities.invokeLater(() -> {
            if (closed || snapshot.equals(executionText.getText())) return;
            replaceReport(executionText, snapshot);
        });
    }

    static int[] parse(String value, int gp) {
        int[] ids = java.util.Arrays.stream(value.split(",", -1)).map(String::trim)
                .mapToInt(Integer::parseInt).toArray();
        PaperPortfolio.validate(ids, gp);
        return ids;
    }

    ResearchPanel() {
        super(new BorderLayout());
        initializeDedicatedViews();
        JPanel controls = new JPanel(new GridLayout(0, 1));
        JPanel top = new JPanel(), risk = new JPanel();
        for (JTextField field : List.of(limit, perItem, perGroup))
            track(field, () -> dirty.add(field));
        configureCash();
        JButton start = new JButton("Start paper"), stop = new JButton("Stop paper");
        JButton resume = new JButton("Resume paper"), caps = new JButton("Apply caps");
        JButton apply = new JButton("Apply daily limit");
        top.add(new JLabel("Item IDs"));
        top.add(item);
        top.add(new JLabel("Virtual GP"));
        top.add(cash);
        for (JButton b : List.of(refresh, start, resume, stop, export)) top.add(b);
        risk.add(new JLabel("Realized UTC loss limit GP (0 disables)"));
        risk.add(limit);
        risk.add(apply);
        risk.add(new JLabel("Item %"));
        risk.add(perItem);
        risk.add(new JLabel("Category %"));
        risk.add(perGroup);
        risk.add(caps);
        controls.add(top);
        JPanel riskHeader = new JPanel(new BorderLayout(4, 4));
        riskHeader.add(risk, BorderLayout.NORTH);
        riskHeader.add(saved, BorderLayout.SOUTH);
        riskManagementView.add(riskHeader, BorderLayout.NORTH);
        riskHeader.add(riskFeedback, BorderLayout.CENTER);
        controls.add(state);
        state.addPropertyChangeListener("text", event -> riskFeedback.setText(state.getText()));
        add(controls, BorderLayout.NORTH);
        JTabbedPane views = new JTabbedPane();
        text.setEditable(false);
        text.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        views.addTab("Report", new JScrollPane(text));
        charts.setPreferredSize(new Dimension(900, 600));
        views.addTab("Charts", new JScrollPane(charts));
        discovery = new DiscoveryPanel(item);
        paper = new DiscoveryPanel(item);
        paper.table.moveColumn(14, 4);
        views.addTab("Auto paper", paper);
        views.addTab("Automatic research", discovery);
        views.addTab("Strategy evaluation", strategies);
        executionText.setEditable(false);
        views.addTab("Execution", new JScrollPane(executionText));
        riskText.setEditable(false);
        riskManagementView.add(new JScrollPane(riskText), BorderLayout.CENTER);
        riskManagementView.add(new JLabel("Account risk limits require confirmation and verified persistence."), BorderLayout.SOUTH);
        views.setSelectedComponent(paper);
        add(views);
        for (JButton button : List.of(refresh, start, resume, stop, apply, caps)) button.addActionListener(e -> {
            try {
                Action a = button == refresh ? Action.UPDATE : button == start ? Action.START
                        : button == resume ? Action.RESUME : button == caps ? Action.CAPS
                        : button == stop ? Action.STOP : Action.LIMIT;
                boolean useItem = a == Action.START || a == Action.UPDATE;
                if (useItem && !override && (displayedCoins < 0 || displayedCoins != published)) {
                    state.setText("Waiting for inventory GP. You can enter a manual amount.");
                    return;
                }
                int gp = useItem ? Integer.parseInt(cash.getText().trim()) : 1;
                int cap = a == Action.LIMIT ? Integer.parseInt(limit.getText().trim()) : 0;
                int[] ids = useItem ? parse(item.getText(), gp) : new int[0];
                int beforeLimit = appliedLimit;
                Concentration beforeCaps = appliedCaps;
                Concentration settings = null;
                if (cap < 0) throw new NumberFormatException();
                if (a == Action.CAPS) {
                    settings = new Concentration(Integer.parseInt(perItem.getText().trim()),
                            Integer.parseInt(perGroup.getText().trim()));
                    if (JOptionPane.showConfirmDialog(this, "Apply to real new bids? " + settings,
                            "Concentration", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
                }
                if (a == Action.LIMIT && JOptionPane.showConfirmDialog(this,
                        cap == 0 ? "Disable the account loss limit?" : "Pause new bids and funding at a daily loss of " + cap + " GP?",
                        "Account risk", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
                Request request = new Request(a, ids, gp, cap, settings, !override);
                if (a == Action.LIMIT || a == Action.CAPS) {
                    if (beforeLimit != appliedLimit || beforeCaps != appliedCaps) {
                        state.setText("Account settings changed. Check saved limits and confirm again.");
                        return;
                    }
                    confirmRisk(request);
                    return;
                }
                if (useItem) remember();
                if (!closed && pending.compareAndSet(null, request)) {
                    state.setText("Waiting for next client sample");
                    if (a == Action.UPDATE) {
                        views.setSelectedIndex(0);
                        refresh.setEnabled(false);
                    }
                } else if (!closed) state.setText("Previous action pending. Retry after the next sample.");
            } catch (IllegalArgumentException bad) {
                state.setText(bad instanceof NumberFormatException ? "Check numeric inputs" : bad.getMessage());
            }
        });
        export.setEnabled(false);
        export.addActionListener(e -> {
            JFileChooser chooser = new JFileChooser();
            chooser.setSelectedFile(new java.io.File("flipper-report.txt"));
            if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION || closed) return;
            try {
                Files.writeString(chooser.getSelectedFile().toPath(), text.getText(),
                        java.nio.file.StandardOpenOption.CREATE_NEW);
                state.setText("Saved report");
            } catch (java.io.IOException ex) {
                state.setText("Choose a new writable filename");
            }
        });
    }

    void status(String message) {
        SwingUtilities.invokeLater(() -> { if (!closed) state.setText(message); });
    }

    void update(Research.Input input, Request request) {
        SwingUtilities.invokeLater(() -> {
            if (closed) return;
            state.setText("Reading hourly observations");
            worker = new SwingWorker<Research.Report, Void>() {
                protected Research.Report doInBackground() throws Exception {
                    return input.build(request.items, request.cash);
                }
                protected void done() {
                    if (worker != this) return;
                    worker = null;
                    if (closed || isCancelled()) return;
                    refresh.setEnabled(true);
                    try {
                        Research.Report report = get();
                        text.setText(report.text.toString());
                        text.setCaretPosition(0);
                        charts.report = report;
                        charts.repaint();
                        export.setEnabled(true);
                        state.setText("Snapshot ready");
                    } catch (Exception ex) {
                        state.setText("Refresh failed. Previous snapshot retained.");
                    }
                }
            };
            worker.execute();
        });
    }

    void close() {
        remember();
        closed = true;
        discovery.close();
        paper.close();
        strategies.close();
        pending.set(null);
        if (worker != null) worker.cancel(true);
        worker = null;
        charts.report = null;
    }

    static final class Charts extends JPanel {
        private static final long serialVersionUID = 1L;
        Research.Report report;
        @Override protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            g.setColor(getForeground());
            if (report == null) { g.drawString("Refresh report first", 15, 25); return; }
            g.drawString("Realized GP by weekday and hour (UTC)     Green gains / red losses / gray break-even / blank no trades", 15, 20);
            int w = (getWidth() - 70) / 24;
            long scale = 1;
            for (long[] day : report.heat) for (long n : day) scale = Math.max(scale, Math.abs(n));
            for (int h = 0; h < 24; h++) {
                int x = 55 + h * w;
                g.setColor(getForeground());
                g.drawString(Integer.toString(h), x, 40);
                for (int d = 0; d < 7; d++) {
                    int y = 47 + 20 * d;
                    g.setColor(getForeground());
                    if (h == 0) g.drawString("MonTueWedThuFriSatSun".substring(3*d, 3*d+3), 10, y+14);
                    if (report.observations[d][h] == 0) continue;
                    long v = report.heat[d][h];
                    int c = 100 + (int) (150.0 * Math.abs(v) / scale);
                    g.setColor(v == 0 ? Color.GRAY : v > 0 ? new Color(32,c,95) : new Color(c,55,55));
                    g.fillRect(x, y, w-2, 18);
                }
            }
            line(g, "Realized drawdown GP", report.drops, 210);
            line(g, "Actual minus forecast GP", report.errors, 290);
            line(g, "Capital utilization %", report.utilization, 370);
            line(g, "Managed GP", report.managed, 450);
            line(g, "Verified bank GP", report.bank, 530);
        }

        private void line(Graphics g, String title, List<Long> values, int y) {
            g.setColor(getForeground());
            if (values.isEmpty()) { g.drawString(title + "   No observations", 12, y); return; }
            var series = report.chart(values);
            long min = series.min, max = series.max;
            g.drawString(title + "    min " + min + "    max " + max + "    latest "
                    + values.get(values.size()-1) + "    (" + values.size() + " observations)", 12, y);
            g.setColor(new Color(59,196,171));
            int x = 0, prev = 0;
            for (int i : series.indices) {
                int next = 14 + (int) ((long) i * (getWidth()-28) / Math.max(1, values.size()-1));
                int height = y + 56 - (int) (44.0 * (series.points[i] - min) / Math.max(1, max - min));
                if (i > 0) g.drawLine(x, prev, next, height);
                else g.fillOval(next-2, height-2, 4, 4);
                x = next;
                prev = height;
            }
        }
    }
}
