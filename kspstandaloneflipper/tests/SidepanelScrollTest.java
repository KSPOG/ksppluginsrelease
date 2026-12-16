package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.awt.Rectangle;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.text.DefaultCaret;

public final class SidepanelScrollTest {
    private static final class TrackingArea extends JTextArea {
        int scrollRequests;
        @Override public void scrollRectToVisible(Rectangle rect) {
            scrollRequests++;
            super.scrollRectToVisible(rect);
        }
    }

    public static void main(String[] args) throws Exception {
        TrackingArea[] areas = new TrackingArea[1];
        SwingUtilities.invokeAndWait(() -> {
            TrackingArea area = new TrackingArea();
            areas[0] = area;
            StandaloneFlipperPanel.configurePassiveText(area);
            assert ((DefaultCaret) area.getCaret()).getUpdatePolicy() == DefaultCaret.NEVER_UPDATE;
            StandaloneFlipperPanel.set(area, "Runtime: 00:01\nFirst event");
        });
        SwingUtilities.invokeAndWait(() -> {
            TrackingArea area = areas[0];
            area.setCaretPosition(4);
        });
        SwingUtilities.invokeAndWait(() -> {
            TrackingArea area = areas[0];
            area.scrollRequests = 0;
            StandaloneFlipperPanel.set(area, "Runtime: 00:02\nSecond event");
            assert area.getCaretPosition() == 4;
            assert area.getText().contains("Second event");
        });
        SwingUtilities.invokeAndWait(() -> {
            assert areas[0].scrollRequests == 0 : "Periodic refresh requested scrolling";
        });
    }
}
