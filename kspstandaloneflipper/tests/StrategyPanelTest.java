package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import javax.swing.SwingUtilities;

public final class StrategyPanelTest {
    public static void main(String[] args) throws Exception {
        var complete = StrategyStoreTest.book(48);
        var partial = StrategyStoreTest.book(6);
        StrategyPanel[] ui = new StrategyPanel[1];
        SwingUtilities.invokeAndWait(() -> ui[0] = new StrategyPanel());
        var panel = ui[0];
        panel.publish(partial);
        SwingUtilities.invokeAndWait(() -> {
            assert panel.model.getRowCount() == 1;
            assert panel.model.getValueAt(0, 4) == null;
            assert panel.model.getColumnClass(4) == Long.class;
        });
        panel.publish(complete);
        SwingUtilities.invokeAndWait(() -> {
            assert panel.model.getRowCount() == 2;
            assert panel.model.getValueAt(0, 7).equals(3);
            assert panel.model.getValueAt(0, 8).toString().contains("75%");
            panel.publish(partial);
            panel.close();
        });
        SwingUtilities.invokeAndWait(() -> { assert panel.model.getRowCount() == 2; });
    }
}
