package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ResearchSignalTest.NOW;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperJournal.WriteStep;

public final class UpgradeLedgerTest {
    public static void main(String[] args) throws Exception {
        Properties row = new Properties();
        try (var input = Files.newInputStream(Path.of("tests/steel-v201.properties"))) {
            row.load(input);
        }
        var dir = Files.createTempDirectory("upgrade");
        var primary = dir.resolve(UUID.nameUUIDFromBytes(new byte[]{97}) + ".properties");
        var legacy = new Properties();
        legacy.setProperty("schema", "2");
        legacy.setProperty("count", "1");
        legacy.setProperty("record.0.id", UUID.randomUUID().toString());
        legacy.setProperty("record.0.timestamp", Long.toString(NOW));
        row.forEach((k,v) -> legacy.put("record.0." + k, v));
        try (var out = Files.newOutputStream(primary)) { legacy.store(out, "schema 2"); }
        var journal = new StandaloneFlipperJournal(dir, "A");
        var original = journal.startup(new BuyLimits(), NOW);
        assert original.last.equals(row) && OrphanRecovery.legacy(Trade.read(row));
        var order = new Trade(42, "Rune", 100, 5, 8, 0);
        order.dispatched = true;
        order.observe(new Trade.Offer(42, 0, 100, 40, 5, 200, "CANCELLED_BUY"));
        order.receiptStarted = NOW;
        order.receiptWorld = 301;
        order.beginCollection(1000);
        var crash = new StandaloneFlipperJournal(dir, "a", step -> {
            if (step == WriteStep.RECEIPT) throw new IOException("injected");
        });
        try {
            crash.save(order.snapshot(), row);
            throw new AssertionError();
        } catch (IOException expected) {
            assert expected.getMessage().equals("injected");
        }
        var upgraded = journal.startup(new BuyLimits(), NOW + 1);
        assert upgraded.trades.size() == 2 && upgraded.receipts.interrupted(order);
        assert upgraded.last.equals(order.snapshot()) && upgraded.confirmedFunding == 0;
        assert OrphanRecovery.legacy(upgraded.trades.get(row.getProperty("transactionId")));
        assert journal.startup(new BuyLimits(), NOW + 2).trades.size() == 2;

        var closed = new Trade(558, "Mind rune", 100, 5, 8, 1);
        var open = closed.snapshot();
        closed.phase = Trade.Phase.CANCELLED;
        journal.save(closed.snapshot(), upgraded.last);
        try {
            journal.save(open, closed.snapshot());
            throw new AssertionError("Reopened a terminal transaction");
        } catch (IOException expected) {
            assert journal.load().equals(closed.snapshot());
        }
    }
}
