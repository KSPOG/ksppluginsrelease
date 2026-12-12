package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.*;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableModel;

public final class ExecutionWindowTest {
    private static Trade settled(int i, int minutes) {
        Trade t = new Trade(558, "Mind rune", 100, 5, 6, 0);
        t.phase = Trade.Phase.COMPLETE;
        t.created = 1000000L + i * 86400000L;
        t.dispatched = true;
        t.boughtAt = t.created + (i < 20 ? 30000 : 1000);
        t.buySettledAt = t.created + 60000;
        t.updated = t.created + minutes * 60000L;
        t.estimatedMinutes = 10;
        t.estimatedNet = 100;
        t.purchased = t.sold = 100;
        t.cost = 500;
        t.proceeds = 600;
        return t;
    }

    public static void main(String[] args) throws Exception {
        List<Trade> trades = new ArrayList<>();
        for (int i = 0; i < 150; i++) trades.add(settled(i, i < 120 || i == 149 ? 100 : 5));
        assert new Ranking(trades).cycleFactor(558) < 1;
        FillEvidence evidence = new FillEvidence();
        Collections.reverse(trades);
        trades.forEach(evidence::add);
        assert evidence.describe().contains("median 1.0 s / p90 1 s (n=128)");
        trades.get(1).recovered = true;
        assert new Ranking(trades.subList(0, 3)).cycleFactor(558) == 1;
        SwingUtilities.invokeAndWait(() -> {
            var cache = new History.TradeRows();
            var model = new DefaultTableModel(0, History.row(trades.get(0)).length);
            var original = List.copyOf(trades);
            cache.refresh(model, original);
            Object stamp = model.getValueAt(0, 0);
            trades.set(1, settled(300, 10));
            cache.refresh(model, List.copyOf(trades));
            assert model.getValueAt(0, 0) == stamp;
            assert model.getValueAt(1, 0).equals(History.row(trades.get(1))[0]);
            cache.refresh(model, List.of());
            assert model.getRowCount() == 0;
        });
    }
}
