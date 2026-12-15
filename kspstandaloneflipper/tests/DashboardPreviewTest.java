package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import net.runelite.client.ui.laf.RuneLiteLAF;

/** Paint the production dashboard on the EDT using deterministic, synthetic records only. */
public final class DashboardPreviewTest {
    private static void layout(Container root) {
        if (root instanceof JScrollPane) {
            JScrollPane scroll = (JScrollPane) root;
            Component view = scroll.getViewport().getView();
            if (view instanceof JTable && scroll.getColumnHeader() == null)
                scroll.setColumnHeaderView(((JTable) view).getTableHeader());
        }
        root.doLayout();
        for (Component child : root.getComponents()) if (child instanceof Container) layout((Container) child);
    }

    private static Object field(History h, String name) throws ReflectiveOperationException {
        var f = History.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(h);
    }

    private static void capture(JPanel root, String file) throws Exception {
        layout(root);
        BufferedImage image = new BufferedImage(root.getWidth(), root.getHeight(), BufferedImage.TYPE_INT_RGB);
        var graphics = image.createGraphics();
        try {
            root.printAll(graphics);
        } finally {
            graphics.dispose();
        }
        String out = System.getProperty("preview.dir");
        if (out != null) ImageIO.write(image, "png", Path.of(out, file).toFile());
    }

    private static void render() throws Exception {
        assert RuneLiteLAF.setup();
        History history = new History();
        JPanel root = history.content();
        root.setSize(1280, 720);
        long now = 1797098400000L;
        var trades = new ArrayList<Trade>();
        for (int i = 0; i < 24; i++) {
            Trade t = new Trade(558, "Mind rune", 1000, 5, 6, 0);
            t.created = now - (24 - i) * 1800000;
            t.updated = t.created + 600000;
            t.phase = Trade.Phase.COMPLETE;
            t.openingCapital = 450000;
            t.purchased = t.sold = 1000;
            t.cost = 5000;
            t.estimatedMinutes = 10;
            t.estimatedNet = 900;
            t.proceeds = t.saleValue = i % 5 == 2 ? 4500 : 6000;
            t.membershipKnown = true;
            trades.add(t);
        }
        Trade live = new Trade(554, "Fire rune", 5000, 5, 6, 0);
        live.created = live.updated = now;
        live.phase = Trade.Phase.BUYING;
        trades.add(live);
        var session = new History.Stats(trades, now - 7200000);
        var lifetime = new History.Stats(trades, 0);
        ProfitDashboard view = (ProfitDashboard) field(history, "profits");
        view.render(new ProfitDashboard.Snapshot(trades), session, 7200);
        view.balances(new SlotBook(trades), 491500, 439850);
        History.refreshRows((DefaultTableModel) field(history, "periods"),
                History.periods(trades, session, lifetime, now));
        JTabbedPane tabs = (JTabbedPane) ((BorderLayout) root.getLayout()).getLayoutComponent(BorderLayout.CENTER);
        assert tabs.getTabPlacement() == JTabbedPane.LEFT;
        assert tabs.getTabLayoutPolicy() == JTabbedPane.SCROLL_TAB_LAYOUT;
        assert tabs.indexOfTab("Overview and Performance") == 0;
        assert tabs.getTabCount() == 16 && tabs.indexOfTab("Research Lab") == 7;
        assert tabs.indexOfTab("Settings") == 2;
        assert tabs.indexOfTab("Risk Management") == 14;
        assert tabs.indexOfTab("Activity & Logs") == 15;
        assert tabs.getComponentAt(14) == history.research.riskManagementView();
        assert SwingUtilities.isDescendingFrom(history.research.limit, history.research.riskManagementView());
        assert SwingUtilities.isDescendingFrom(history.research.saved, history.research.riskManagementView());
        tabs.setSelectedIndex(2);
        capture(root, "settings.png");
        tabs.setSelectedIndex(14);
        capture(root, "risk-management.png");
        History.ActivityView activity = (History.ActivityView) tabs.getComponentAt(15);
        PresentationSnapshot observed = new PresentationSnapshot(true, 3661, 1000, 900, 100, 25, 50, 25, 1, 2, 0, "Ready", List.of(), 100, 0, "10%", 12, "Connected", "Verified", "Ready", "");
        activity.render(observed);
        var eventField = History.ActivityView.class.getDeclaredField("events");
        eventField.setAccessible(true);
        DefaultTableModel eventRows = (DefaultTableModel) eventField.get(activity);
        assert eventRows.getRowCount() == 5;
        activity.render(observed);
        assert eventRows.getRowCount() == 5;
        assert !eventRows.isCellEditable(0, 2);
        tabs.setSelectedIndex(15);
        capture(root, "activity-and-logs.png");
        activity.render(PresentationSnapshot.unavailable(0, "Disconnected"));
        assert eventRows.getRowCount() == 0;
        activity.render(observed);
        assert eventRows.getRowCount() == 5;
        assert tabs.indexOfTab("Market Intelligence") == 12;
        assert tabs.indexOfTab("Paper Trading") == 13;
        assert tabs.getComponentAt(12) == history.research.marketIntelligenceView();
        assert tabs.getComponentAt(13) == history.research.paperTradingView();
        tabs.setSelectedIndex(12);
        capture(root, "market-intelligence.png");
        tabs.setSelectedIndex(13);
        capture(root, "paper-trading.png");
        assert tabs.indexOfTab("Portfolio") == 11;
        History.PortfolioView portfolio = (History.PortfolioView) tabs.getComponentAt(11);
        portfolio.render(new PresentationSnapshot(true, 3661, 1000, 900, 100, 25, 50, 25, 1, 2, 0, "Ready", List.of(), 100, 0, "10%", 12, "Connected", "Verified", "Ready", ""));
        tabs.setSelectedIndex(11);
        capture(root, "portfolio.png");
        portfolio.render(PresentationSnapshot.unavailable(0, "Disconnected"));
        assert tabs.indexOfTab("Performance Analytics") == 10;
        History.PerformanceView analytics = (History.PerformanceView) tabs.getComponentAt(10);
        analytics.render(History.PerformanceView.build(trades, now));
        tabs.setSelectedIndex(10);
        capture(root, "performance-analytics.png");
        assert tabs.indexOfTab("System Health") == 8;
        assert tabs.indexOfTab("Hold & Recover") == 9;
        JTabbedPane recoveryViews = (JTabbedPane) tabs.getComponentAt(9);
        assert recoveryViews.getTabCount() == 2;
        assert recoveryViews.indexOfTab("Parked Positions") == 0;
        assert recoveryViews.indexOfTab("Recovery History") == 1;
        RecoveryPanel recovery = (RecoveryPanel) recoveryViews.getComponentAt(0);
        RecoveryPanel.JournalView recoveryJournal = (RecoveryPanel.JournalView) recoveryViews.getComponentAt(1);
        recoveryJournal.render(RecoveryPanel.historyRows(trades));
        tabs.setSelectedIndex(9);
        recoveryViews.setSelectedIndex(1);
        capture(root, "recovery-history.png");
        recoveryViews.setSelectedIndex(0);
        recovery.render(PresentationSnapshot.unavailable(0, "Disconnected"));
        assert recovery.rowCount() == 0;
        tabs.setSelectedIndex(9);
        capture(root, "hold-recover.png");
        SystemHealthPanel health = (SystemHealthPanel) tabs.getComponentAt(8);
        health.render(new PresentationSnapshot(true, 3661, 1000, 900, 100, 25, 50, 25, 1, 2, 0, "Ready", List.of(), 100, 0, "10%", 12, "Connected", "Verified", "Ready", ""));
        assert health.valueAt(1).equals("01:01:01");
        assert health.valueAt(2).equals("Verified");
        assert health.valueAt(5).equals("12 seconds");
        assert health.valueAt(8).equals("None reported");
        tabs.setSelectedIndex(8);
        capture(root, "system-health.png");
        health.render(PresentationSnapshot.unavailable(3662, "Disconnected"));
        assert health.valueAt(2).equals(PresentationSnapshot.UNAVAILABLE);
        assert health.valueAt(6).equals(PresentationSnapshot.UNAVAILABLE);
        assert health.valueAt(7).equals(PresentationSnapshot.UNAVAILABLE);
        assert health.valueAt(8).equals(PresentationSnapshot.UNAVAILABLE);
        tabs.setSelectedIndex(0);
        capture(root, "performance-v3.png");
        tabs.setSelectedIndex(tabs.indexOfTab("Trading Decisions"));
        var policy = new AdaptivePolicy(new StandaloneFlipperConfig() {}, new SlotBook(trades),
                491500, new Ranking(trades), now);
        List<Object[]> rows = policy.decisions(MarketScan.EMPTY, 25000);
        rows.add(new Object[]{"Journal integrity", "Verified / 121 records",
                "Account and checksum verified at startup and commit. Previous backup is inspection only."});
        rows.add(new Object[]{"Capital utilization", "4.8%", "Managed exposure / (inventory GP + managed exposure)"});
        History.refreshRows((DefaultTableModel) field(history, "effective"), rows.toArray(Object[][]::new));
        capture(root, "decisions-v3.png");
        tabs.setSelectedIndex(tabs.indexOfTab("Research Lab"));
        ResearchPanel research = history.research;
        var dataSet = new AutoResearch.Dataset();
        String[] names = {"Mind rune", "Fire rune", "Chaos rune", "Coal", "Oak logs",
                "Gold ore", "Air rune", "Maple logs", "Bow string", "Nature rune", "Cannonball", "Flax"};
        int[] ids = {558, 554, 562, 453, 1521, 444, 556, 1517, 1777, 561, 2, 1779};
        for (int step = 0; step < 15; step++) {
            long time = now - (14 - step) * 60000L;
            var quotes = new ArrayList<StandaloneFlipperMarket.Quote>();
            for (int i = 0; i < ids.length; i++) {
                int low = 5 + i * 7 + (step + i) % 3;
                quotes.add(new StandaloneFlipperMarket.Quote(ids[i], names[i], i >= 10, 1000,
                        low, low + 2 + i % 4, (i + 1) * 3600, time/1000, time/1000, 0, 0, 0));
            }
            dataSet.sample(quotes, time);
        }
        research.discovery.render(new AutoResearch.Snapshot("12 profiles • 180 observations • Simulated data",
                dataSet), new Ranking(trades), "Preview");
        assert research.discovery.table.getRowCount() == 12;
        capture(root, "automatic-research-v39.png");
        for (Component row : ((JPanel) ((BorderLayout) research.getLayout())
                .getLayoutComponent(BorderLayout.NORTH)).getComponents()) {
            if (row instanceof JPanel) for (Component input : ((JPanel) row).getComponents())
                if (input instanceof JTextField && "558".equals(((JTextField) input).getText()))
                    ((JTextField) input).setText("558,554,562");
        }
        ((JTabbedPane) ((BorderLayout) research.getLayout()).getLayoutComponent(BorderLayout.CENTER))
                .setSelectedIndex(1);
        Research.Report data = new Research.Report();
        data.settlements(trades, 558);
        for (int i = 0; i < 24; i++) {
            data.utilization.add(15L + (i * 13) % 70);
            data.managed.add(500000L + i * 700 - (i % 5 == 2 ? 1500 : 0));
        }
        research.charts.report = data;
        research.state.setText("Snapshot ready");
        root.setSize(1280, 900);
        capture(root, "research-v35.png");
        history.close();
    }

    public static void main(String[] args) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try { render(); } catch (Exception e) { throw new AssertionError(e); }
        });
        System.out.println("Full dashboard layout and three RuneLite look-and-feel views passed");
    }
}
