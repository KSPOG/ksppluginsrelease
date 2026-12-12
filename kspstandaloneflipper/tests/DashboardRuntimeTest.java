package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import net.runelite.client.ui.laf.RuneLiteLAF;

public final class DashboardRuntimeTest {
    private static Trade result(long time, long opening, int net) {
        Trade t = new Trade(42, "Test", 10, 100, 150, 0);
        t.created = t.sessionStarted = 1000;
        t.updated = time;
        t.openingCapital = opening;
        t.elapsedSeconds = (time - 1000) / 1000;
        t.phase = Trade.Phase.COMPLETE;
        t.sold = t.purchased = 10;
        t.cost = 1000;
        t.proceeds = t.saleValue = 1000 + net;
        return t;
    }

    private static void accounting() {
        Trade a = result(10000, 0, 20);
        Trade b = result(20000, 5000, -50);
        Trade c = result(30000, 0, 30);
        Trade d = result(40000, 3000, 40);
        List<Trade> trades = List.of(d, c, b, a);
        ProfitDashboard.Snapshot data = new ProfitDashboard.Snapshot(trades);
        assert Arrays.equals(data.capital, new long[] {5000, 4950, 4980, 5020});
        assert Arrays.equals(data.profit, new long[] {0, 20, -30, 0, 40});
        assert new Ranking(trades).growthLabel().equals("+20 GP (+0.40%)");
        Trade buy = new Trade(8, "Buy", 10, 100, 150, 1);
        buy.phase = Trade.Phase.BUYING;
        buy.terminal = "CANCELLED_BUY";
        assert ProfitDashboard.estimate(buy) == null;
        buy.purchased = 2;
        buy.cost = 200;
        ProfitDashboard.Snapshot next = new ProfitDashboard.Snapshot(List.of(d, c, b, a, buy), data);
        assert next.estimated == 94 && next.profit == data.profit && next.capital == data.capital;
        assert new ProfitDashboard.Snapshot(List.of(d, c, b, a, result(50000, 5000, 10)), next)
                .profit.length == 6;
        buy.sessionStarted = buy.created = 1000;
        buy.updated = 15000;
        buy.elapsedSeconds = 14;
        assert StandaloneFlipperScript.sessionSeconds(trades, buy, 50000) == 39;
        d.sessionStarted = 100;
        c.elapsedSeconds = 10000;
        assert StandaloneFlipperScript.sessionSeconds(trades, buy, 50000) == 19;
    }

    private static void tables() {
        DefaultTableModel m = History.readOnly("ID","Est. profit (GP)");
        JTable table = new JTable(m);
        ProfitDashboard.format(table,1);
        table.getRowSorter().toggleSortOrder(1);
        History.refreshRows(m,new Object[][] {{12,null},{5,1000L},{1,90L}});
        assert table.getValueAt(1,1).equals(90L);
        History.refreshRows(m,new Object[0][]);
        History.refreshRows(m,new Object[][] {{3,100L},{12,null},{2,-5L}});
        assert table.getValueAt(1,1).equals(-5L);
        table.getRowSorter().toggleSortOrder(0);
        assert table.getValueAt(2,0).equals(12);
        assert History.compareNumbers(9007199254740992L,9007199254740993L)<0;
        ProfitDashboard view = new ProfitDashboard();
        History.Stats session = new History.Stats(List.of(result(10000,5000,100)),0);
        JLabel label = (JLabel)((JPanel)view.header.getComponent(1)).getComponent(1);
        view.rate(session,1800);
        assert label.getText().equals("+200");
        view.rate(session,3600);
        assert label.getText().equals("+100");
    }

    public static void main(String[] args) throws Exception {
        accounting();
        History h = new History();
        AtomicInteger paints = new AtomicInteger();
        SwingUtilities.invokeAndWait(() -> {
            boolean installed = RuneLiteLAF.setup();
            assert installed;
            assert UIManager.getLookAndFeel() instanceof RuneLiteLAF;
            tables();
            h.post(paints::incrementAndGet);
            h.dismiss();
            assert h.dismissed();
            h.post(paints::incrementAndGet);
        });
        SwingUtilities.invokeAndWait(() -> {
            assert paints.get() == 0;
            h.close();
            assert !h.dismissed();
            h.post(paints::incrementAndGet);
        });
        SwingUtilities.invokeAndWait(() -> { assert paints.get() == 1; });
        ProfitDashboardTest.main(args);
        System.out.println("Verified RuneLiteLAF, dismissal, sorting, terminal buys and runtime checkpoints");
    }
}
