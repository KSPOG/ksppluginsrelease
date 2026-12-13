package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.nio.file.Files;
import java.util.concurrent.TimeUnit;
import javax.swing.SwingUtilities;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ResearchSettingsLifecycleTest.*;

public final class SettingsIsolationTest {
    public static void main(String[] args) throws Exception {
        var dir = Files.createTempDirectory("settings");
        var journal = new StandaloneFlipperJournal(dir, "Player");
        journal.dailyLimit(10000);
        var r = new Research();
        r.restore(journal);
        r.settings.remember(new ResearchSettings.Inputs(new int[]{554}, 1234)).get(5, TimeUnit.SECONDS);
        var other = new Research();
        other.restore(new StandaloneFlipperJournal(dir, "Another"));
        assert other.lossLimit == 0 && other.settings.inputs().manualGp == 0;
        assert other.settings.inputs().ids.equals("558");
        var stale = open(r);
        journal.dailyLimit(5000);
        SwingUtilities.invokeAndWait(() -> {
            stale.confirmRisk(limit(0));
            stale.close();
        });
        settle(r);
        assert r.paused() && r.lossLimit == -1 && journal.dailyLimit() == 5000;
        try (var files = Files.list(dir)) {
            Files.writeString(files.filter(f -> f.toString().endsWith(".risk")).findFirst().orElseThrow(), "broken");
        }
        r.restore(journal);
        assert !r.verifyEntry() && r.paused();
        var bad = open(r);
        SwingUtilities.invokeAndWait(() -> {
            assert bad.limit.getText().isEmpty();
            bad.close();
        });
        assert other.verifyEntry();
    }
}
