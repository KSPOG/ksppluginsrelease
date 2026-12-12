package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.io.IOException;
import java.nio.file.Files;
import java.util.Properties;

public final class FundingAuditTest {
    public static void main(String[] args) throws Exception {
        var dir = Files.createTempDirectory("funding");
        var journal = new StandaloneFlipperJournal(dir, "Player");
        var other = new StandaloneFlipperJournal(dir, "Player");
        journal.dailyLimit(800);
        var r = new Research();
        r.restore(journal);
        assert r.lossLimit == 800 && r.verifyEntry();
        var w = new SessionPolicy.Withdrawal(100, 800, 700, 5000);
        var pending = w.snapshot("BANK_PENDING");
        journal.save(pending);
        other.dailyLimit(300);
        assert !r.verifyEntry() && r.paused();
        var wrong = w.snapshot("BANK_CONFIRMED");
        wrong.setProperty("amount", "800");
        for (Properties row : new Properties[]{wrong, new Trade(42, "Test", 1, 1, 2, 0).snapshot()}) {
            try {
                journal.save(row, pending);
                throw new AssertionError("Overwrote pending transfer");
            } catch (IOException expected) {
                assert journal.load().equals(pending);
            }
        }
        var script = new StandaloneFlipperScript(null, new StandaloneFlipperConfig() {});
        try {
            HotUnloadIntegrationTest.set(script, "journal", journal);
            HotUnloadIntegrationTest.set(script, "last", pending);
            HotUnloadIntegrationTest.set(script, "transfer", w);
            var cancel = script.getClass().getDeclaredMethod("cancelUnsentFunding", long.class);
            cancel.setAccessible(true);
            cancel.invoke(script, 6000L);
            assert "NOT_SENT".equals(other.load().getProperty("dispatch"));
            assert other.restore(new BuyLimits(), 7000).confirmedFunding == 0;
            try {
                other.save(w.snapshot("BANK_CONFIRMED"));
                throw new AssertionError("Accepted cancelled receipt");
            } catch (IOException expected) {
                assert other.restore(new BuyLimits(), 7000).confirmedFunding == 0;
            }
        } finally {
            script.disposeForUnload();
        }
        r.restore(journal);
        assert r.verifyEntry() && r.lossLimit == 300;
        try (var paths = Files.list(dir)) {
            Files.writeString(paths.filter(p -> p.toString().endsWith(".risk")).findFirst().orElseThrow(), "bad");
        }
        assert !r.verifyEntry() && r.paused();
    }
}
