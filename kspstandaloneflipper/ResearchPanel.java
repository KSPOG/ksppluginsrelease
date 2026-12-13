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
        Request(Action action, int[] items, int cash, int limit, Concentration caps) {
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
    final JTextArea executionText = new JTextArea("Waiting for the account journal");
    final JTextArea riskText = new JTextArea("Waiting for market observations");
    private long nextRisk;
    private RiskModel lastRisk;
    private int lastSwitches = -1;
    private SlotBook lastBook;

    final JTextField limit = new JTextField(9), perItem = new JTextField(3), perGroup = new JTextField(3);
    final JLabel saved = new JLabel("Reading account limits");
    private String lastSettings;

    void publishSettings(int gp, Concentration caps, String status) {
        String summary = status + (caps == null ? " • caps unavailable"
                : " • saved item " + caps.item + "% / category " + caps.group + "%");
        if (summary.equals(lastSettings)) return;
        boolean initial = lastSettings == null;
        lastSettings = summary;
        SwingUtilities.invokeLater(() -> {
            if (closed) return;
            saved.setText(summary);
            saved.setToolTipText(summary);
            if (!initial) return;
            if (gp >= 0 && limit.getText().isEmpty()) limit.setText(Integer.toString(gp));
            if (caps != null) {
                if (perItem.getText().isEmpty()) perItem.setText(Integer.toString(caps.item));
                if (perGroup.getText().isEmpty()) perGroup.setText(Integer.toString(caps.group));
            }
        });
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
        JPanel controls = new JPanel(new GridLayout(0, 1));
        JPanel top = new JPanel(), risk = new JPanel();
        JTextField item = new JTextField("558", 15), cash = new JTextField("100000", 9);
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
        controls.add(risk);
        controls.add(saved);
        controls.add(state);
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
        views.addTab("Risk", new JScrollPane(riskText));
        views.setSelectedComponent(paper);
        add(views);
        for (JButton button : List.of(refresh, start, resume, stop, apply, caps)) button.addActionListener(e -> {
            try {
                Action a = button == refresh ? Action.UPDATE : button == start ? Action.START
                        : button == resume ? Action.RESUME : button == caps ? Action.CAPS
                        : button == stop ? Action.STOP : Action.LIMIT;
                boolean useItem = a == Action.START || a == Action.UPDATE;
                int gp = useItem ? Integer.parseInt(cash.getText().trim()) : 1;
                int cap = a == Action.LIMIT ? Integer.parseInt(limit.getText().trim()) : 0;
                int[] ids = useItem ? parse(item.getText(), gp) : new int[0];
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
                if (!closed && pending.compareAndSet(null, new Request(a, ids, gp, cap, settings))) {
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
