package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.io.IOException;
import java.nio.file.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperJournal.WriteStep;

public final class JournalFaultTest {
    public static void main(String[] args) throws Exception {
        for (WriteStep stop : WriteStep.values()) {
            Path dir = Files.createTempDirectory("commit-fault");
            var journal = new StandaloneFlipperJournal(dir, "Player");
            Trade t = new Trade(558, "Mind rune", 100, 5, 6, 0);
            var first = t.snapshot();
            journal.save(first);
            t.dispatched = true;
            t.observe(new Trade.Offer(558, 0, 100, 50, 5, 250, "BUYING"));
            var second = t.snapshot();
            var interrupted = new StandaloneFlipperJournal(dir, "Player", step -> {
                if (step == stop) throw new IOException("injected");
            });
            try {
                interrupted.save(second, first);
                throw new AssertionError("Expected injected failure");
            } catch (IOException expected) {
                assert expected.getMessage().equals("injected");
            }
            long now = System.currentTimeMillis();
            String preview = journal.inspectCopies(now);
            assert preview.contains(stop == WriteStep.MIRROR ? "repair mirror"
                    : stop == WriteStep.RECEIPT ? "recover primary" : "verified") : preview;
            assert preview.equals(journal.inspectCopies(now));
            var state = journal.startup(new BuyLimits(), now);
            assert state.last.equals(stop == WriteStep.MIRROR ? first : second);
            assert state.trades.size() == 1 && journal.inspectCopies(now).contains("verified");
        }
    }
}
