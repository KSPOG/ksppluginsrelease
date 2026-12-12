package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.List;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;

public final class ProfitDashboardTest {
    private static Trade settled(long time, long net) {
        Trade t = new Trade(42, "Item", 10, 100, 150, 0);
        t.phase = Trade.Phase.COMPLETE;
        t.cost = 1000;
        t.purchased = t.sold = 10;
        t.proceeds = t.saleValue = t.cost + net;
        t.updated = time;
        return t;
    }

    private static void layout(Container c) {
        c.doLayout();
        for (Component child : c.getComponents())
            if (child instanceof Container) layout((Container) child);
    }

    private static void ui(ProfitDashboard.Snapshot data, History.Stats session) {
        ProfitDashboard view = new ProfitDashboard();
        view.render(new ProfitDashboard.Snapshot(List.of()), new History.Stats(List.of(), 0), 0);
        view.render(data, session, 1800);
        assert ((JLabel) ((JPanel) view.header.getComponent(1)).getComponent(1))
                .getText()
                .equals("+2,400");
        JPanel root = new JPanel(new BorderLayout());
        root.add(view.header, BorderLayout.NORTH);
        root.add(view.charts);
        root.setSize(1100, 355);
        layout(root);
        BufferedImage image = new BufferedImage(1100, 355, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        try {
            root.paint(g);
        } finally {
            g.dispose();
        }
        DefaultTableModel m = History.readOnly("Est. profit (GP)");
        JTable table = new JTable(m);
        ProfitDashboard.format(table, 0);
        History.refreshRows(m, new Object[][] {{null}, {10000L}, {200L}, {-1200L}});
        table.getRowSorter().toggleSortOrder(0);
        assert table.getValueAt(0, 0) == null;
        assert table.getValueAt(2, 0).equals(200L);
        JLabel cell = (JLabel) table.prepareRenderer(table.getCellRenderer(1, 0), 1, 0);
        assert cell.getText().equals("-1,200")
                && cell.getForeground().getRed() > cell.getForeground().getGreen();
        cell = (JLabel) table.prepareRenderer(table.getCellRenderer(3, 0), 3, 0);
        assert cell.getText().equals("+10,000")
                && cell.getForeground().getGreen() > cell.getForeground().getRed();
        m.setValueAt(50L, 1, 0);
        assert table.getValueAt(2, 0).equals(50L);
    }

    public static void main(String[] args) throws Exception {
        assert ProfitDashboard.compareDecision("900 GP", "10000 GP") < 0;
        assert ProfitDashboard.compareDecision("30 min", "Manual") < 0;
        Trade later = settled(200, 1200), earlier = settled(100, -100);
        later.openingCapital = 50000;
        Trade active = new Trade(7, "Open", 10, 100, 150, 1);
        assert ProfitDashboard.estimate(active) == null;
        active.phase = Trade.Phase.BUYING;
        active.purchased = 4;
        active.cost = 390;
        assert ProfitDashboard.estimate(active) == 480;
        active.phase = Trade.Phase.COLLECT_BUY;
        assert ProfitDashboard.estimate(active) == 198;
        active.phase = Trade.Phase.SELLING;
        active.soldBefore = 1;
        active.sold = 3;
        active.proceeds = 145;
        assert ProfitDashboard.estimate(active) == 196;
        active.phase = Trade.Phase.COLLECT_SELL;
        assert ProfitDashboard.estimate(active) == 196;
        Trade review = settled(300, 900);
        review.phase = Trade.Phase.REVIEW;
        List<Trade> trades = List.of(later, earlier, active, review);
        ProfitDashboard.Snapshot data = new ProfitDashboard.Snapshot(trades);
        assert java.util.Arrays.equals(data.profit, new long[] {0, -100, 1100});
        assert java.util.Arrays.equals(data.capital, new long[] {50000, 49900, 51100});
        assert data.estimated == 196 && data.offers == 1;
        assert new ProfitDashboard.Snapshot(List.of(earlier)).capital.length == 1;
        assert ProfitDashboard.number(12345.678, true).equals("+12,345.68");
        History.Stats session = new History.Stats(trades, 150);
        assert session.count == 1 && session.wins == 1 && session.net == 1200;
        SwingUtilities.invokeAndWait(() -> ui(data, session));
        System.out.println(
                "Settlement charts, session rates, pending fills, Swing painting and numeric"
                    + " sorting passed");
    }
}
