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
        "Gross if known", "Updated UTC", "Market", "Forecast GP", "Forecast minutes",
        "Buy seconds", "Sell seconds", "Recovered", "Bank units", "Realized minus forecast GP"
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

    volatile ResearchPanel research;
    private volatile boolean dismissed;
    private long snapshotGeneration = -1;
    private volatile ProfitDashboard.Snapshot cached;
    private JFrame frame;
    private DefaultTableModel model;
    private JLabel scanLabel;
    private ProfitDashboard profits;
    private SystemHealthPanel systemHealth;
    private ActivityView activityView;

    static final class ActivityView extends JPanel {
        private static final int MAX_EVENTS = 500;
        private final DefaultTableModel events = readOnly("Observed UTC", "Category", "Message");
        private final JTable table = new JTable(events);
        private final java.util.Map<String, String> previous = new java.util.HashMap<>();
        private final TableRowSorter<DefaultTableModel> sorter = new TableRowSorter<>(events);
        private boolean verified;

        ActivityView() {
            super(new BorderLayout(8, 8));
            JComboBox<String> filter = new JComboBox<>(new String[]{"All", "Status", "Blocker", "Market", "Journal", "Recovery"});
            JPanel header = new JPanel(new BorderLayout(8, 8));
            header.add(new JLabel("Recent observed activity | Current account"), BorderLayout.CENTER);
            header.add(filter, BorderLayout.EAST);
            add(header, BorderLayout.NORTH);
            table.setRowHeight(26);
            table.setRowSorter(sorter);
            filter.addActionListener(e -> {
                String category = String.valueOf(filter.getSelectedItem());
                sorter.setRowFilter("All".equals(category) ? null : RowFilter.regexFilter("^" + java.util.regex.Pattern.quote(category) + "$", 1));
            });
            add(new JScrollPane(table), BorderLayout.CENTER);
            add(new JLabel("Last 500 observed state changes. Not a complete or persistent client log."), BorderLayout.SOUTH);
        }

        void render(PresentationSnapshot snapshot) {
            if (snapshot == null || !snapshot.verified) {
                events.setRowCount(0);
                previous.clear();
                verified = false;
                return;
            }
            verified = true;
            String now = Instant.now().toString();
            record(now, "Status", snapshot.status);
            record(now, "Blocker", snapshot.blocker);
            record(now, "Market", snapshot.marketStatus);
            record(now, "Journal", snapshot.journalStatus);
            record(now, "Recovery", snapshot.recoveryStatus);
        }

        private void record(String now, String category, String message) {
            if (!verified || message == null || java.util.Objects.equals(previous.put(category, message), message)) return;
            events.insertRow(0, new Object[]{now, category, message});
            if (events.getRowCount() > MAX_EVENTS) events.removeRow(MAX_EVENTS);
        }
    }
    private RecoveryPanel recoveryPanel;
    private RecoveryPanel.JournalView recoveryJournal;
    private PerformanceView performanceView;
    private PortfolioView portfolioView;

    static final class PortfolioView extends JPanel {
        private final DefaultTableModel balances = readOnly("Capital metric", "Value", "Interpretation");
        private final DefaultTableModel exposure = new DefaultTableModel(new Object[] {"Item", "ID", "State", "Outstanding units", "Reserved GP", "Risk GP", "Remaining cost GP", "Risk share %", "Unresolved"}, 0) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
            @Override public Class<?> getColumnClass(int column) {
                switch (column) {
                    case 1: case 3: return Integer.class;
                    case 4: case 5: case 6: return Long.class;
                    case 7: return Double.class;
                    case 8: return Boolean.class;
                    default: return String.class;
                }
            }
        };
        private final JLabel exposureStatus = new JLabel("Awaiting verified exposure records");

        static Object[][] exposureRows(PresentationSnapshot s) {
            return s.exposure.stream().map(p -> new Object[] {p.name, p.item, p.state, p.quantity, p.reserved, p.risk, p.remainingCost, p.concentration, p.unresolved}).toArray(Object[][]::new);
        }

        private JPanel exposurePanel() {
            JPanel panel = new JPanel(new BorderLayout(4, 4));
            JTable table = new JTable(exposure);
            table.setRowHeight(26);
            table.setAutoCreateRowSorter(true);
            ((TableRowSorter<?>) table.getRowSorter()).setSortsOnUpdates(true);
            table.getColumnModel().getColumn(0).setPreferredWidth(180);
            panel.add(exposureStatus, BorderLayout.NORTH);
            panel.add(new JScrollPane(table), BorderLayout.CENTER);
            panel.add(new JLabel("Concentration uses recorded risk exposure, not market value. Review positions may be unresolved."), BorderLayout.SOUTH);
            return panel;
        }
        private final JLabel status = new JLabel("Awaiting verified account data");
        private final JProgressBar allocation = new JProgressBar(0, 1000);

        PortfolioView() {
            super(new BorderLayout(8, 8));
            JPanel header = new JPanel(new BorderLayout(4, 4));
            header.add(status, BorderLayout.NORTH);
            allocation.setStringPainted(true);
            allocation.setString("Allocation unavailable");
            header.add(allocation, BorderLayout.CENTER);
            add(header, BorderLayout.NORTH);
            JTable table = new JTable(balances);
            table.setRowHeight(26);
            table.getColumnModel().getColumn(0).setPreferredWidth(230);
            table.getColumnModel().getColumn(1).setPreferredWidth(160);
            table.getColumnModel().getColumn(2).setPreferredWidth(480);
            add(new JScrollPane(table), BorderLayout.CENTER);
            JTabbedPane sections = new JTabbedPane();
            JScrollPane balanceScroll = (JScrollPane) ((BorderLayout) getLayout()).getLayoutComponent(BorderLayout.CENTER);
            remove(balanceScroll);
            sections.addTab("Capital Allocation", balanceScroll);
            sections.addTab("Item Concentration", exposurePanel());
            add(sections, BorderLayout.CENTER);
            add(new JLabel("Reserved, unresolved and recovery exposure overlap. Do not sum these measures."), BorderLayout.SOUTH);
        }

        static Object[][] rows(PresentationSnapshot s) {
            return new Object[][] {
                {"Inventory coins", gp(s, s.coins), "Observed liquid inventory balance"},
                {"Available trading capital", gp(s, s.capital), "Spendable under existing budget and reserve limits"},
                {"Committed / reserved GP", gp(s, s.committed), "Journal commitment; overlaps managed exposure"},
                {"Managed exposure", gp(s, s.managedExposure), "Existing managed accounting basis"},
                {"Managed capital at accounting basis", RecoverySnapshot.gp(s.managedCapital()), "Inventory coins plus managed exposure; excludes unrelated assets"},
                {"Cash allocation", percent(s.cashAllocation()), "Share of managed accounting capital"},
                {"Managed exposure allocation", percent(s.managedAllocation()), "Complement of cash allocation"},
                {"Unresolved exposure", gp(s, s.unresolved), "Overlapping review exposure; not additive"},
                {"Parked recovery cost", s.recovery.verified ? RecoverySnapshot.gp(s.recovery.cost) : PresentationSnapshot.UNAVAILABLE, "Outstanding recorded acquisition basis"},
                {"Estimated recovery net value", RecoverySnapshot.gp(s.recovery.estimatedNetValue), "Fresh covered quotes after estimated fees"},
                {"Recovery unrealized P&L", RecoverySnapshot.gp(s.recovery.unrealized), "Estimated recovery value less remaining cost"},
                {"Recovery valuation coverage", s.recovery.coverage(), "Valued positions / parked positions"},
                {"Recovery-adjusted managed capital", RecoverySnapshot.gp(s.recoveryAdjustedCapital()), "Accounting capital adjusted only for parked recovery P&L"},
                {"Session realized P&L", s.gp(s.sessionNet), "Authoritative journal settlement results"},
                {"Lifetime realized P&L", s.gp(s.lifetimeNet), "Authoritative lifetime journal results"},
                {"Full portfolio market valuation", PresentationSnapshot.UNAVAILABLE, "Complete independent asset valuation not established"}
            };
        }

        private static String gp(PresentationSnapshot s, long amount) {
            return s.verified && amount >= 0 ? s.gp(amount) : PresentationSnapshot.UNAVAILABLE;
        }

        private static String percent(Double amount) {
            return amount == null ? PresentationSnapshot.UNAVAILABLE : String.format(java.util.Locale.ROOT, "%.1f%%", amount);
        }

        void render(PresentationSnapshot s) {
            refreshRows(balances, rows(s));
            refreshRows(exposure, exposureRows(s));
            if (!s.exposureVerified) {
                exposureStatus.setText("Awaiting verified exposure records");
            } else if (s.exposure.isEmpty()) {
                exposureStatus.setText("No open journal positions");
            } else {
                long totalRisk = s.exposure.stream().mapToLong(p -> p.risk).sum();
                long unresolvedCount = s.exposure.stream().filter(p -> p.unresolved).count();
                exposureStatus.setText("Recorded risk exposure: " + RecoverySnapshot.gp(totalRisk)
                        + " | Positions: " + s.exposure.size() + " | Unresolved: " + unresolvedCount);
            }
            status.setText(s.verified ? "Verified managed accounting balances" : "Awaiting verified account data");
            Double exposure = s.managedAllocation();
            allocation.setValue(exposure == null ? 0 : (int) Math.round(exposure * 10));
            allocation.setString(exposure == null ? "Allocation unavailable" : "Managed exposure " + percent(exposure) + " / Cash " + percent(s.cashAllocation()));
        }
    }

    static final class PerformanceView extends JPanel {
        static final String[] PERIODS = {"Current Session", "24 hours", "7 days", "30 days", "90 days", "Today UTC", "Week UTC", "Month UTC", "Year UTC", "Lifetime"};
        static final String[] MEMBERSHIPS = {"All", "Members", "F2P", "Unknown"};
        private final JComboBox<String> period = new JComboBox<>(PERIODS);
        private final JComboBox<String> membership = new JComboBox<>(MEMBERSHIPS);
        private final DefaultTableModel model = readOnly("Metric", "Value");
        private final DefaultTableModel completedModel = new DefaultTableModel(new Object[] {"Settled UTC", "Item", "Item ID", "Membership", "Quantity", "Cost GP", "Proceeds GP", "Net GP", "ROI %", "Duration seconds", "Evidence"}, 0) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
            @Override public Class<?> getColumnClass(int column) {
                switch (column) {
                    case 2: case 4: return Integer.class;
                    case 5: case 6: case 7: case 9: return Long.class;
                    case 8: return Double.class;
                    default: return String.class;
                }
            }
        };
        private final JLabel completedCoverage = new JLabel("Awaiting verified journal data");

        static Object[][] completedRows(Collection<Trade> trades, long since, long until, String membership, boolean currentSession) {
            return Stats.Performance.scoped(trades, since, until, membership, currentSession).stream().map(t -> {
                boolean classified = Stats.Performance.classified(t);
                return new Object[] {
                    Instant.ofEpochMilli(t.updated).toString(), t.name, t.item, marketName(t), t.sold,
                    t.cost > 0 ? t.cost : null, t.proceeds >= 0 ? t.proceeds : null,
                    classified ? t.net() : null,
                    classified ? 100.0 * t.net() / t.cost : null,
                    classified && t.created > 0 && t.updated >= t.created ? (t.updated - t.created) / 1000L : null,
                    classified ? "Classified" : "Incomplete evidence"
                };
            }).toArray(Object[][]::new);
        }

        private JPanel completedPanel() {
            JPanel panel = new JPanel(new BorderLayout(4, 4));
            JTable table = new JTable(completedModel);
            table.setRowHeight(26);
            table.setAutoCreateRowSorter(true);
            ((TableRowSorter<?>) table.getRowSorter()).setSortsOnUpdates(true);
            table.getRowSorter().toggleSortOrder(0);
            table.getRowSorter().toggleSortOrder(0);
            panel.add(completedCoverage, BorderLayout.NORTH);
            panel.add(new JScrollPane(table), BorderLayout.CENTER);
            panel.add(new JLabel("Incomplete settlement evidence is excluded from classified ROI and realized outcome calculations."), BorderLayout.SOUTH);
            return panel;
        }

        private void refreshCompletedRows() {
            if (!reportingAvailable) {
                completedModel.setRowCount(0);
                completedCoverage.setText("Awaiting verified journal data");
                return;
            }
            int selected = period.getSelectedIndex();
            long now = reportingTime;
            long[] starts = {0, now - 86400000L, now - 604800000L, now - 2592000000L,
                    now - 7776000000L, start(now, 0), start(now, 1), start(now, 2), start(now, 3), 0};
            long since = starts[selected], until = now;
            if (customSelected) {
                long[] range = utcRange(appliedFrom, appliedThrough);
                since = range[0];
                until = Math.min(now, range[1]);
            }
            String group = membership.getSelectedIndex() == 0 ? null : MEMBERSHIPS[membership.getSelectedIndex()];
            Object[][] rows = completedRows(reportingRecords, since, until, group, !customSelected && selected == 0);
            refreshRows(completedModel, rows);
            completedCoverage.setText(rows.length + " completed journal transactions | " + membership.getSelectedItem());
        }
        private final JLabel coverage = new JLabel("Awaiting verified journal data");
        private Object[][][][] snapshots;
        private final JTextField fromDate = new JTextField(10);
        private final JTextField throughDate = new JTextField(10);
        private final JButton applyRange = new JButton("Apply UTC range");
        private java.util.List<Trade> reportingRecords = java.util.List.of();
        private long reportingTime;
        private boolean reportingAvailable;
        private boolean customSelected;
        private String appliedFrom, appliedThrough;

        private JPanel rangeControls() {
            JPanel controls = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT));
            controls.add(new JLabel("From UTC"));
            controls.add(fromDate);
            controls.add(new JLabel("Through UTC"));
            controls.add(throughDate);
            controls.add(applyRange);
            fromDate.setToolTipText("YYYY-MM-DD, inclusive");
            throughDate.setToolTipText("YYYY-MM-DD, inclusive");
            applyRange.addActionListener(e -> applyCustomRange());
            return controls;
        }

        private void applyCustomRange() {
            if (!reportingAvailable) {
                coverage.setText("Awaiting verified journal data");
                return;
            }
            String from = fromDate.getText().trim();
            String through = throughDate.getText().trim();
            try {
                utcRange(from, through);
                appliedFrom = from;
                appliedThrough = through;
                customSelected = true;
                refreshCustomRange();
            } catch (java.time.DateTimeException | IllegalArgumentException | ArithmeticException ex) {
                coverage.setText("Invalid UTC range. Use YYYY-MM-DD with start on or before end.");
            }
        }

        private void refreshCustomRange() {
            if (!reportingAvailable || !customSelected) return;
            String group = membership.getSelectedIndex() == 0 ? null : MEMBERSHIPS[membership.getSelectedIndex()];
            refreshRows(model, customMetrics(reportingRecords, appliedFrom, appliedThrough, group, reportingTime));
            refreshCompletedRows();
            coverage.setText("Custom UTC range: " + appliedFrom + " through " + appliedThrough + " | " + membership.getSelectedItem());
        }

        PerformanceView() {
            super(new BorderLayout(8, 8));
            JPanel controls = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT));
            controls.add(new JLabel("Period"));
            controls.add(period);
            controls.add(new JLabel("Membership"));
            controls.add(membership);
            JPanel header = new JPanel(new BorderLayout());
            header.add(controls, BorderLayout.NORTH);
            header.add(rangeControls(), BorderLayout.CENTER);
            header.add(coverage, BorderLayout.SOUTH);
            add(header, BorderLayout.NORTH);
            JTable table = new JTable(model);
            table.setRowHeight(26);
            table.getColumnModel().getColumn(0).setPreferredWidth(260);
            table.getColumnModel().getColumn(1).setPreferredWidth(480);
            JTabbedPane sections = new JTabbedPane();
            sections.addTab("Performance Summary", new JScrollPane(table));
            sections.addTab("Completed Transactions", completedPanel());
            add(sections, BorderLayout.CENTER);
            add(new JLabel("Realized journal results only. Drawdown excludes unrealized market movements."), BorderLayout.SOUTH);
            period.addActionListener(e -> { customSelected = false; refreshSelection(); });
            membership.addActionListener(e -> refreshSelection());
        }

        static Object[][][][] build(Collection<Trade> trades, long now) {
            long[] starts = {0, now - 86400000L, now - 604800000L, now - 2592000000L,
                    now - 7776000000L, start(now, 0), start(now, 1), start(now, 2), start(now, 3), 0};
            Object[][][][] result = new Object[PERIODS.length][MEMBERSHIPS.length][][];
            for (int p = 0; p < PERIODS.length; p++) {
                for (int m = 0; m < MEMBERSHIPS.length; m++) {
                    String group = m == 0 ? null : MEMBERSHIPS[m];
                    Stats.Performance stats = new Stats.Performance(trades, starts[p], now, group, p == 0);
                    result[p][m] = metricRows(stats);
                }
            }
            return result;
        }

        static Object[][] metricRows(Stats.Performance stats) {
            return new Object[][] {
                {"Completed transactions", stats.completed},
                {"Wins", stats.wins}, {"Losses", stats.losses},
                {"Break-even", stats.breakEven}, {"Unclassified", stats.unclassified},
                {"Win rate (%)", decimal(stats.winRate)},
                {"Gross gains (GP)", stats.grossGain}, {"Gross losses (GP)", stats.grossLoss},
                {"Classified realized net (GP)", stats.grossGain - stats.grossLoss},
                {"Mean gain (GP)", decimal(stats.meanGain)}, {"Mean loss (GP)", decimal(stats.meanLoss)},
                {"Largest gain (GP)", known(stats.largestGain)}, {"Largest loss (GP)", known(stats.largestLoss)},
                {"Profit factor", stats.grossLoss == 0 && stats.grossGain > 0 ? "No classified losses" : decimal(stats.profitFactor)},
                {"Maximum realized drawdown (GP)", known(stats.maximumDrawdown)},
                {"Known fees (GP)", known(stats.knownFees)},
                {"Fee coverage", stats.feeSamples + " / " + stats.completed},
                {"Mean transaction ROI (%)", decimal(stats.meanRoi)},
                {"Cost-weighted ROI (%)", decimal(stats.weightedRoi)},
                {"Mean completed duration (seconds)", decimal(stats.meanDurationSeconds)},
                {"Duration coverage", stats.durationSamples + " / " + stats.completed},
                {"Best item by classified realized net", stats.bestItem == null ? PresentationSnapshot.UNAVAILABLE : stats.bestItem},
                {"Best item realized net (GP)", known(stats.bestItemNet)},
                {"Worst item by classified realized net", stats.worstItem == null ? PresentationSnapshot.UNAVAILABLE : stats.worstItem},
                {"Worst item realized net (GP)", known(stats.worstItemNet)}
            };
        }

        static long[] utcRange(String from, String through) {
            java.time.LocalDate first = java.time.LocalDate.parse(from.trim());
            java.time.LocalDate last = java.time.LocalDate.parse(through.trim());
            if (last.isBefore(first)) throw new IllegalArgumentException("End date precedes start date");
            long since = first.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli();
            long until = Math.subtractExact(last.plusDays(1).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli(), 1L);
            return new long[] {since, until};
        }

        static Object[][] customMetrics(Collection<Trade> trades, String from, String through, String membership, long now) {
            long[] range = utcRange(from, through);
            return metricRows(new Stats.Performance(trades, range[0], Math.min(now, range[1]), membership, false));
        }

        private static Object known(Number n) {
            return n == null ? PresentationSnapshot.UNAVAILABLE : n;
        }

        private static Object decimal(Double n) {
            return n == null ? PresentationSnapshot.UNAVAILABLE : Math.round(n * 100.0) / 100.0;
        }

        void render(Object[][][][] data) {
            render(data, null, 0);
        }

        void render(Object[][][][] data, java.util.List<Trade> records, long now) {
            boolean available = data != null && records != null;
            if (snapshots == data && reportingAvailable == available
                    && (!available || (reportingRecords == records && reportingTime == now))) return;
            snapshots = data;
            reportingAvailable = data != null && records != null;
            reportingRecords = reportingAvailable ? records : java.util.List.of();
            reportingTime = now;
            applyRange.setEnabled(reportingAvailable);
            if (!reportingAvailable) customSelected = false;
            if (reportingAvailable && fromDate.getText().isBlank()) {
                java.time.LocalDate today = Instant.ofEpochMilli(now).atZone(java.time.ZoneOffset.UTC).toLocalDate();
                fromDate.setText(today.minusDays(29).toString());
                throughDate.setText(today.toString());
            }
            refreshSelection();
        }

        private void refreshSelection() {
            if (customSelected && reportingAvailable) { refreshCustomRange(); return; }
            refreshCompletedRows();
            if (snapshots == null) {
                model.setRowCount(0);
                coverage.setText("Awaiting verified journal data");
                return;
            }
            refreshRows(model, snapshots[period.getSelectedIndex()][membership.getSelectedIndex()]);
            coverage.setText("Journal-backed results • classified outcomes exclude incomplete evidence");
        }
    }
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
            stats.breakEven,
            stats.unclassified,
            stats.cost,
            stats.proceeds,
            stats.net,
            stats.count == 0 ? 0L : stats.net / stats.count,
            stats.roiSamples == 0 ? null : Math.round(stats.roi * 100.0) / 100.0,
            stats.weightedRoi(),
            stats.buys == 0 ? null : stats.buyTime / stats.buys,
            stats.sells == 0 ? null : stats.sellTime / stats.sells,
            stats.best, stats.worst, stats.recovered, stats.reviews,
            stats.forecasts == 0 ? null : stats.predicted,
            stats.forecasts == 0 ? null : stats.matched, stats.bankSales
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
        String utilization = book.utilization(inventory);
        long reserved = book.reserved;
        long cash = inventory < 0 ? -1 : available;
        long exposure = inventory < 0 ? -1 : inventory + book.managedExposure;
        long unresolved = book.unresolved;
        post(() -> {
            if (profits == null) return;
            profits.rate(session, seconds);
            profits.balances(utilization, inventory, reserved, cash, exposure, unresolved);
        });
    }

    void rate(PresentationSnapshot data) {
        if (dismissed || GraphicsEnvironment.isHeadless()) return;
        post(() -> {
            if (profits != null) profits.presentation(data);
            if (systemHealth != null) systemHealth.render(data);
            if (activityView != null) activityView.render(data);
            if (recoveryPanel != null) recoveryPanel.render(data);
            if (portfolioView != null) portfolioView.render(data);
        });
    }

    static long start(long now, int period) {
        var date = Instant.ofEpochMilli(now).atZone(java.time.ZoneOffset.UTC).toLocalDate();
        if (period == 1) date = date.with(java.time.DayOfWeek.MONDAY);
        if (period == 2) date = date.withDayOfMonth(1);
        if (period == 3) date = date.withDayOfYear(1);
        return date.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli();
    }

    void dashboard(Collection<Trade> trades, Stats session, Stats lifetime, long now, long seconds) {
        if (dismissed || GraphicsEnvironment.isHeadless()) return;
        long epoch = generation.get();
        ProfitDashboard.Snapshot snapshot = new ProfitDashboard.Snapshot(
                trades, snapshotGeneration == epoch ? cached : null);
        cached = snapshot;
        snapshotGeneration = epoch;
        // Fills may arrive every tick. Refresh the historical windows on settlement,
        // a new review or the clock interval, independently of live balances.
        if (periodEpoch != epoch || periodsDue <= now || periodCount != lifetime.count
                || periodReviews != lifetime.reviews || periodRecovered != lifetime.recovered
                || periodSales != lifetime.bankSales) {
            periodEpoch = epoch;
            periodsDue = now + 30000;
            periodCount = lifetime.count;
            periodReviews = lifetime.reviews;
            periodRecovered = lifetime.recovered;
            periodSales = lifetime.bankSales;
            periodData = periods(trades, session, lifetime, now);
            performanceData = PerformanceView.build(trades, now);
            reportingData = trades.stream().filter(t -> t.phase == Trade.Phase.COMPLETE).map(t -> Trade.read(t.snapshot())).collect(java.util.stream.Collectors.toUnmodifiableList());
            reportingTime = now;
        }
        Object[][] data = periodData;
        Object[][][][] analytics = performanceData;
        java.util.List<Trade> reporting = reportingData;
        long reportTime = reportingTime;
        long[] sessionSeries = Stats.sessionProfitSeries(trades);
        post(epoch, () -> {
            if (frame == null) return;
            refreshRows(periods, data);
            if (performanceView != null) performanceView.render(analytics, reporting, reportTime);
            profits.renderHistory(snapshot, sessionSeries, session);
        });
    }

    private long periodEpoch = -1, periodsDue, periodCount, periodReviews, periodRecovered, periodSales;
    private Object[][] periodData;
    private Object[][][][] performanceData;
    private java.util.List<Trade> reportingData;
    private long reportingTime;

    static Object[][] periods(Collection<Trade> trades, Stats session, Stats lifetime, long now) {
        return new Object[][] {
            metrics("Session", session),
            metrics("24 hours", new Stats(trades, now - 86400000L)),
            metrics("7 days", new Stats(trades, now - 604800000L)),
            metrics("30 days", new Stats(trades, now - 2592000000L)),
            metrics("90 days", new Stats(trades, now - 7776000000L)),
            metrics("Today UTC", new Stats(trades, start(now, 0))),
            metrics("Week UTC", new Stats(trades, start(now, 1))),
            metrics("Month UTC", new Stats(trades, start(now, 2))),
            metrics("Year UTC", new Stats(trades, start(now, 3))),
            metrics("Lifetime", lifetime),
            metrics("Members", new Stats(trades, 0, "Members")),
            metrics("F2P", new Stats(trades, 0, "F2P")),
            metrics("Unknown", new Stats(trades, 0, "Unknown"))
        };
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
                    case "Managed qty": case "ID": case "Buy": case "Sell": case "Qty": case "Flow floor":
                    case "Limit left": case "Requested": case "Bought": case "Sold":
                    case "5m samples": case "Stability %": case "Confidence":
                    case "Buy GP": case "Sell GP": case "Rebids": case "Resales":
                        return Integer.class;
                    case "Mean ROI %": case "Weighted ROI %":
                        return Double.class;
                    case "Avg buy s": case "Avg sell s": case "Recovered": case "In review":
                    case "Forecast GP": case "Matched GP": case "Bank sale GP": case "Bank qty":
                    case "Flips": case "Wins": case "Losses": case "Break-even": case "Unclassified": case "Purchases GP":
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
            t.phase == Trade.Phase.HELD || t.recoveryHold() ? "-" : Integer.toString(t.slot + 1),
            t.name,
            t.phase.name(),
            t.requested,
            t.purchased,
            t.sold,
            t.bankUnits > 0 ? null : t.buy,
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

    static String marketName(Trade t) {
        return !t.membershipKnown ? "Unknown" : t.membersItem ? "Members" : "F2P";
    }

    static Long duration(long start, long end) {
        return start > 0 && end >= start ? (end - start) / 1000 : null;
    }

    static final class Stats {
        int roiSamples;
        long roiCost, roiNet, breakEven, unclassified;
        long net, cost, proceeds, wins, losses, count;
        double roi;
        long buys, sells, buyTime, sellTime, recovered, reviews, forecasts, predicted, matched, bankSales;
        String best = "", worst = "";

        Stats(Collection<Trade> trades, long since) {
            this(trades, since, null);
        }

        static long[] sessionProfitSeries(Collection<Trade> trades) {
            String identity = ClientSession.identity();
            long start = ClientSession.startedAtMillis();
            java.util.List<Trade> settled = new java.util.ArrayList<>();
            for (Trade trade : trades) {
                if (trade.phase != Trade.Phase.COMPLETE) continue;
                if (trade.settlementSessionId != null
                        ? identity.equals(trade.settlementSessionId)
                        : trade.updated >= start) settled.add(trade);
            }
            settled.sort(Ranking.SETTLEMENT_ORDER);
            long[] series = new long[settled.size() + 1];
            for (int i = 0; i < settled.size(); i++) {
                series[i + 1] = series[i] + settled.get(i).net();
            }
            return series;
        }

        static Stats currentSession(Collection<Trade> trades) {
            String identity = ClientSession.identity();
            long start = ClientSession.startedAtMillis();
            java.util.List<Trade> current = new java.util.ArrayList<>();
            for (Trade trade : trades) {
                if (trade.phase == Trade.Phase.COMPLETE && trade.settlementSessionId != null) {
                    if (identity.equals(trade.settlementSessionId)) current.add(trade);
                } else if (trade.updated >= start) {
                    current.add(trade);
                }
            }
            return new Stats(current, 0);
        }

        Stats(Collection<Trade> trades, long since, String group) {
            java.util.Map<Integer, Long> totals = new java.util.TreeMap<>();
            java.util.Map<Integer, String> names = new java.util.HashMap<>();
            for (Trade t : trades) {
                if (t.updated < since || (group != null && !group.equals(marketName(t)))) continue;
                if (t.phase == Trade.Phase.REVIEW && t.bankUnits == 0) reviews++;
                if (t.recovered && t.phase != Trade.Phase.REVIEW) recovered++;
                if (t.bankUnits > 0 && t.phase == Trade.Phase.ARCHIVED) bankSales += t.proceeds;
                if (t.phase != Trade.Phase.COMPLETE) continue;
                totals.merge(t.item, t.net(), Long::sum);
                names.put(t.item, t.name);
                Long buy = duration(t.created, t.buySettledAt);
                Long sell = duration(t.firstSaleAt, t.updated);
                if (buy != null) { buys++; buyTime += buy; }
                if (sell != null) { sells++; sellTime += sell; }
                if (t.estimatedMinutes > 0 && t.estimatedNet > 0) {
                    forecasts++;
                    predicted += t.estimatedNet;
                    matched += t.net();
                }
                net += t.net();
                cost += t.cost;
                proceeds += t.proceeds;
                count++;
                if (t.cost <= 0 || t.purchased <= 0 || t.sold != t.purchased || t.proceeds < 0) {
                    unclassified++;
                } else {
                    if (t.net() > 0) wins++;
                    else if (t.net() < 0) losses++;
                    else breakEven++;
                    roi += 100.0 * t.net() / t.cost;
                    roiSamples++;
                    roiCost += t.cost;
                    roiNet += t.net();
                }
            }
            if (roiSamples > 0) roi /= roiSamples;
            long max = Long.MIN_VALUE, min = Long.MAX_VALUE;
            for (var entry : totals.entrySet()) {
                long n = entry.getValue();
                String label = names.get(entry.getKey()) + " (" + n + " GP)";
                if (n > max) { best = label; max = n; }
                if (n < min) { worst = label; min = n; }
            }
        }

        static final class Performance {
            final long wins, losses, breakEven, unclassified, grossGain, grossLoss;
            final Long largestGain, largestLoss, maximumDrawdown, knownFees;
            final Double winRate, meanGain, meanLoss, profitFactor;
            final long feeSamples, completed;
            final Double meanRoi, weightedRoi, meanDurationSeconds;
            final long durationSamples;
            final String bestItem, worstItem;
            final Long bestItemNet, worstItemNet;

            static boolean classified(Trade trade) {
                return trade.cost > 0 && trade.purchased > 0 && trade.sold == trade.purchased && trade.proceeds >= 0;
            }

            static java.util.List<Trade> scoped(Collection<Trade> trades, long since, long until, String membership, boolean currentSession) {
                java.util.List<Trade> records = new java.util.ArrayList<>();
                String session = ClientSession.identity();
                long sessionStart = ClientSession.startedAtMillis();
                for (Trade trade : trades) {
                    if (trade.phase != Trade.Phase.COMPLETE || trade.updated < since || trade.updated > until) continue;
                    if (membership != null && !membership.equals(marketName(trade))) continue;
                    if (currentSession && !(trade.settlementSessionId != null ? session.equals(trade.settlementSessionId) : trade.updated >= sessionStart)) continue;
                    records.add(trade);
                }
                records.sort(Ranking.SETTLEMENT_ORDER);
                return records;
            }

            static final class ItemResult {
                final int item;
                final String name;
                long net;

                ItemResult(Trade trade) {
                    item = trade.item;
                    name = trade.name;
                }
            }

            Performance(Collection<Trade> trades, long since, long until, String membership, boolean currentSession) {
                long w = 0, l = 0, b = 0, u = 0, gain = 0, loss = 0;
                long fees = 0, feeCount = 0, cumulative = 0, peak = 0, drop = 0;
                Long largestWin = null, largestDeficit = null;
                double roiTotal = 0, costTotal = 0, netTotal = 0, durationTotal = 0;
                long durationCount = 0;
                java.util.Map<Integer, ItemResult> items = new java.util.TreeMap<>();
                java.util.List<Trade> records = scoped(trades, since, until, membership, currentSession);
                for (Trade trade : records) {
                    if (trade.tax >= 0) { fees += trade.tax; feeCount++; }
                    if (!classified(trade)) {
                        u++;
                        continue;
                    }
                    long result = trade.net();
                    roiTotal += 100.0 * result / trade.cost;
                    costTotal += trade.cost;
                    netTotal += result;
                    if (trade.created > 0 && trade.updated >= trade.created) {
                        durationTotal += (trade.updated - trade.created) / 1000.0;
                        durationCount++;
                    }
                    ItemResult item = items.computeIfAbsent(trade.item, id -> new ItemResult(trade));
                    item.net = Math.addExact(item.net, result);
                    if (result > 0) {
                        w++; gain += result;
                        largestWin = largestWin == null ? result : Math.max(largestWin, result);
                    } else if (result < 0) {
                        l++; loss -= result;
                        largestDeficit = largestDeficit == null ? result : Math.min(largestDeficit, result);
                    } else b++;
                    cumulative += result;
                    peak = Math.max(peak, cumulative);
                    drop = Math.max(drop, peak - cumulative);
                }
                wins = w; losses = l; breakEven = b; unclassified = u;
                completed = records.size(); grossGain = gain; grossLoss = loss;
                largestGain = largestWin; largestLoss = largestDeficit;
                maximumDrawdown = w + l + b == 0 ? null : drop;
                feeSamples = feeCount; knownFees = feeCount == 0 ? null : fees;
                winRate = w + l + b == 0 ? null : 100.0 * w / (w + l + b);
                meanGain = w == 0 ? null : (double) gain / w;
                meanLoss = l == 0 ? null : -(double) loss / l;
                profitFactor = loss == 0 ? null : (double) gain / loss;
                meanRoi = w + l + b == 0 ? null : roiTotal / (w + l + b);
                weightedRoi = costTotal <= 0 ? null : 100.0 * netTotal / costTotal;
                durationSamples = durationCount;
                meanDurationSeconds = durationCount == 0 ? null : durationTotal / durationCount;
                ItemResult best = null, worst = null;
                for (ItemResult item : items.values()) {
                    if (best == null || item.net > best.net) best = item;
                    if (worst == null || item.net < worst.net) worst = item;
                }
                bestItem = best == null ? null : best.name + " (#" + best.item + ")";
                worstItem = worst == null ? null : worst.name + " (#" + worst.item + ")";
                bestItemNet = best == null ? null : best.net;
                worstItemNet = worst == null ? null : worst.net;
            }
        }

        Double weightedRoi() {
            return roiCost > 0 ? 100.0 * roiNet / roiCost : null;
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
            t.bankUnits > 0 ? null : t.buy,
            t.purchased,
            t.bankUnits > 0 ? null : t.cost,
            t.sell,
            t.sold,
            t.saleValue,
            t.proceeds,
            t.tax < 0 ? null : t.tax,
            done ? t.net() : null,
            done && t.cost > 0 && t.purchased > 0 && t.sold == t.purchased && t.proceeds >= 0 ? 100.0 * t.net() / t.cost : null,
            t.outstanding(),
            t.phase.name(),
            t.reason,
            t.id,
            t.purchased == 0 ? null : (double) t.cost / t.purchased,
            t.sold == 0 || t.proceeds == 0 ? null : (double) t.proceeds / t.sold,
            done && t.tax >= 0 ? t.net() + t.tax : null,
            Instant.ofEpochMilli(t.updated).toString(), marketName(t),
            t.estimatedMinutes > 0 ? t.estimatedNet : null,
            t.estimatedMinutes > 0 ? t.estimatedMinutes : null,
            duration(t.created, t.buySettledAt), done ? duration(t.firstSaleAt, t.updated) : null,
            t.recovered ? "Yes" : "", t.bankUnits,
            done && t.estimatedMinutes > 0 ? t.net() - t.estimatedNet : null
        };
    }

    static String csv(Object[] fields) {
        StringBuilder line = new StringBuilder();
        for (Object field : fields) {
            if (line.length() != 0) line.append(',');
            String value = field == null ? "" : field.toString();
            if (field instanceof String && value.stripLeading().matches("(?s)[=+@-].*"))
                value = "'" + value;
            line.append('"').append(value.replace("\"", "\"\"")).append('"');
        }
        return line.append("\r\n").toString();
    }

    static String visibleCsv(JTable table) {
        Object[] fields = new Object[table.getColumnCount()];
        for (int i = 0; i < fields.length; i++) fields[i] = table.getColumnName(i);
        StringBuilder data = new StringBuilder(csv(fields));
        for (int i = 0; i < table.getRowCount(); i++) {
            for (int j = 0; j < fields.length; j++) fields[j] = table.getValueAt(i, j);
            data.append(csv(fields));
        }
        return data.toString();
    }

    private void export(JTable table) {
        JFileChooser chooser = new JFileChooser();
        if (chooser.showSaveDialog(frame) != JFileChooser.APPROVE_OPTION) return;
        Path file = chooser.getSelectedFile().toPath();
        String data = visibleCsv(table);
        long ticket = generation.get();
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws IOException {
                Files.writeString(file, data, java.nio.file.StandardOpenOption.CREATE_NEW);
                return null;
            }

            @Override
            protected void done() {
                if (generation.get() != ticket || frame == null) return;
                try {
                    get();
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                } catch (java.util.concurrent.ExecutionException failure) {
                    JOptionPane.showMessageDialog(frame, "Choose a new file. " + failure.getCause());
                }
            }
        }.execute();
    }

    // Published journal records are immutable. Reformat only replacements and appends.
    static final class TradeRows {
        private java.util.List<Trade> shown = java.util.List.of();

        void refresh(DefaultTableModel target, java.util.List<Trade> records) {
            if (target.getRowCount() > records.size()) target.setRowCount(records.size());
            for (int i = 0; i < records.size(); i++) {
                Trade trade = records.get(i);
                if (i >= target.getRowCount()) target.addRow(row(trade));
                else if (i >= shown.size() || shown.get(i) != trade) {
                    Object[] values = row(trade);
                    for (int j = 0; j < values.length; j++)
                        if (!java.util.Objects.equals(target.getValueAt(i, j), values[j]))
                            target.setValueAt(values[j], i, j);
                }
            }
            shown = records;
        }
    }

    private TradeRows tradeRows = new TradeRows();
    private final java.util.concurrent.atomic.AtomicReference<Runnable> pendingRows =
            new java.util.concurrent.atomic.AtomicReference<>();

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
        var records = java.util.List.copyOf(trades);
        Object[][] recoveryRecords = RecoveryPanel.historyRows(records);
        Runnable render = () -> {
            if (generation.get() != epoch || dismissed || !enabled.getAsBoolean()) return;
            if (frame == null) create();
            legacyIds = legacy;
            tradeRows.refresh(model, records);
            if (recoveryJournal != null) recoveryJournal.render(recoveryRecords);
            refreshRows(items, performance);
            refreshRows(managed, positions);
            committed.setText(
                    book.active.size() + " active     " + book.parked()
                            + " recovery holds     Committed GP "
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
        };
        // At most one waiting journal snapshot, even when the EDT is busy.
        if (pendingRows.getAndSet(render) == null) SwingUtilities.invokeLater(() -> {
            Runnable latest = pendingRows.getAndSet(null);
            if (latest != null) latest.run();
        });
    }

    static int compareNumbers(Object a, Object b) {
        Number x = (Number) a, y = (Number) b;
        if (x instanceof Double || y instanceof Double)
            return Double.compare(x.doubleValue(), y.doubleValue());
        return Long.compare(x.longValue(), y.longValue());
    }

    private DefaultTableModel stockModel;
    private JLabel stockInfo;
    private java.util.List<BankSale> bankRows = java.util.List.of();
    private final java.util.concurrent.atomic.AtomicReference<BankSale.Request> stockRequest =
            new java.util.concurrent.atomic.AtomicReference<>();

    BankSale.Request takeStock() {
        return stockRequest.getAndSet(null);
    }

    void stockStatus(String message) {
        post(() -> { if (stockInfo != null) stockInfo.setText(message); });
    }

    void stock(java.util.List<BankSale> rows) {
        post(() -> {
            if (stockModel == null) return;
            if (rows.isEmpty()) stockRequest.set(null);
            bankRows = rows;
            refreshRows(stockModel, rows.stream().map(r -> new Object[] {r.item, r.name, r.stock,
                    r.existing ? "Existing stock" : "Managed receipt", r.managedQuantity,
                    r.target}).toArray(Object[][]::new));
        });
    }

    private JPanel stockPanel() {
        JPanel panel = new JPanel(new BorderLayout());
        stockModel = readOnly("ID", "Item", "Bank qty", "Source", "Managed qty", "Sell GP");
        JTable table = new JTable(stockModel);
        ProfitDashboard.format(table);
        panel.add(new JScrollPane(table));
        stockInfo = new JLabel("Enable execution and reopen the GE bank. Use Note mode for multiple non-stackable items.");
        panel.add(stockInfo, BorderLayout.NORTH);
        JButton sell = new JButton("Withdraw and sell selected stock");
        sell.addActionListener(e -> {
            int index = table.getSelectedRow();
            if (index < 0) return;
            BankSale row = bankRows.get(table.convertRowIndexToModel(index));
            long ticket = generation.get();
            int qty = row.managedQuantity;
            if (row.managedId == null) {
                String input = JOptionPane.showInputDialog(frame, "Quantity of " + row.name + " (max " + row.stock + ")");
                if (input == null) return;
                try { qty = Integer.parseInt(input.trim()); }
                catch (NumberFormatException invalid) { qty = 0; }
            }
            if (generation.get() != ticket) return;
            if (qty < 1 || qty > row.stock) {
                stockInfo.setText("Enter a positive quantity within the bank balance.");
                return;
            }
            int result = JOptionPane.showConfirmDialog(frame,
                    "Withdraw and sell " + qty + " × " + row.name + " (ID " + row.item + ") at "
                            + row.target + " GP each?\n" + (row.existing
                            ? "Unknown purchase cost. No profit calculation or automatic repricing."
                            : "Resume this managed trade under its existing loss and retry limits."),
                    "Confirm bank sale", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
            if (result == JOptionPane.YES_OPTION && generation.get() == ticket
                    && stockRequest.compareAndSet(null, new BankSale.Request(row, qty)))
                stockInfo.setText("Rechecking the live bank and GE slots…");
        });
        panel.add(sell, BorderLayout.SOUTH);
        return panel;
    }

    private void create() {
        frame = new JFrame("KSP • Standalone GE Flipper " + StandaloneFlipperPlugin.VERSION);
        frame.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        frame.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosing(java.awt.event.WindowEvent event) {
                if (event.getWindow() == frame) dismiss();
            }
        });
        frame.setContentPane(content());
        frame.setSize(1200, 700);
        frame.setLocationRelativeTo(null);
        frame.setMinimumSize(new java.awt.Dimension(970, 625));
        frame.setVisible(true);
    }

    JPanel content() {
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
            if ((i != 0 && i != 2 && i < 16) || (i > 18 && i != 22 && i != 23 && i != 28))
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
                        "Break-even",
                        "Unclassified",
                        "Purchases GP",
                        "Proceeds GP",
                        "Realized GP",
                        "Mean GP",
                        "Mean ROI %",
                        "Weighted ROI %", "Avg buy s", "Avg sell s", "Best item", "Worst item",
                        "Recovered", "In review", "Forecast GP", "Matched GP", "Bank sale GP");
        JTable dashboard = new JTable(periods);
        ProfitDashboard.format(dashboard, 8, 9, 10, 11);
        dashboard.setRowHeight(28);
        int[] widths = {105, 56, 56, 68, 90, 100, 144, 144, 134, 105, 108, 141};
        for (int i = 0; i < widths.length; i++) {
            javax.swing.table.TableColumn column = dashboard.getColumnModel().getColumn(i);
            column.setPreferredWidth(widths[i]);
            column.setMinWidth(widths[i] - 8);
        }
        for (int i = widths.length; i < periods.getColumnCount(); i++)
            dashboard.getColumnModel().getColumn(i).setPreferredWidth(i == 14 || i == 15 ? 255 : 140);
        dashboard.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        dashboard.setPreferredScrollableViewportSize(new java.awt.Dimension(960, 140));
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
        JTabbedPane tabs = new JTabbedPane(JTabbedPane.LEFT);
        tabs.setTabLayoutPolicy(JTabbedPane.SCROLL_TAB_LAYOUT);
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
        tabs.addTab("Active Offers", live);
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
        JPanel settingsView = new JPanel(new BorderLayout(8, 8));
        settingsView.add(new JLabel("Effective configuration and decision sources"), BorderLayout.NORTH);
        settingsView.add(new JScrollPane(settings), BorderLayout.CENTER);
        settingsView.add(new JLabel("Read-only effective values. Edit plugin configuration through the Microbot configuration panel."), BorderLayout.SOUTH);
        tabs.addTab("Settings", settingsView);
        profits = new ProfitDashboard();
        JPanel results = new JPanel(new BorderLayout());
        JPanel summary = new JPanel(new BorderLayout());
        summary.add(profits.balances, BorderLayout.NORTH);
        JScrollPane turnover = new JScrollPane(dashboard);
        turnover.setBorder(BorderFactory.createTitledBorder("Completed flips • cumulative purchases and sale proceeds"));
        summary.add(turnover);
        JButton periodCsv = new JButton("Export statistics CSV");
        periodCsv.addActionListener(e -> export(dashboard));
        summary.add(periodCsv, BorderLayout.SOUTH);
        results.add(summary, BorderLayout.NORTH);
        results.add(profits.charts);
        tabs.insertTab("Overview and Performance", null, results, null, 0);
        tabs.setSelectedIndex(0);
        tabs.addTab("Opportunities", market);
        tabs.addTab("Transaction History", transactions);
        JPanel itemPanel = new JPanel(new BorderLayout());
        itemPanel.add(new JScrollPane(performance));
        JButton itemCsv = new JButton("Export item CSV");
        itemCsv.addActionListener(e -> export(performance));
        itemPanel.add(itemCsv, BorderLayout.SOUTH);
        tabs.addTab("Item Analytics", itemPanel);
        tabs.addTab("Bank Inventory", stockPanel());
        research = new ResearchPanel();
        tabs.addTab("Research Lab", research);
        systemHealth = new SystemHealthPanel();
        tabs.addTab("System Health", systemHealth);
        recoveryPanel = new RecoveryPanel();
        recoveryJournal = new RecoveryPanel.JournalView();
        JTabbedPane recoveryViews = new JTabbedPane();
        recoveryViews.addTab("Parked Positions", recoveryPanel);
        recoveryViews.addTab("Recovery History", recoveryJournal);
        tabs.addTab("Hold & Recover", recoveryViews);
        performanceView = new PerformanceView();
        tabs.addTab("Performance Analytics", performanceView);
        portfolioView = new PortfolioView();
        tabs.addTab("Portfolio", portfolioView);
        tabs.addTab("Market Intelligence", research.marketIntelligenceView());
        tabs.addTab("Paper Trading", research.paperTradingView());
        tabs.addTab("Risk Management", research.riskManagementView());
        activityView = new ActivityView();
        tabs.addTab("Activity & Logs", activityView);
        JPanel root = new JPanel(new BorderLayout());
        root.add(tabs);
        root.add(profits.header, BorderLayout.NORTH);
        return root;
    }

    void reopen() {
        dismissed = false;
    }

    void dismiss() {
        dismissed = true;
        invalidateWindow();
    }

    void suspendPresentation() {
        invalidateWindow();
    }

    void close() {
        invalidateWindow();
        dismissed = false;
    }

    private void invalidateWindow() {
        generation.incrementAndGet();
        pendingRows.set(null);
        stockRequest.set(null);
        cached = null;
        synchronized (this) { requests.clear(); confirming = false; }
        if (SwingUtilities.isEventDispatchThread()) disposeWindow();
        else SwingUtilities.invokeLater(this::disposeWindow);
    }

    private void disposeWindow() {
        if (research != null) research.close();
        research = null;
        if (frame != null) frame.dispose();
        frame = null;
        tradeRows = new TradeRows();
        model = items = opportunities = periods = managed = effective = null;
        committed = archiveStatus = scanLabel = null;
        legacyIds = java.util.Collections.emptySet();
        stockModel = null;
        stockInfo = null;
        bankRows = java.util.List.of();
        profits = null;
        systemHealth = null;
        activityView = null;
        recoveryPanel = null;
        recoveryJournal = null;
        performanceView = null;
        portfolioView = null;
    }
}
