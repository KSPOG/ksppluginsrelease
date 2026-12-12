package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import javax.swing.SwingUtilities;

public final class ResearchControlsTest {
    public static void main(String[] args) throws Exception {
        var panels = new ResearchPanel[1];
        SwingUtilities.invokeAndWait(() -> panels[0] = new ResearchPanel());
        var panel = panels[0];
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
