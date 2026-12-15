package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import javax.swing.SwingUtilities;

public final class ResearchControlsTest {
    public static void main(String[] args) throws Exception {
        var panels = new ResearchPanel[1];
        SwingUtilities.invokeAndWait(() -> panels[0] = new ResearchPanel());
        var panel = panels[0];
        Object[][] market = {{558, "Mind rune", "F2P", 3L, 2.0, 100.0, 100.0, null, 1000L, 2000L}};
        Object[][] paper = {{"BALANCED", 1000L, 1000L, 0L, 0L, 0L, 0L, 0L, 0L, null, 0.0, 0L}};
        assert panel.marketObservationRows(null).length == 0;
        assert panel.marketObservationRows(null) == panel.marketObservationRows(null);
        panel.publishDedicatedViews("Observed feed", "Virtual experiment", paper, market);
        var paperTabs = (javax.swing.JTabbedPane) ((java.awt.BorderLayout) panel.paperTradingView().getLayout()).getLayoutComponent(java.awt.BorderLayout.CENTER);
        var marketTabs = (javax.swing.JTabbedPane) ((java.awt.BorderLayout) panel.marketIntelligenceView().getLayout()).getLayoutComponent(java.awt.BorderLayout.CENTER);
        var paperTable = (javax.swing.JTable) ((javax.swing.JScrollPane) paperTabs.getComponentAt(0)).getViewport().getView();
        var marketTable = (javax.swing.JTable) ((javax.swing.JScrollPane) marketTabs.getComponentAt(0)).getViewport().getView();
        SwingUtilities.invokeAndWait(() -> {
            assert paperTable.getRowCount() == 1 && marketTable.getRowCount() == 1;
            assert paperTable.getValueAt(0, 1).equals(1000L);
            assert marketTable.getValueAt(0, 7) == null;
            assert marketTable.getColumnClass(9) == Long.class;
            assert !paperTable.isCellEditable(0, 1);
        });
        panel.publishDedicatedViews(null, null, null, null);
        SwingUtilities.invokeAndWait(() -> {
            assert paperTable.getRowCount() == 0 && marketTable.getRowCount() == 0;
        });
        panel.publishSettings(500, new Concentration(10, 25), "UTC net 0");
        SwingUtilities.invokeAndWait(() -> {
            assert panel.limit.getText().equals("500") && panel.perGroup.getText().equals("25");
            assert panel.perItem.getText().equals("10");
            panel.limit.setText("123");
        });
        panel.publishSettings(500, null, "paused");
        SwingUtilities.invokeAndWait(() -> {
            assert panel.limit.getText().equals("123") && panel.saved.getText().contains("paused");
            panel.close();
        });
        panel.publishSettings(0, Concentration.OFF, "reset");
        SwingUtilities.invokeAndWait(() -> { assert panel.saved.getText().contains("paused"); });
    }
}
