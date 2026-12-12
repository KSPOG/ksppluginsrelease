package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.awt.*;
import java.nio.file.Files;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.*;

/** UI requests are consumed only on the owning script thread. */
final class ResearchPanel extends JPanel {
    private static final long serialVersionUID = 1L;
    enum Action { UPDATE, START, STOP, LIMIT }
    static final class Request {
        final Action action;
        final int item, cash, limit;
        Request(Action action, int item, int cash, int limit) {
            this.action = action;
            this.item = item;
            this.cash = cash;
            this.limit = limit;
        }
    }
    final AtomicReference<Request> pending = new AtomicReference<>();
    private final JTextArea text = new JTextArea("Enter an item ID and refresh to inspect the account and compare virtual strategies.");
    final Charts charts = new Charts();
    final JLabel state = new JLabel("Waiting for account");
    private final JButton refresh = new JButton("Refresh report");
    private final JButton export = new JButton("Export report");
    private SwingWorker<Research.Report, Void> worker;
    private boolean closed;

    ResearchPanel() {
        super(new BorderLayout());
        JPanel controls = new JPanel(new GridLayout(0, 1));
        JPanel top = new JPanel(), risk = new JPanel();
        JTextField item = new JTextField("558", 6), cash = new JTextField("100000", 9);
        JTextField limit = new JTextField(9);
        JButton start = new JButton("Start paper"), stop = new JButton("Stop paper");
        JButton apply = new JButton("Apply daily limit");
        top.add(new JLabel("Item ID"));
        top.add(item);
        top.add(new JLabel("Virtual GP"));
        top.add(cash);
        for (JButton b : List.of(refresh, start, stop, export)) top.add(b);
        risk.add(new JLabel("Realized UTC loss limit GP (0 disables)"));
        risk.add(limit);
        risk.add(apply);
        risk.add(state);
        controls.add(top);
        controls.add(risk);
        add(controls, BorderLayout.NORTH);
        JTabbedPane views = new JTabbedPane();
        text.setEditable(false);
        text.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        views.addTab("Report", new JScrollPane(text));
        charts.setPreferredSize(new Dimension(900, 600));
        views.addTab("Charts", new JScrollPane(charts));
        add(views);
        for (JButton button : List.of(refresh, start, stop, apply)) button.addActionListener(e -> {
            try {
                Action a = button == refresh ? Action.UPDATE : button == start ? Action.START
                        : button == stop ? Action.STOP : Action.LIMIT;
                boolean useItem = a == Action.START || a == Action.UPDATE;
                int id = useItem ? Integer.parseInt(item.getText().trim()) : 1;
                int gp = useItem ? Integer.parseInt(cash.getText().trim()) : 1;
                int cap = a == Action.LIMIT ? Integer.parseInt(limit.getText().trim()) : 0;
                if (id <= 0 || gp <= 0 || cap < 0) throw new NumberFormatException();
                if (a == Action.LIMIT && JOptionPane.showConfirmDialog(this,
                        cap == 0 ? "Disable the account loss limit?" : "Pause new bids and funding at a daily loss of " + cap + " GP?",
                        "Account risk", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
                if (!closed && pending.compareAndSet(null, new Request(a, id, gp, cap))) {
                    state.setText("Waiting for next client sample");
                    if (a == Action.UPDATE) refresh.setEnabled(false);
                }
            } catch (NumberFormatException bad) {
                state.setText("Check the numeric inputs");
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
                    return input.build(request.item, request.cash);
                }
                protected void done() {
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
        pending.set(null);
        if (worker != null) worker.cancel(true);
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
            long min = java.util.Collections.min(values), max = java.util.Collections.max(values);
            g.drawString(title + "    min " + min + "    max " + max + "    latest "
                    + values.get(values.size()-1) + "    (" + values.size() + " observations)", 12, y);
            g.setColor(new Color(59,196,171));
            int x = 0, prev = 0;
            for (int i = 0; i < values.size(); i++) {
                int next = 14 + (int) ((long) i * (getWidth()-28) / Math.max(1, values.size()-1));
                int height = y + 56 - (int) (44.0 * (values.get(i) - min) / Math.max(1, max - min));
                if (i > 0) g.drawLine(x, prev, next, height);
                else g.fillOval(next-2, height-2, 4, 4);
                x = next;
                prev = height;
            }
        }
    }
}
