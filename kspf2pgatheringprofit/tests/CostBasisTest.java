package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import static net.runelite.client.plugins.microbot.kspf2pgatheringprofit.GeCollectionJournal.Side.*;
import static net.runelite.client.plugins.microbot.kspf2pgatheringprofit.ProcessingProfitMethod.*;

public final class CostBasisTest
{
    public static void main(String[] args) throws Exception
    {
        Path root = Files.createTempDirectory("ksp-basis");
        try
        {
            String row = UUID.randomUUID() + ",1,BUY,440,4,0,500";
            java.util.zip.CRC32 crc = new java.util.zip.CRC32();
            crc.update(row.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            Files.writeString(root.resolve("9.v1.csv"), row + "," + Long.toHexString(crc.getValue()) + "\n");
            GeCollectionJournal journal = new GeCollectionJournal(root, 9);
            check(journal.purchases() == 500 && journal.basis.inventoryCost() == 0);
            journal.append(UUID.randomUUID(), 1, BUY, 440, 4, 0, 401, 0, 401);
            journal.append(UUID.randomUUID(), 2, BUY, 453, 8, 0, 800, 0, 800);
            check(journal.basis.inventoryCost() == 1201 && journal.basis.matched() == 0);
            check(journal.basis.allocation().produced == 0);
            UUID batch = UUID.randomUUID();
            journal.batch(batch, 3, STEEL_BAR, 4, 4, 0, 4, 8, 0, 0);
            journal.append(UUID.randomUUID(), 4, SALE_RECEIPT, 2353, 2, 2, 980, 4, 1000);
            check(journal.basis.inventoryCost() == 601 && journal.sessionMargin() == 380);
            check(journal.basis.allocation().produced == 601);
            check(journal.basis.allocation() == journal.basis.allocation());
            journal = new GeCollectionJournal(root, 9);
            journal.batch(batch, 3, STEEL_BAR, 4, 4, 0, 4, 8, 0, 0);
            check(journal.sessionMargin() == 0 && journal.basis.matched() == 380);
            journal.append(UUID.randomUUID(), 86400001, SALE_RECEIPT, 2353, 2, 0, 500, 2, 510);
            check(journal.basis.day(1) == 380 && journal.sessionMargin() == -101);
            check(journal.buys() == 3 && journal.sales() == 2 && journal.partials() == 1);
            check(journal.receiptDifference() == 30);
            check(journal.basis.recipe(STEEL_BAR) == 279 && journal.basis.inventoryCost() == 0);
            journal.append(UUID.randomUUID(), 86400002, SALE_RECEIPT, 2353, 1, 0, 900, 1, 900);
            check(journal.basis.unknownSales() == 1 && journal.basis.matched() == 279);
            check(new GeCollectionJournal(root, 9).basis.matched() == 279);

            CostBasis b = new CostBasis();
            b.buy(440, 3, 90, 0);
            b.batch(IRON_BAR, 3, 1, 0, 3, 0, 0, 0);
            b.sale(10, 2351, 1, 100, 1, 100);
            check(b.matched() == 10);
            b.buy(1741, 5, 500, 0);
            b.buy(1734, 2, 40, 0);
            b.batch(LEATHER_GLOVES, 5, 5, 1, 5, 0, 2, 0);
            b.sale(11, 1059, 5, 550, 5, 560);
            check(b.inventoryCost() == 20 && b.recipe(LEATHER_GLOVES) == 30);
            b.buy(440, 2, 100, 1);
            b.sale(12, 440, 2, 120, 3, 120);
            b.buy(440, 1, 100, 0);
            b.sale(13, 440, 1, 2000, 1, 100);
            check(b.matched() == 40 && b.unknownSales() == 3);
        b.buy(440, 2, 200, 0);
        check(b.unrealized(id -> 0).isEmpty());
        check(b.unrealized(id -> 100).orElseThrow() == 74);
        b.batch(IRON_BAR, 2, 0, 0, 2, 0, 0, 0);
        check(b.writeOffs() == 200 && b.matched() == 40);
            System.out.println("Tracked inventory, batch cost, partial sales, uncertain stock and replay passed.");
        }
        finally
        {
            Files.deleteIfExists(root.resolve("9.v1.csv"));
            Files.deleteIfExists(root.resolve("9.v2.csv"));
            Files.deleteIfExists(root);
        }
    }

    private static void check(boolean valid)
    {
        if (!valid) throw new AssertionError();
    }
}
