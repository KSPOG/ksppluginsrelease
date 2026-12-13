package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.awt.Component;
import java.awt.Container;
import javax.swing.*;

public final class VirtualGpTest {
    private static JButton find(Container parent, String label) {
        for (Component child : parent.getComponents()) {
            if (child instanceof JButton && label.equals(((JButton) child).getText())) return (JButton) child;
            if (child instanceof Container) {
                JButton result = find((Container) child, label);
                if (result != null) return result;
            }
        }
        return null;
    }

    public static void main(String[] args) throws Exception {
        ResearchPanel[] ui = new ResearchPanel[1];
        SwingUtilities.invokeAndWait(() -> ui[0] = new ResearchPanel());
        ResearchPanel panel = ui[0];
        SwingUtilities.invokeAndWait(() -> {
            assert panel.cash.getText().isEmpty();
            find(panel, "Start paper").doClick(0);
            assert panel.pending.get() == null;
        });
        panel.publishInventory(450762);
        SwingUtilities.invokeAndWait(() -> {
            assert panel.cash.getText().equals("450762");
            find(panel, "Start paper").doClick(0);
            var request = panel.pending.getAndSet(null);
            assert request.followsInventory && request.cash == 450762;
        });
        panel.publishInventory(441762);
        SwingUtilities.invokeAndWait(() -> {
            assert panel.cash.getText().equals("441762");
            panel.publishInventory(1); // queued update must yield to a subsequent edit
            panel.cash.setText("123456");
        });
        panel.publishInventory(-1);
        SwingUtilities.invokeAndWait(() -> {
            assert panel.cash.getText().equals("123456");
            find(panel, "Start paper").doClick(0);
            var manual = panel.pending.getAndSet(null);
            assert !manual.followsInventory && manual.cash == 123456;
            panel.cash.getActionMap().get("inventory").actionPerformed(null);
            assert panel.cash.getText().isEmpty();
        });
        panel.publishInventory(0);
        SwingUtilities.invokeAndWait(() -> {
            assert panel.cash.getText().equals("0");
            find(panel, "Start paper").doClick(0);
            assert panel.pending.get() == null;
        });
        panel.publishInventory(Integer.MAX_VALUE);
        SwingUtilities.invokeAndWait(() -> {
            assert panel.cash.getText().equals("2147483647");
            panel.close();
        });
        panel.publishInventory(200);
        SwingUtilities.invokeAndWait(() -> { assert panel.cash.getText().equals("2147483647"); });
    }
}
