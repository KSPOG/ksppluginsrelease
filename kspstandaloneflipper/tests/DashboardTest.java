package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.nio.file.Files;
import java.util.List;

import javax.swing.JTable;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableModel;

public final class DashboardTest {
    private static final long NOW = 1800000000000L;

    private static StandaloneFlipperMarket.Quote quote(int id, int low, int volume, long age) {
        return new StandaloneFlipperMarket.Quote(
                id,
                "Item " + id,
                false,
                1000,
                low,
                150,
                volume,
                NOW / 1000 - age,
                NOW / 1000,
                0,
                47,
                47,
                new MarketAnalysis(low, 150, 100, 150, 100, 150, volume, volume, -1, -1));
    }

    private static long waitFor(Trade t, StandaloneFlipperMarket.Quote q) {
        return SessionPolicy.restMillis(t, q, NOW, 900, 100, 10, 15, 5);
    }

    private static void waiting() {
        Trade t = new Trade(42, "Item", 10, 100, 150, 2);
        t.phase = Trade.Phase.BUYING;
        t.updated = NOW - 300000;
        StandaloneFlipperMarket.Quote q = quote(42, 100, 3000, 0);
        assert waitFor(t, q) == 240000;
        assert waitFor(t, quote(42, 100, 500, 0)) == 300000;
        assert waitFor(t, quote(42, 100, 99, 0)) == 0;
        assert waitFor(t, quote(42, 100, 3000, 901)) == 0;
        assert waitFor(t, quote(42, 90, 3000, 0)) == 0;
        assert waitFor(t, quote(41, 100, 3000, 0)) == 0;
        assert waitFor(t, null) == 0;
        t.purchased = 9;
        assert waitFor(t, q) == 0;
        t.phase = Trade.Phase.SELLING;
        t.sold = 4;
        assert waitFor(t, q) == 120000;
        t.updated = NOW - 800000;
        assert waitFor(t, q) == 85000;
        t.abortAt = NOW;
        assert waitFor(t, q) == 0;
        SessionPolicy.Rest rest = new SessionPolicy.Rest();
        rest.start(7L, 301, NOW, NOW + 85000);
        rest.offline(NOW + 5000, 5);
        assert rest.deadline == NOW + 85000;
        assert !rest.canReturn(8L, rest.deadline);
        assert rest.canReturn(7L, rest.deadline);
    }

    private static void session() throws Exception {
        Trade t = new Trade(42, "Item", 10, 100, 150, 2);
        t.created = NOW - 50000;
        t.updated = NOW;
        t.sessionStarted = NOW - 100000;
        t.elapsedSeconds = 99;
        t.phase = Trade.Phase.BUYING;
        StandaloneFlipperJournal journal =
                new StandaloneFlipperJournal(Files.createTempDirectory("resume"), "test");
        journal.save(t.snapshot());
        Trade restored = Trade.read(journal.load());
        assert restored.resumable(NOW + 3600000) && restored.elapsedSeconds == 99;
        assert !restored.resumable(NOW - 1);
        restored.sessionStarted = 0;
        assert !restored.resumable(NOW);
        restored.sessionStarted = t.sessionStarted;
        restored.phase = Trade.Phase.CANCELLED;
        assert !restored.resumable(NOW);
        t.phase = Trade.Phase.COMPLETE;
        t.purchased = t.sold = 10;
        t.cost = 1000;
        t.proceeds = 1100;
        Object[] metrics = History.metrics("Session", new History.Stats(List.of(t, restored), NOW));
        assert metrics[1].equals(1L) && metrics[2].equals(1L);
        assert metrics[4].equals(0L) && metrics[5].equals(0L);
        assert metrics[8].equals(100L) && metrics[10].equals(10.0);
    }

    private static void table() {
        assert SwingUtilities.isEventDispatchThread();
        MarketScan.Top top = new MarketScan.Top();
        for (int id = 50; id > 0; id--)
            top.add(
                    new MarketScan.Entry(
                            quote(id, 100, 3000, 0),
                            new MarketAnalysis.Prices(104, 146),
                            10,
                            100,
                            400,
                            id < 3 ? 100 : 10));
        MarketScan scan = top.snapshot(NOW, 60, 50, "");
        assert scan.entries.size() == 25
                && scan.best().quote.id == 1
                && scan.entries.get(24).quote.id == 25;
        assert scan.best().row()[2].equals(104) && scan.best().row()[6].equals(100L);
        top.add(
                new MarketScan.Entry(
                        quote(51, 100, 3000, 0),
                        new MarketAnalysis.Prices(101, 149),
                        3,
                        9,
                        90,
                        200));
        assert scan.best().quote.id == 1 && top.snapshot(NOW, 61, 51, "").best().quote.id == 51;
        DefaultTableModel model = History.readOnly("Item", "ID");
        JTable table = new JTable(model);
        table.setAutoCreateRowSorter(true);
        model.addRow(new Object[] {"B", 10});
        model.addRow(new Object[] {"A", 2});
        table.getRowSorter().toggleSortOrder(1);
        assert table.getValueAt(0, 1).equals(2) && !table.isCellEditable(0, 1);
        model.setRowCount(0);
        model.addRow(new Object[] {"C", 5});
        assert table.getValueAt(0, 1).equals(5);
    }

    public static void main(String[] args) throws Exception {
        waiting();
        session();
        SwingUtilities.invokeAndWait(DashboardTest::table);
        System.out.println(
                "Market-aware waiting, session recovery, dashboard metrics and opportunity sorting"
                    + " passed");
    }
}
