package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.nio.file.Files;
import javax.swing.SwingUtilities;

public final class ResearchSettingsLifecycleTest {
    static ResearchPanel open(Research r) throws Exception {
        ResearchPanel[] panel = new ResearchPanel[1];
        SwingUtilities.invokeAndWait(() -> panel[0] = new ResearchPanel());
        panel[0].bind(r.settings);
        panel[0].publishSettings(r.lossLimit, r.caps, r.limitStatus());
        SwingUtilities.invokeAndWait(() -> {});
        return panel[0];
    }

    static void settle(Research r) throws Exception {
        assert r.paused() && !r.verifyEntry();
        long deadline = System.nanoTime() + 5_000_000_000L;
        while (!r.settings.consume(r)) {
            if (System.nanoTime() > deadline) throw new AssertionError("Save stalled");
            Thread.sleep(5);
        }
        assert !r.settings.savingRisk();
    }

    static ResearchPanel.Request limit(int amount) {
        return new ResearchPanel.Request(ResearchPanel.Action.LIMIT, new int[0], 1, amount, null, true);
    }

    public static void main(String[] args) throws Exception {
        var dir = Files.createTempDirectory("limits").resolve("new");
        var journal = new StandaloneFlipperJournal(dir, "Player");
        var r = new Research();
        r.restore(journal);
        var first = open(r);
        SwingUtilities.invokeAndWait(() -> {
            assert first.limit.getText().equals("0");
            first.limit.setText("10000");
            first.confirmRisk(limit(10000));
            first.close();
        });
        settle(r);
        assert journal.dailyLimit() == 10000;
        var second = open(r);
        SwingUtilities.invokeAndWait(() -> {
            assert second.limit.getText().equals("10000");
            second.confirmRisk(new ResearchPanel.Request(ResearchPanel.Action.CAPS, new int[0],
                    1, 0, new Concentration(35, 70), true));
            second.close();
        });
        settle(r);
        var reload = new Research();
        reload.restore(new StandaloneFlipperJournal(dir, "Player"));
        reload.dailyNet = -10000;
        assert reload.paused() && !reload.verifyEntry();
        var third = open(reload);
        SwingUtilities.invokeAndWait(() -> {
            assert third.limit.getText().equals("10000");
            assert third.perGroup.getText().equals("70") && third.perItem.getText().equals("35");
            third.limit.setText("0");
            third.close();
        });
        assert journal.dailyLimit() == 10000;
        var fourth = open(reload);
        SwingUtilities.invokeAndWait(() -> {
            fourth.confirmRisk(limit(0));
            fourth.close();
        });
        settle(reload);
        assert journal.dailyLimit() == 0 && reload.verifyEntry();
    }
}
