package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.UUID;
import static net.runelite.client.plugins.microbot.kspf2pgatheringprofit.GeCollectionJournal.Side.*;
import static net.runelite.client.plugins.microbot.kspf2pgatheringprofit.ProcessingProfitMethod.*;

public final class JournalRecoveryTest
{
    private static void rejected(Path root) throws IOException
    {
        try { new GeCollectionJournal(root, 77); }
        catch (IOException expected) { return; }
        throw new AssertionError("Corrupt recovery accepted");
    }

    public static void main(String[] args) throws IOException
    {
        Path root = Files.createTempDirectory("ksp-recovery");
        Path csv = root.resolve("77.v2.csv");
        Path pending = root.resolve("77.v2.csv.pending");
        try
        {
            GeCollectionJournal journal = new GeCollectionJournal(root, 77);
            journal.append(UUID.randomUUID(), 1, BUY, 440, 6, 0, 600, 0, 600);
            journal.append(UUID.randomUUID(), 2, BUY, 453, 12, 0, 600, 0, 600);
            UUID batch = UUID.randomUUID();
            journal.recordBatch(batch, 3, STEEL_BAR, true, 1, 1, 0, 6, 12, 0, 0);
            journal.recordBatch(batch, 4, STEEL_BAR, true, 3, 3, 0, 6, 12, 0, 0);
            assert journal.basis.allocation().produced == 0;
            assert new GeCollectionJournal(root, 78).purchases() == 0;
            GeCollectionJournal resumed = new GeCollectionJournal(root, 77);
            assert resumed.basis.allocation().produced == 600 && !Files.exists(pending);
            assert Files.readAllLines(csv).size() == 3;
            resumed.batch(batch, 4, STEEL_BAR, 3, 3, 0, 6, 12, 0, 0);
            UUID second = UUID.randomUUID();
            resumed.recordBatch(second, 4, STEEL_BAR, true, 1, 1, 0, 3, 6, 0, 3);
            resumed.batch(second, 4, STEEL_BAR, 2, 2, 0, 3, 6, 0, 3);
            assert !Files.exists(pending) && Files.readAllLines(csv).size() == 4;
            assert resumed.basis.allocation().produced == 1000;
            String prefix = Files.readString(csv);
            UUID sale = UUID.randomUUID();
            resumed.append(sale, 5, SALE_RECEIPT, 2353, 3, 0, 900, 5, 910);
            String complete = Files.readString(csv);
            String row = complete.substring(prefix.length());
            for (int length : new int[]{0, 1, row.length() / 2, row.length() - 1, row.length()})
            {
                Files.writeString(csv, prefix);
                new JournalRecovery(csv).save(prefix.length(), row, true);
                Files.writeString(csv, row.substring(0, length), StandardOpenOption.APPEND);
                GeCollectionJournal replay = new GeCollectionJournal(root, 77);
                assert replay.receipts() == 900 && replay.basis.matched() == 300 && replay.sessionMargin() == 0;
                assert Files.readString(csv).equals(complete) && !Files.exists(pending);
                assert new GeCollectionJournal(root, 77).sales() == 1;
            }
            Files.writeString(csv, prefix);
            new JournalRecovery(csv).save(prefix.length(), row, true);
            byte[] original = Files.readAllBytes(pending);
            Files.writeString(csv, "!", StandardOpenOption.APPEND);
            rejected(root);
            assert Files.readString(csv).equals(prefix + "!") && Arrays.equals(original, Files.readAllBytes(pending));
            Files.writeString(csv, prefix);
            original[12] ^= 1;
            Files.write(pending, original);
            rejected(root);
            assert Files.readString(csv).equals(prefix) && Files.exists(pending);
            System.out.println("Interrupted production, partial trade rows, repeated recovery and conflicts passed.");
        }
        finally
        {
            Files.deleteIfExists(pending);
            Files.deleteIfExists(csv);
            Files.delete(root);
        }
    }
}
