package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.nio.file.Files;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ExecutionReceiptTest.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ResearchSignalTest.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperConfig.Pricing.BALANCED;

public final class StrategyIntegrationTest {
    public static void main(String[] args) throws Exception {
        var book = StrategyStoreTest.book(48);
        var normal = ResearchSignal.evaluate(history(48, true), Q, NOW, POLICY);
        assert normal.forEntry(book, EMPTY, Q, NOW, POLICY, BALANCED, false).validatedOffset == 75;
        assert normal.forEntry(book, EMPTY, Q, NOW, POLICY, BALANCED, true) == normal;
        var dir = Files.createTempDirectory("execution");
        var journal = new StandaloneFlipperJournal(dir, "player");
        for (Trade t : batch(75, 8, 0)) journal.save(t.snapshot());
        var saved = new StandaloneFlipperJournal(dir, "player").restore(new BuyLimits(), NOW);
        var model = new ExecutionModel(saved.trades.values(), NOW);
        assert normal.forEntry(book, model, Q, NOW, POLICY, BALANCED, false) == normal;
        var ranking = new Ranking(saved.trades.values());
        assert ranking.itemRows() == ranking.itemRows();
        assert ranking.settledProfit(42) == null;
    }
}
