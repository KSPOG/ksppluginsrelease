package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.nio.file.Files;
import java.util.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ExecutionReceiptTest.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ResearchSignalTest.NOW;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperConfig.Pricing.BALANCED;

public final class ExecutionJournalTest {
    public static void main(String[] args) throws Exception {
        var path = Files.createTempDirectory("execution-ledger");
        var journal = new StandaloneFlipperJournal(path, "one");
        Trade legacy = receipt(100, 10);
        legacy.buyForecast = null;
        assert !legacy.snapshot().getProperty("trade").contains("buyForecast");
        journal.save(legacy.snapshot());
        for (var t : batch(75, 8, 0)) journal.save(t.snapshot());
        var loaded = new StandaloneFlipperJournal(path, "one").restore(new BuyLimits(), NOW);
        var restored = new ExecutionModel(loaded.trades.values(), NOW);
        assert loaded.trades.size() == 9 && restored.rollback(Q, BALANCED, 75, NOW);
        assert !restored.report(NOW).contains("BALANCED 100%");
        assert new StandaloneFlipperJournal(path, "two").history().isEmpty();
        var losses = new ArrayList<Trade>();
        for (int i = 0; i < 8; i++) {
            var t = receipt(75, 10);
            t.beginSale(0, 950);
            t.dispatched = true;
            t.observe(new Trade.Offer(42, 0, 10, 10, 950, 9500, "SOLD"));
            t.beginCollection(0);
            t.settle(0, 9310);
            t.updated = NOW;
            losses.add(Trade.read(t.snapshot()));
        }
        var model = new ExecutionModel(losses, NOW);
        assert model.rollback(Q, BALANCED, 75, NOW);
        assert model.report(NOW).contains("8 / 8 / -5520");
        losses.get(0).recovered = true;
        assert !new ExecutionModel(losses, NOW).rollback(Q, BALANCED, 75, NOW);
    }
}
