package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.awt.*;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

import javax.swing.*;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableRowSorter;

/** Builds immutable display data on the journal worker. Swing only receives copied values. */
final class ProfitDashboard {
    static Long estimate(Trade t) {
        if (t.bankUnits > 0 || t.finished() || t.recoveryHold()
                || t.phase == Trade.Phase.REVIEW
                || t.phase == Trade.Phase.BUY_INTENT
                || t.sell <= 0) return null;
        // Pending sale receipts are still estimates. Earlier collections are already in proceeds.
        int pending =
                t.phase == Trade.Phase.SELLING || t.phase == Trade.Phase.COLLECT_SELL
                        ? t.sold - t.soldBefore
                        : 0;
        int unfilled = t.phase == Trade.Phase.BUYING && t.terminal.isEmpty()
                ? t.requested - t.purchased : 0;
        int units = t.outstanding() + pending + unfilled;
        if (units <= 0) return null;
        return t.proceeds
                + (t.sell - StandaloneFlipperStrategy.tax(t.sell)) * units
                - t.cost
                - (long) unfilled * t.buy;
    }

    static final class Snapshot {
        final long[] profit, capital;
        final long estimated, archived;
        final int offers;

        Snapshot(Collection<Trade> trades) {
            this(trades, null);
        }

        // Completed records are immutable within one loaded journal. Reuse chart arrays
        // across fills and clock refreshes until another transaction settles.
        Snapshot(Collection<Trade> trades, Snapshot previous) {
            int completed = 0, count = 0;
            long sum = 0, archivedCost = 0;
            for (Trade t : trades) {
                if (t.phase == Trade.Phase.COMPLETE) {
                    completed++;
                    continue;
                }
                if (t.phase == Trade.Phase.ARCHIVED) archivedCost += t.cost;
                Long gp = estimate(t);
                if (gp != null) {
                    sum += gp;
                    count++;
                }
            }
            archived = archivedCost;
            estimated = sum;
            offers = count;
            if (previous != null && previous.profit.length == completed + 1) {
                profit = previous.profit;
                capital = previous.capital;
                return;
            }
            List<Trade> settled = new ArrayList<>(completed);
            for (Trade t : trades) if (t.phase == Trade.Phase.COMPLETE) settled.add(t);
            settled.sort(Ranking.SETTLEMENT_ORDER);
            Trade first = Ranking.firstFunded(settled);
            int start = first == null ? completed : settled.indexOf(first);
            profit = new long[completed + 1];
            capital = new long[completed - start + 1];
            if (first != null) capital[0] = first.openingCapital;
            for (int i = 0; i < completed; i++) {
                long net = settled.get(i).net();
                profit[i + 1] = profit[i] + net;
                if (i >= start) capital[i - start + 1] = capital[i - start] + net;
            }
        }
    }

    static String number(Number n, boolean signed) {
        String prefix = signed && n.doubleValue() > 0 ? "+" : "";
        return prefix + String.format(Locale.US, n instanceof Double ? "%,.2f" : "%,d", n);
    }

    private static Color ink(double value, Color background, Color normal) {
        boolean dark = background != null && background.getGreen() < 140;
        if (value > 0) return dark ? new Color(0x55D99D) : new Color(0x08754C);
        if (value < 0) return dark ? new Color(0xFF8282) : new Color(0xB22232);
        return normal;
    }

    // Decision values combine quantities with units and explanatory text.
    static int compareDecision(String a, String b) {
        int i = 0, j = 0;
        while (i < a.length() && Character.isDigit(a.charAt(i))) i++;
        while (j < b.length() && Character.isDigit(b.charAt(j))) j++;
        if (i == 0 || j == 0) {
            if (i != j) return i == 0 ? 1 : -1;
        } else {
            int order =
                    new java.math.BigInteger(a.substring(0, i))
                            .compareTo(new java.math.BigInteger(b.substring(0, j)));
            if (order != 0) return order;
        }
        return a.compareToIgnoreCase(b);
    }

    static void format(JTable table, int... signed) {
        table.setRowHeight(27);
        table.setShowVerticalLines(false);
        table.getTableHeader().setReorderingAllowed(true);
        if (table.getRowSorter() == null) table.setAutoCreateRowSorter(true);
        ((TableRowSorter<?>) table.getRowSorter()).setSortsOnUpdates(true);
        for (int i = 0; i < table.getColumnCount(); i++) {
            int index = i;
            boolean highlight = java.util.Arrays.stream(signed).anyMatch(v -> v == index);
            boolean id = "ID".equals(table.getColumnName(i));
            table.getColumnModel()
                    .getColumn(i)
                    .setCellRenderer(
                            new DefaultTableCellRenderer() {
                                private static final long serialVersionUID = 1L;

                                @Override
                                public Component getTableCellRendererComponent(
                                        JTable t,
                                        Object value,
                                        boolean selected,
                                        boolean focus,
                                        int row,
                                        int col) {
                                    super.getTableCellRendererComponent(
                                            t, value, selected, focus, row, col);
                                    setHorizontalAlignment(value instanceof Number ? RIGHT : LEFT);
                                    setForeground(
                                            selected
                                                    ? t.getSelectionForeground()
                                                    : t.getForeground());
                                    if (value instanceof Number && !id) {
                                        Number n = (Number) value;
                                        setText(number(n, highlight));
                                        if (highlight && !selected)
                                            setForeground(
                                                    ink(
                                                            n.doubleValue(),
                                                            getBackground(),
                                                            getForeground()));
                                    }
                                    setToolTipText(getText());
                                    return this;
                                }
                            });
        }
    }

    private final JLabel[] values = new JLabel[5];
    private final Chart profit = new Chart("Lifetime realized profit", "No settled flips yet");
    private final Chart sessionProfit = new Chart("Current session profit", "No settled flips this session");
    private final Chart capital =
            new Chart("Realized capital growth", "Awaiting a recorded opening balance");
    final JPanel header = new JPanel(new GridLayout(1, 5, 8, 0));
    final JPanel charts = new JPanel(new GridLayout(1, 3, 12, 0));

    final JPanel balances = new JPanel(new GridLayout(4, 3, 16, 5));
    private final JLabel inventory = balance("Inventory GP", "Coins in inventory at the latest refresh");
    private final JLabel committed = balance("Committed GP", "All open reservations, including reviews");
    private final JLabel available = balance("Available trading GP", "Remaining budget limited by inventory after reserve");
    private final JLabel managed = balance("Total managed GP", "Inventory plus exposure excluding pending bids, zero-fill reviews and isolated reviews");
    private final JLabel unresolved = balance("Unresolved GP", "Review exposure already included in committed GP");
    private final JLabel archived = balance("Archived spend GP", "Lifetime archived purchases, excluded from commitments and realized profit");

    private final JLabel utilization = balance("Utilization", "Managed exposure divided by total managed GP");
    private final JLabel sessionFlips = balance("Session flips", "Completed settlements in the current client session");
    private final JLabel lifetimeFlips = balance("Lifetime flips", "Completed settlements across all client sessions");
    private final JLabel recoveryCost = balance("Recovery cost", "Remaining parked acquisition cost; already included in managed exposure");
    private final JLabel recoveryValue = balance("Recovery net value", "Estimated proceeds after fees; unavailable unless all parked positions are valued");
    private final JLabel recoveryUnrealized = balance("Recovery unrealized P/L", "Estimated net value minus remaining acquisition cost, not realized profit");

    private JLabel balance(String name, String description) {
        JPanel cell = new JPanel(new BorderLayout(6, 0));
        JLabel value = new JLabel("—", SwingConstants.RIGHT);
        value.setFont(value.getFont().deriveFont(Font.BOLD));
        cell.add(new JLabel(name), BorderLayout.WEST);
        cell.add(value);
        cell.setToolTipText(description);
        balances.add(cell);
        return value;
    }

    private static void display(JLabel label, long gp) {
        String text = gp < 0 ? "—" : number(gp, false);
        if (!text.equals(label.getText())) {
            label.setText(text);
            label.setToolTipText(text);
        }
    }

    void balances(SlotBook book, int coins, int cash) {
        balances(book.utilization(coins), coins, book.reserved, coins < 0 ? -1 : cash,
                coins < 0 ? -1 : coins + book.managedExposure, book.unresolved);
    }

    void balances(String utilizationText, long coins, long reserved, long cash, long exposure, long unresolvedValue) {
        utilization.setText(utilizationText);
        display(inventory, coins);
        display(committed, reserved);
        display(available, cash);
        display(managed, exposure);
        display(unresolved, unresolvedValue);
    }

    ProfitDashboard() {
        balances.setBorder(BorderFactory.createEmptyBorder(9, 14, 9, 14));
        String[] labels = {
            "Session profit",
            "Realized GP/hour",
            "Lifetime profit",
            "Session win rate",
            "Est. open profit"
        };
        header.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        for (int i = 0; i < labels.length; i++) {
            JPanel tile = new JPanel(new BorderLayout(0, 5));
            tile.setBorder(
                    BorderFactory.createCompoundBorder(
                            BorderFactory.createLineBorder(
                                    java.util.Objects.requireNonNullElse(
                                            UIManager.getColor("Separator.foreground"), Color.GRAY)),
                            BorderFactory.createEmptyBorder(8, 10, 8, 10)));
            tile.add(new JLabel(labels[i]), BorderLayout.NORTH);
            JLabel value = new JLabel("—");
            values[i] = value;
            value.setFont(value.getFont().deriveFont(Font.BOLD, 19f));
            tile.add(value);
            header.add(tile);
        }
        charts.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        charts.add(sessionProfit);
        charts.add(profit);
        charts.add(capital);
        capital.setToolTipText(
                "First recorded opening capital plus realized results. Excludes later deposits and"
                    + " withdrawals.");
    }

    private void amount(int i, Long gp, String unit) {
        JLabel label = values[i];
        label.setText(gp == null ? "—" : number(gp, true) + unit);
        label.setForeground(
                ink(
                        gp == null ? 0 : gp,
                        label.getBackground(),
                        UIManager.getColor("Label.foreground")));
        label.setToolTipText(label.getText());
    }

    void presentation(PresentationSnapshot data) {
        balances(data.utilization, data.coins, data.committed, data.capital,
                data.verified && data.managedExposure >= 0 ? data.coins + data.managedExposure : -1, data.unresolved);
        amount(0, data.verified ? data.sessionNet : null, " GP");
        amount(1, data.verified && data.seconds > 0 ? data.profitPerHour : null, "");
        amount(2, data.verified ? data.lifetimeNet : null, " GP");
        values[0].setToolTipText(values[0].getText() + " - Completed session flips: " + data.count(data.sessionCount));
        values[2].setToolTipText(values[2].getText() + " - Completed lifetime flips: " + data.count(data.lifetimeCount));
        sessionFlips.setText(data.count(data.sessionCount));
        lifetimeFlips.setText(data.count(data.lifetimeCount));
        RecoverySnapshot recovery = data.recovery;
        recoveryCost.setText(RecoverySnapshot.gp(recovery.verified ? recovery.cost : null));
        recoveryValue.setText(RecoverySnapshot.gp(recovery.estimatedNetValue));
        recoveryUnrealized.setText(RecoverySnapshot.gp(recovery.unrealized));
        recoveryValue.setToolTipText("Valuation coverage: " + recovery.coverage());
        recoveryUnrealized.setForeground(ink(recovery.unrealized == null ? 0 : recovery.unrealized,
                recoveryUnrealized.getBackground(), UIManager.getColor("Label.foreground")));
    }

    void rate(History.Stats session, long seconds) {
        amount(1, seconds > 0 ? session.perHour(seconds) : null, "");
    }

    void render(Snapshot data, History.Stats session, long seconds) {
        render(data, new long[] {0, session.net}, session, seconds);
    }

    void render(Snapshot data, long[] sessionSeries, History.Stats session, long seconds) {
        renderHistory(data, sessionSeries, session);
        amount(0, session.net, " GP");
        rate(session, seconds);
        amount(2, data.profit[data.profit.length - 1], " GP");
    }

    void renderHistory(Snapshot data, long[] sessionSeries, History.Stats session) {
        sessionProfit.update(sessionSeries);
        display(archived, data.archived);
        values[3].setText(
                session.count - session.unclassified == 0
                        ? "—"
                        : String.format(
                                Locale.US,
                                "%.1f%%  (%d/%d)",
                                100.0 * session.wins / (session.count - session.unclassified),
                                session.wins,
                                session.count - session.unclassified));
        values[3].setToolTipText(session.wins + " wins, " + session.losses + " losses, " + session.breakEven + " break-even, " + session.unclassified + " unclassified. Win rate excludes unclassified settlements.");
        amount(4, data.offers == 0 ? null : data.estimated, " GP");
        values[4].setToolTipText(
                data.offers
                        + " positions at offer limits after estimated tax. Reviews and unconfirmed"
                        + " buys excluded.");
        profit.update(data.profit);
        capital.update(data.capital);
    }

    // Bound repaint work while preserving both extremes in chronological order per bin.
    static int[] chartIndices(long[] data, int bins) {
        if (bins < 1) throw new IllegalArgumentException("Positive chart width required");
        int last = data.length - 1;
        if (data.length <= 2L * bins + 2)
            return java.util.stream.IntStream.range(0, data.length).toArray();
        int[] selected = new int[bins * 2 + 2];
        int n = 1;
        for (int b = 0; b < bins; b++) {
            int from = 1 + (int) ((long) (last - 1) * b / bins);
            int to = 1 + (int) ((long) (last - 1) * (b + 1) / bins);
            int low = from, high = from;
            for (int i = from + 1; i < to; i++) {
                if (data[i] < data[low]) low = i;
                if (data[i] > data[high]) high = i;
            }
            selected[n++] = Math.min(low, high);
            if (low != high) selected[n++] = Math.max(low, high);
        }
        selected[n++] = last;
        return java.util.Arrays.copyOf(selected, n);
    }

    private static final class Chart extends JPanel {
        private static final long serialVersionUID = 1L;
        private final String title, empty;
        private long[] points = {0};
        private int[] selected = {0};
        private long min, max;

        Chart(String title, String empty) {
            this.title = title;
            this.empty = empty;
            // Some client themes only provide text defaults on labels.
            JLabel defaults = new JLabel();
            if (getFont() == null) setFont(defaults.getFont());
            if (getForeground() == null) setForeground(defaults.getForeground());
            setPreferredSize(new Dimension(440, 230));
        }

        void update(long[] data) {
            if (points == data) return;
            points = data;
            selected = chartIndices(data, 1024);
            min = max = data[0];
            for (long x : data) {
                min = Math.min(min, x);
                max = Math.max(max, x);
            }
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D p = (Graphics2D) g.create();
            try {
                p.setRenderingHint(
                        RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                p.setColor(getForeground());
                p.setFont(getFont().deriveFont(Font.BOLD, 15f));
                p.drawString(title, 12, 22);
                p.setFont(getFont());
                if (points.length < 2) {
                    p.drawString(empty, 12, 53);
                    return;
                }
                int n = points.length - 1;
                long change = points[n] - points[0];
                Color accent = ink(change, getBackground(), getForeground());
                p.setColor(accent);
                p.drawString(
                        number(points[n], points[0] == 0)
                                + " GP"
                                + (points[0] > 0
                                        ? String.format(
                                                Locale.US,
                                                "   (%+.2f%%)",
                                                100.0 * change / points[0])
                                        : ""),
                        12,
                        44);
                int left =
                        12
                                + Math.max(
                                        p.getFontMetrics().stringWidth(number(max, false)),
                                        p.getFontMetrics().stringWidth(number(min, false)));
                int width = getWidth() - left - 16, height = getHeight() - 93;
                if (width < 20 || height < 20) return;
                p.setColor(getForeground());
                p.drawString(number(max, false), 6, 67);
                if (min != max) p.drawString(number(min, false), 6, 67 + height);
                p.drawString("Start", left, getHeight() - 9);
                String end = number(n, false) + (n == 1 ? " settlement" : " settlements");
                p.drawString(
                        end, left + width - p.getFontMetrics().stringWidth(end), getHeight() - 9);
                int y0 = y(points[0], height);
                p.setColor(new Color(getForeground().getRGB() & 0xffffff | 0x44000000, true));
                p.drawLine(left, y0, left + width, y0);
                p.setColor(accent);
                p.setStroke(new BasicStroke(2f));
                int x = left, y = y0;
                for (int j = 1; j < selected.length; j++) {
                    int i = selected[j];
                    int next = left + (int) ((long) i * width / n), v = y(points[i], height);
                    p.setColor(
                            ink(
                                    Long.compare(points[i], points[selected[j - 1]]),
                                    getBackground(),
                                    getForeground()));
                    p.drawLine(x, y, next, v);
                    x = next;
                    y = v;
                }
                p.setColor(accent);
                p.fillOval(x - 4, y - 4, 8, 8);
            } finally {
                p.dispose();
            }
        }

        private int y(long point, int height) {
            return 62
                    + (max == min
                            ? height / 2
                            : (int)
                                    Math.round(
                                            height
                                                    * ((double) max - point)
                                                    / ((double) max - min)));
        }
    }
}
