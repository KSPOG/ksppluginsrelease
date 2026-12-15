package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.time.Instant;
import java.util.List;
import javax.swing.*;

public final class ReportingTest {
    private static final long NOW = Instant.parse("2026-03-01T10:00:00Z").toEpochMilli();

    private static Trade flip(int id, int net, boolean members) {
        Trade t = new Trade(id, "Item " + id, 10, 100, 150, 0);
        t.phase = Trade.Phase.COMPLETE;
        t.membershipKnown = true;
        t.membersItem = members;
        t.purchased = t.sold = 10;
        t.cost = 1000;
        t.proceeds = t.saleValue = 1000 + net;
        t.created = NOW - 120000;
        t.buySettledAt = NOW - 90000;
        t.firstSaleAt = NOW - 60000;
        t.updated = NOW;
        t.estimatedMinutes = 3;
        t.estimatedNet = 100;
        return Trade.read(t.snapshot());
    }

    public static void main(String[] args) throws Exception {
        assert History.start(NOW, 0) == History.start(NOW, 2);
        assert History.start(NOW, 1) == Instant.parse("2026-02-23T00:00:00Z").toEpochMilli();
        Trade first = flip(1, 60, true), second = flip(2, -15, false), old = flip(3, 20, false);
        old.membershipKnown = false;
        old.updated = History.start(NOW, 2) - 1;
        old.firstSaleAt = old.buySettledAt = old.estimatedMinutes = 0;
        first.recovered = true;
        Trade live = new Trade(4, "Live", 1, 1000, 1200, 0);
        live.phase = Trade.Phase.BUYING;
        assert new SlotBook(List.of(live)).utilization(3000).equals("25.0%");
        assert SlotBook.EMPTY.utilization(0).equals("—");
        live.review("Missing");
        live.updated = NOW;
        var trades = List.of(first, second, old, live);
        var s = new History.Stats(trades, History.start(NOW, 2));
        assert s.recovered == 1 && s.reviews == 1 && s.count == 2 && s.net == 45;
        assert s.best.equals("Item 1 (60 GP)") && s.worst.equals("Item 2 (-15 GP)");
        assert s.predicted == 200 && s.matched == 45;
        assert new History.Stats(trades, 0, "Unknown").net == 20;
        assert new History.Stats(trades, 0, "Members").net == 60;
        assert new History.Stats(trades, 0, "F2P").net == -15;
        var metrics = History.metrics("Month", s);
        assert metrics[12].equals(30L) && metrics[13].equals(60L);
        assert metrics[2].equals(1L) && metrics[3].equals(1L);
        assert metrics[4].equals(0L) && metrics[5].equals(0L);
        assert History.row(old)[26] == null && History.row(old)[27] == null;
        assert History.row(first)[30].equals(-40L);
        long[] range = History.PerformanceView.utcRange("2026-03-01", "2026-03-01");
        assert range[0] == Instant.parse("2026-03-01T00:00:00Z").toEpochMilli();
        assert range[1] == Instant.parse("2026-03-01T23:59:59.999Z").toEpochMilli();
        var performance = new History.Stats.Performance(trades, range[0], range[1], null, false);
        assert performance.completed == 2;
        assert Math.abs(performance.meanRoi - 2.25) < 0.000001;
        assert Math.abs(performance.weightedRoi - 2.25) < 0.000001;
        assert performance.meanDurationSeconds == 120.0 && performance.durationSamples == 2;
        assert performance.bestItemNet == 60L && performance.worstItemNet == -15L;
        assert performance.bestItem.equals("Item 1 (#1)") && performance.worstItem.equals("Item 2 (#2)");
        var members = new History.Stats.Performance(trades, range[0], range[1], "Members", false);
        assert members.completed == 1 && members.meanRoi == 6.0;
        var free = new History.Stats.Performance(trades, range[0], range[1], "F2P", false);
        assert free.completed == 1 && free.meanRoi == -1.5;
        var unknown = new History.Stats.Performance(trades, range[0], range[1], "Unknown", false);
        assert unknown.completed == 0 && unknown.meanRoi == null && unknown.weightedRoi == null;
        assert unknown.meanDurationSeconds == null && unknown.bestItem == null && unknown.worstItemNet == null;
        assert History.PerformanceView.customMetrics(trades, "2026-03-01", "2026-03-01", null, NOW)[0][1].equals(2L);
        assert History.PerformanceView.customMetrics(trades, "2026-03-01", "2026-03-01", "Members", NOW)[0][1].equals(1L);
        assert History.PerformanceView.customMetrics(trades, "2026-03-02", "2026-03-03", null, NOW)[0][1].equals(0L);
        boolean reversed = false;
        try { History.PerformanceView.utcRange("2026-03-02", "2026-03-01"); }
        catch (IllegalArgumentException expected) { reversed = true; }
        assert reversed;
        boolean invalid = false;
        try { History.PerformanceView.utcRange("2026-02-30", "2026-03-01"); }
        catch (java.time.DateTimeException expected) { invalid = true; }
        assert invalid;
        Trade larger = flip(1, 100, true);
        larger.cost = 2000;
        larger.proceeds = larger.saleValue = 2100;
        var weighted = new History.Stats.Performance(List.of(first, larger, second), range[0], range[1], null, false);
        assert Math.abs(weighted.meanRoi - (6.0 + 5.0 - 1.5) / 3.0) < 0.000001;
        assert Math.abs(weighted.weightedRoi - 3.625) < 0.000001;
        assert weighted.bestItemNet == 160L && weighted.worstItemNet == -15L;
        Trade endBoundary = flip(5, 25, true);
        endBoundary.updated = range[1];
        assert new History.Stats.Performance(List.of(endBoundary), range[0], range[1], null, false).completed == 1;
        endBoundary.updated++;
        assert new History.Stats.Performance(List.of(endBoundary), range[0], range[1], null, false).completed == 0;
        var reportingSnapshot = History.PerformanceView.build(trades, NOW);
        SwingUtilities.invokeAndWait(() -> {
            var view = new History.PerformanceView();
            try {
                var type = History.PerformanceView.class;
                var fields = new java.util.HashMap<String, java.lang.reflect.Field>();
                for (String name : List.of("fromDate", "throughDate", "applyRange", "membership", "period", "model", "coverage")) {
                    var field = type.getDeclaredField(name);
                    field.setAccessible(true);
                    fields.put(name, field);
                }
                var from = (JTextField) fields.get("fromDate").get(view);
                var through = (JTextField) fields.get("throughDate").get(view);
                var apply = (JButton) fields.get("applyRange").get(view);
                var membership = (JComboBox<?>) fields.get("membership").get(view);
                var period = (JComboBox<?>) fields.get("period").get(view);
                var summary = (javax.swing.table.DefaultTableModel) fields.get("model").get(view);
                var coverage = (JLabel) fields.get("coverage").get(view);
                view.render(reportingSnapshot, trades, NOW);
                assert apply.isEnabled();
                from.setText("2026-03-01");
                through.setText("2026-03-01");
                apply.doClick(0);
                assert summary.getValueAt(0, 1).equals(2L);
                assert coverage.getText().contains("Custom UTC range");
                membership.setSelectedIndex(1);
                assert summary.getValueAt(0, 1).equals(1L);
                view.render(reportingSnapshot, trades, NOW);
                assert summary.getValueAt(0, 1).equals(1L);
                through.setText("2026-02-28");
                apply.doClick(0);
                assert coverage.getText().contains("Invalid UTC range");
                assert summary.getValueAt(0, 1).equals(1L);
                period.setSelectedIndex(9);
                membership.setSelectedIndex(0);
                assert summary.getValueAt(0, 1).equals(3L);
                view.render(null, null, 0);
                assert !apply.isEnabled() && summary.getRowCount() == 0;
                view.render(History.PerformanceView.build(List.of(), NOW), List.of(), NOW);
                assert apply.isEnabled() && summary.getValueAt(0, 1).equals(0L);
            } catch (ReflectiveOperationException ex) {
                throw new AssertionError(ex);
            }
        });
        SwingUtilities.invokeAndWait(() -> {
            var model = History.readOnly("Item", "Matched GP");
            model.addRow(new Object[]{"=cmd\nmore", 5L});
            model.addRow(new Object[]{"skip", -50L});
            model.addRow(new Object[]{"keep", 10L});
            JTable table = new JTable(model);
            var sorter = new javax.swing.table.TableRowSorter<>(model);
            table.setRowSorter(sorter);
            sorter.setRowFilter(RowFilter.notFilter(RowFilter.regexFilter("skip")));
            sorter.toggleSortOrder(1);
            table.moveColumn(1, 0);
            String csv = History.visibleCsv(table);
            assert csv.startsWith("\"Matched GP\",\"Item\"") && !csv.contains("skip");
            assert csv.contains("\"'=cmd") && csv.indexOf("cmd") < csv.indexOf("keep");
        });
        System.out.println("UTC periods, cohorts, utilization, recovery, durations and visible CSV passed");
    }
}
