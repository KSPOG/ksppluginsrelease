package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.nio.file.Files;
import java.util.Map;
import java.util.concurrent.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ResearchSignalTest.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperJournal.Extra;

public final class ResearchOverlapTest {
    public static void main(String[] args) throws Exception {
        var dir = Files.createTempDirectory("paper-overlap");
        var journal = new StandaloneFlipperJournal(dir, "Test");
        var intent = new Trade(558, "Mind rune", 10, 5, 8, 0).snapshot();
        journal.save(intent);
        Research old = new Research(), current = new Research();
        old.restore(journal);
        old.startPaper(42, 10000);
        old.sample(NOW, 500, -1, 50);
        current.restore(new StandaloneFlipperJournal(dir, "TEST"));
        var gate = new CountDownLatch(1);
        var pool = Executors.newSingleThreadExecutor();
        try {
            var late = pool.submit(() -> {
                assert gate.await(5, TimeUnit.SECONDS);
                old.tickPaper(Map.of(42, quote(NOW, 1000, 1100, 6000)), true, NOW);
                old.sample(NOW + 120000, 900, -1, 50);
                return true;
            });
            current.stopPaper();
            current.sample(NOW + 60000, 800, -1, 50);
            String paper = journal.extra(Extra.PAPER), capital = journal.extra(Extra.CAPITAL);
            gate.countDown();
            assert late.get(5, TimeUnit.SECONDS);
            assert old.paperStatus().contains("paused");
            old.resumePaper();
            assert paper.equals(journal.extra(Extra.PAPER));
            assert capital.equals(journal.extra(Extra.CAPITAL));
            assert intent.equals(journal.load());
            old.restore(journal);
            assert old.paperStatus().contains("Stopped");
            old.resumePaper();
            current.restore(journal);
            assert current.paperStatus().contains("Running");
        } finally {
            pool.shutdownNow();
        }
    }
}
