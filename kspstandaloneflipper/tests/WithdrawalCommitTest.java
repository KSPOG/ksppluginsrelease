package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.io.IOException;
import java.nio.file.Files;
import java.util.Properties;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperJournal.WriteStep;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ResearchSignalTest.NOW;

public final class WithdrawalCommitTest {
    public static void main(String[] args) throws Exception {
        var w = new SessionPolicy.Withdrawal(200, 1000, 600, NOW);
        for (WriteStep stop : WriteStep.values()) {
            var dir = Files.createTempDirectory("bank-crash");
            var journal = new StandaloneFlipperJournal(dir, "Player");
            for (String invalid : new String[]{"-500", "0", "1001", "2147483648"}) {
                Properties row = w.snapshot("BANK_PENDING");
                row.setProperty("amount", invalid);
                try {
                    journal.save(row);
                    throw new AssertionError(invalid);
                } catch (IOException expected) {
                    assert journal.load().isEmpty();
                }
            }
            var pending = w.snapshot("BANK_PENDING");
            journal.save(pending);
            var crash = new StandaloneFlipperJournal(dir, "Player", step -> {
                if (step == stop) throw new IOException("injected");
            });
            var receipt = w.snapshot("BANK_CONFIRMED");
            try {
                crash.save(receipt, pending);
                throw new AssertionError("Write was not interrupted");
            } catch (IOException expected) {
                assert expected.getMessage().equals("injected");
            }
            var state = journal.startup(new BuyLimits(), NOW + 90000);
            if (stop == WriteStep.MIRROR) {
                assert state.confirmedFunding == 0 && state.last.equals(pending);
                var resumed = SessionPolicy.Withdrawal.restore(state.last);
                assert resumed.reconcile(800, 401, NOW + 90000) == SessionPolicy.Receipt.PENDING;
                assert resumed.reconcile(800, 400, NOW + 91000) == SessionPolicy.Receipt.CONFIRMED;
                journal.save(receipt, state.last);
            } else assert state.confirmedFunding == 600 && receipt.equals(state.last);
            journal.save(receipt, receipt);
            assert journal.startup(new BuyLimits(), NOW + 92000).confirmedFunding == 600;
        }
    }
}
