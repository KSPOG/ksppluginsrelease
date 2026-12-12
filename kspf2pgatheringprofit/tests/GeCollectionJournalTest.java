package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import net.runelite.client.plugins.microbot.kspf2pgatheringprofit.GeCollectionJournal.Side;

public final class GeCollectionJournalTest
{
    public static void main(String[] args) throws IOException
    {
        Path root = Files.createTempDirectory("ksp-journal");
        Path file = root.resolve("42.v2.csv");
        try
        {
            UUID buy = UUID.randomUUID();
            GeCollectionJournal first = new GeCollectionJournal(root, 42);
            GeCollectionJournal stale = new GeCollectionJournal(root, 42);
            first.append(buy, 10, Side.BUY, 440, 2, 5, 800);
            reject(() -> stale.append(UUID.randomUUID(), 11, Side.BUY, 440, 2, 0, 900));
            first.append(UUID.randomUUID(), 12, Side.SALE_RECEIPT, 2351, 1, 0, 600);
            GeCollectionJournal restored = new GeCollectionJournal(root, 42);
            restored.append(buy, 10, Side.BUY, 440, 2, 5, 800);
            check(restored.purchases() == 800 && restored.receipts() == 600);
            check(new GeCollectionJournal(root, 43).purchases() == 0);
            reject(() -> restored.append(UUID.randomUUID(), 13, Side.BUY, 440, 0, 1, 200));
            long start = System.currentTimeMillis() - 1000;
            restored.append(UUID.randomUUID(), start - 5000, Side.BUY, 440, 3, 5, 600);
            restored.append(UUID.randomUUID(), start + 500, Side.BUY, 440, 1, 0, 200);
            GeInputLimits limits = new GeInputLimits(id -> 10);
            limits.purchase(440, 1, start + 500);
            GeCollectionJournal replay = new GeCollectionJournal(root, 42);
            replay.restoreLimits(limits, start);
            replay.restoreLimits(limits, start);
            check(limits.remaining(440, start + 1000) == 6);
            check(limits.remaining(440, start + GeInputLimits.WINDOW) == 9);
            check(limits.remaining(440, start + GeInputLimits.WINDOW + 500) == 10);
            // Restart after a partial first ingredient, before the next order.
            UUID partial = UUID.randomUUID();
            replay.append(partial, start, Side.BUY, 436, 4, 3, 120, 0, 120);
            GeCollectionJournal resumed = new GeCollectionJournal(root, 42);
            resumed.append(partial, start, Side.BUY, 436, 4, 3, 120, 0, 120);
            check(resumed.purchases() == 1720 && resumed.basis.inventoryCost() == 120);
            check(resumed.partials() == 3);
            String rows = Files.readString(file);
            reject(() -> resumed.append(UUID.randomUUID(), start, Side.BUY, 436, 1, Integer.MAX_VALUE, 30));
            reject(() -> resumed.append(UUID.randomUUID(), start, Side.BUY, 436, 1, 0, Long.MAX_VALUE));
            reject(() -> resumed.append(UUID.randomUUID(), start, Side.BUY, 436, 1, 0, 30, -2, 30));
            reject(() -> resumed.append(UUID.randomUUID(), start, Side.BUY, 436, 1, 0, 30, 4, 31));
            reject(() -> resumed.append(UUID.randomUUID(), start, Side.SALE_RECEIPT, 436, 4, 1, 100, 4, 100));
            reject(() -> resumed.append(UUID.randomUUID(), start, Side.SALE_RECEIPT, 436, 4, 0, 101, 4, 100));
            check(resumed.basis.inventoryCost() == 120 && resumed.receipts() == 600);
            reject(() -> resumed.append(partial, start, Side.BUY, 436, 4, 3, 125, 0, 125));
            ProcessingProfitMethod steel = ProcessingProfitMethod.STEEL_BAR;
            reject(() -> resumed.batch(UUID.randomUUID(), start, steel, 2, 2, 0, 1, 4, 0, 0));
            reject(() -> resumed.batch(UUID.randomUUID(), start, steel, 2, 2, 0, 2, 3, 0, 0));
            reject(() -> resumed.batch(partial, start, steel, 2, 2, 0, 2, 4, 0, 0));
            check(Files.readString(file).equals(rows));
            check(rows.contains(",BUY,440,2,5,800,"));
            Files.writeString(file, rows + rows);
            reject(() -> new GeCollectionJournal(root, 42));
            Files.writeString(file, rows.stripTrailing());
            reject(() -> new GeCollectionJournal(root, 42));
            String damaged = rows.replace(",800,", ",900,");
            Files.writeString(file, damaged);
            reject(() -> new GeCollectionJournal(root, 42));
            check(Files.readString(file).equals(damaged));
            System.out.println("GE journal restart, isolation, duplicate, contention and corruption tests passed.");
        }
        finally
        {
            Files.deleteIfExists(file);
            Files.deleteIfExists(root);
        }
    }

    private interface Operation { void run() throws IOException; }

    private static void reject(Operation operation)
    {
        try { operation.run(); }
        catch (IOException expected) { return; }
        throw new AssertionError("Invalid journal operation accepted");
    }

    private static void check(boolean valid)
    {
        if (!valid) throw new AssertionError();
    }
}
