package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.nio.file.Files;
import java.util.concurrent.TimeUnit;
import javax.swing.SwingUtilities;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ResearchSettingsLifecycleTest.open;

public final class ResearchDraftTest {
    private static void flush(Research r) throws Exception {
        r.settings.remember(r.settings.inputs()).get(5, TimeUnit.SECONDS);
    }

    public static void main(String[] args) throws Exception {
        var journal = new StandaloneFlipperJournal(Files.createTempDirectory("draft"), "Player");
        var r = new Research();
        r.restore(journal);
        var p = open(r);
        p.publishSettings(10000, new Concentration(35, 70), "Restored");
        SwingUtilities.invokeAndWait(() -> {
            assert p.limit.getText().equals("10000") && p.perGroup.getText().equals("70");
            p.limit.setText("");
            p.perItem.setText("23");
            p.item.setText("558,554,562");
            p.cash.setText("123456");
            p.cash.postActionEvent();
        });
        p.publishInventory(450762);
        p.publishSettings(12000, new Concentration(40, 80), "Updated");
        SwingUtilities.invokeAndWait(() -> {
            assert p.limit.getText().isEmpty() && p.perItem.getText().equals("23");
            assert p.perGroup.getText().equals("80");
            assert p.cash.getText().equals("123456");
            p.item.setText("554,562");
            p.close();
        });
        flush(r);
        r.restore(journal);
        var next = open(r);
        next.publishInventory(441762);
        SwingUtilities.invokeAndWait(() -> {
            assert next.cash.getText().equals("123456") && next.item.getText().equals("554,562");
            next.cash.getActionMap().get("inventory").actionPerformed(null);
            assert next.cash.getText().equals("441762");
            next.item.setText("554,");
            next.close();
        });
        flush(r);
        r.restore(journal);
        var last = open(r);
        SwingUtilities.invokeAndWait(() -> {
            assert last.cash.getText().isEmpty() && last.item.getText().equals("554,562");
        });
        last.publishInventory(450762);
        SwingUtilities.invokeAndWait(() -> {
            assert last.cash.getText().equals("450762");
            last.close();
        });
    }
}
