package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;

public final class CapitalDashboardTest {
    private static Trade trade(int item, Trade.Phase phase, int quantity, int price, int slot) {
        Trade t = new Trade(item, "Test", quantity, price, price + 10, slot);
        t.phase = phase;
        if (!t.buying()) {
            t.purchased = quantity;
            t.cost = (long) quantity * price;
        }
        return t;
    }

    private static String value(ProfitDashboard view, int index) {
        JPanel cell = (JPanel) view.balances.getComponent(index);
        return ((JLabel) cell.getComponent(1)).getText();
    }

    private static void statisticsIntegrity() {
        Trade win = trade(1, Trade.Phase.COMPLETE, 1, 100, 0);
        win.sold = 1; win.proceeds = 120;
        Trade loss = trade(2, Trade.Phase.COMPLETE, 1, 200, 1);
        loss.sold = 1; loss.proceeds = 180;
        Trade even = trade(3, Trade.Phase.COMPLETE, 1, 100, 2);
        even.sold = 1; even.proceeds = 100;
        Trade unknown = trade(4, Trade.Phase.COMPLETE, 1, 100, 3);
        unknown.cost = 0; unknown.sold = 1; unknown.proceeds = 50;
        History.Stats stats = new History.Stats(List.of(win, loss, even, unknown), 0);
        assert stats.count == 4 && stats.wins == 1 && stats.losses == 1;
        assert stats.breakEven == 1 && stats.unclassified == 1;
        assert stats.count == stats.wins + stats.losses + stats.breakEven + stats.unclassified;
        assert stats.net == 50 && stats.cost == 400 && stats.proceeds == 450;
        assert stats.roiSamples == 3 && Math.abs(stats.roi - 10.0 / 3.0) < 0.000001;
        assert stats.weightedRoi() == 0.0;
        History.Stats unavailable = new History.Stats(List.of(unknown), 0);
        assert unavailable.roiSamples == 0 && unavailable.weightedRoi() == null;
        assert History.metrics("Unknown", unavailable)[10] == null;
        long now = java.time.Instant.parse("2026-12-13T23:59:59Z").toEpochMilli();
        assert History.start(now, 0) == java.time.Instant.parse("2026-12-13T00:00:00Z").toEpochMilli();
        assert History.start(now, 1) == java.time.Instant.parse("2026-12-07T00:00:00Z").toEpochMilli();
        assert History.start(now, 2) == java.time.Instant.parse("2026-12-01T00:00:00Z").toEpochMilli();
        assert History.start(now, 3) == java.time.Instant.parse("2026-01-01T00:00:00Z").toEpochMilli();
    }

    public static void main(String[] args) throws Exception {
        statisticsIntegrity();
        Trade gain = trade(101, Trade.Phase.COMPLETE, 1, 100, 0);
        gain.sold = 1; gain.proceeds = 150; gain.updated = 1000;
        gain.tax = 2;
        Trade deficit = trade(102, Trade.Phase.COMPLETE, 1, 100, 1);
        deficit.sold = 1; deficit.proceeds = 80; deficit.updated = 2000;
        deficit.tax = -1;
        Trade flat = trade(103, Trade.Phase.COMPLETE, 1, 100, 2);
        flat.sold = 1; flat.proceeds = 100; flat.updated = 3000;
        Trade incomplete = trade(104, Trade.Phase.COMPLETE, 1, 100, 3);
        incomplete.cost = 0; incomplete.sold = 1; incomplete.proceeds = 500; incomplete.updated = 4000;
        List<Trade> performance = List.of(deficit, incomplete, flat, gain);
        History.Stats.Performance result = new History.Stats.Performance(performance, 0, 4000, null, false);
        assert result.completed == 4 && result.wins == 1 && result.losses == 1;
        assert result.breakEven == 1 && result.unclassified == 1;
        assert result.grossGain == 50 && result.grossLoss == 20;
        assert result.profitFactor == 2.5 && result.maximumDrawdown == 20;
        assert result.largestGain == 50 && result.largestLoss == -20;
        assert Math.abs(result.winRate - 100.0 / 3) < 0.000001;
        assert result.meanGain == 50 && result.meanLoss == -20;
        assert new History.Stats.Performance(performance, 2000, 3000, null, false).completed == 2;
        assert new History.Stats.Performance(List.of(gain), 0, 4000, null, false).profitFactor == null;
        assert new History.Stats.Performance(List.of(incomplete), 0, 4000, null, false).maximumDrawdown == null;
        assert new History.Stats.Performance(List.of(), 0, 4000, null, false).winRate == null;
        Object[][][][] analytics = History.PerformanceView.build(performance, 4000);
        assert analytics.length == 10 && analytics[0].length == 4;
        assert analytics[9][0][0][1].equals(4L);
        assert analytics[9][0][13][1].equals(2.5);
        SwingUtilities.invokeAndWait(() -> {
            History.PerformanceView panel = new History.PerformanceView();
            panel.render(analytics);
            panel.render(null);
            panel.render(analytics);
        });
        List<Trade> trades = new ArrayList<>();
        // Two settlements with very different cost weights.
        Trade small = trade(1, Trade.Phase.COMPLETE, 1, 100, 0);
        small.sold = 1;
        small.proceeds = 110;
        Trade large = trade(2, Trade.Phase.COMPLETE, 10, 90, 1);
        large.sold = 10;
        large.proceeds = 855;
        trades.addAll(List.of(small, large, trade(3, Trade.Phase.CANCELLED, 0, 100, 0)));
        ProfitDashboard.Snapshot before = new ProfitDashboard.Snapshot(trades);
        trades.add(trade(4, Trade.Phase.ARCHIVED, 1160, 99, 0));
        trades.add(trade(5, Trade.Phase.ARCHIVED, 3683, 5, 1));
        trades.add(trade(6, Trade.Phase.BUYING, 195, 526, 0));
        trades.add(trade(7, Trade.Phase.BUYING, 7342, 4, 1));
        Trade sale = trade(8, Trade.Phase.SELLING, 1119, 140, 2);
        sale.sold = 1;
        sale.saleValue = 145;
        trades.add(sale);
        SlotBook book = new SlotBook(trades);
        AdaptivePolicy policy = new AdaptivePolicy(
                new StandaloneFlipperConfig() {}, book, 103246, new Ranking(List.of()));
        assert book.reserved == 288598 && book.unresolved == 0;
        PresentationSnapshot portfolio = new PresentationSnapshot(true, 60, 1000, 500, 300, 50, 100, 3000, 1, 7, 0, "Ready", List.of(), 250, 50, "20%", 1, "Connected", "Verified", "Ready", "");
        assert portfolio.managedCapital() == 1250;
        assert portfolio.cashAllocation() == 80.0 && portfolio.managedAllocation() == 20.0;
        assert portfolio.recoveryAdjustedCapital() == null;
        assert History.PortfolioView.rows(portfolio)[4][1].equals("1,250 GP");
        PresentationSnapshot disconnected = PresentationSnapshot.unavailable(0, "Disconnected");
        assert disconnected.managedCapital() == null && disconnected.cashAllocation() == null;
        assert History.PortfolioView.rows(disconnected)[4][1].equals(PresentationSnapshot.UNAVAILABLE);
        List<PresentationSnapshot.ExposurePosition> exposure = PresentationSnapshot.exposurePositions(book);
        assert exposure.size() == book.open.size();
        assert exposure.stream().mapToLong(p -> p.risk).sum() == book.riskExposure;
        assert exposure.stream().mapToLong(p -> p.reserved).sum() == book.reserved;
        assert Math.abs(exposure.stream().mapToDouble(p -> p.concentration).sum() - 100.0) < 0.000001;
        assert PresentationSnapshot.exposurePositions(SlotBook.EMPTY).isEmpty();
        PresentationSnapshot detailed = new PresentationSnapshot(true, 60, 1000, 500, book.reserved, 50, 100, 3000, 3, 5, 0, "Ready", List.of(), book.managedExposure, book.unresolved, "Verified", 1, "Connected", "Verified", "Ready", "", 1, 2, RecoverySnapshot.UNAVAILABLE, exposure);
        assert detailed.exposureVerified && detailed.exposure.size() == book.open.size();
        assert History.PortfolioView.exposureRows(detailed).length == book.open.size();
        assert !disconnected.exposureVerified && disconnected.exposure.isEmpty();
        assert History.PortfolioView.exposureRows(disconnected).length == 0;
        assert !portfolio.exposureVerified;
        assert detailed.exposure.get(0).risk >= detailed.exposure.get(detailed.exposure.size() - 1).risk;
        SwingUtilities.invokeAndWait(() -> {
            History.PortfolioView view = new History.PortfolioView();
            view.render(detailed);
            JTabbedPane sections = (JTabbedPane) ((java.awt.BorderLayout) view.getLayout()).getLayoutComponent(java.awt.BorderLayout.CENTER);
            assert sections.getTabCount() == 2;
            assert sections.indexOfTab("Capital Allocation") == 0;
            assert sections.indexOfTab("Item Concentration") == 1;
            JPanel positions = (JPanel) sections.getComponentAt(1);
            JScrollPane scroll = (JScrollPane) ((java.awt.BorderLayout) positions.getLayout()).getLayoutComponent(java.awt.BorderLayout.CENTER);
            JTable table = (JTable) scroll.getViewport().getView();
            assert table.getRowCount() == detailed.exposure.size();
            assert table.getModel().getColumnClass(5) == Long.class;
            assert table.getModel().getColumnClass(7) == Double.class;
            table.getRowSorter().toggleSortOrder(5);
            view.render(disconnected);
            assert table.getRowCount() == 0;
            view.render(detailed);
            assert table.getRowCount() == detailed.exposure.size();
        });
        assert policy.total == 391844 && policy.cash == 64061;
        History.Stats stats = new History.Stats(trades, 0);
        assert stats.count == 2 && stats.cost == 1000 && stats.proceeds == 965;
        assert stats.net == -35 && stats.roi == 2.5 && stats.weightedRoi() == -3.5;
        assert new History.Stats(List.of(), 0).weightedRoi() == null;
        ProfitDashboard.Snapshot data = new ProfitDashboard.Snapshot(trades, before);
        assert data.profit == before.profit && data.profit[2] == -35;
        assert data.archived == 133255 && data.offers == 3;

        Trade review = trade(9, Trade.Phase.REVIEW, 12, 100, 3);
        review.dispatched = true;
        review.reason = OrphanRecovery.MISSING;
        Trade intent = trade(10, Trade.Phase.BUY_INTENT, 2, 500, 4);
        SlotBook pending = new SlotBook(List.of(review, intent), Map.of(review.id, "Missing"));
        assert pending.reserved == 2200 && pending.unresolved == 1200;
        assert pending.managedExposure == 0;
        assert new SlotBook(List.of(review, intent)).managedExposure == 1200;

        SwingUtilities.invokeAndWait(() -> {
            ProfitDashboard view = new ProfitDashboard();
            view.render(data, stats, 3600);
            view.balances(book, 103246, policy.cash);
            assert value(view, 0).equals("103,246");
            assert value(view, 1).equals("288,598");
            assert value(view, 2).equals("64,061");
            assert value(view, 3).equals("391,844");
            assert value(view, 4).equals("0") && value(view, 5).equals("133,255");
            view.balances(pending, -1, 0);
            assert value(view, 0).equals("—") && value(view, 3).equals("—");
            assert value(view, 4).equals("1,200");
            view.balances(book, Integer.MAX_VALUE, 0);
            assert value(view, 3).equals("2,147,772,245");
            DefaultTableModel model = History.readOnly("Purchases GP", "Weighted ROI %");
            JTable table = new JTable(model);
            ProfitDashboard.format(table, 1);
            model.addRow(new Object[] {0L, null});
            model.addRow(new Object[] {10L, 10.0});
            model.addRow(new Object[] {2L, 2.0});
            table.getRowSorter().toggleSortOrder(1);
            assert table.getValueAt(1, 1).equals(2.0);
            assert model.getColumnClass(0) == Long.class;
        });
        System.out.println("Capital, turnover, archived spend, pending reviews and weighted ROI passed");
    }
}
