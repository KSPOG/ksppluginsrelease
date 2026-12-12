package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

public final class GePurchaseAccountingTest
{
    public static void main(String[] args)
    {
        check(!GePurchaseAccounting.plausibleReceipt(1000, 1));
        check(GePurchaseAccounting.plausibleReceipt(1000, 980));
        check(!GePurchaseAccounting.plausibleReceipt(1000, 1001));
        check(!GePurchaseAccounting.plausibleReceipt(49, 48));
        check(GePurchaseAccounting.validFill(10, 4, 50, 180, true, false));
        check(!GePurchaseAccounting.validFill(10, 4, 50, 201, true, false));
        check(!GePurchaseAccounting.validFill(10, 4, 50, 200, false, true));
        check(GePurchaseAccounting.validFill(10, 0, 50, 0, false, false));
        check(GePurchaseAccounting.validFill(2, 2, Integer.MAX_VALUE, 4000000000L, true, true));
        check(GePurchaseAccounting.returnedStock(50, 20, 10, 30));
        check(GePurchaseAccounting.returnedStock(30, 0, 30, 30));
        check(!GePurchaseAccounting.returnedStock(50, 20, 10, 20));
        check(!GePurchaseAccounting.returnedStock(50, 20, 10, 31));
        check(!GePurchaseAccounting.returnedStock(20, 20, 10, 0));
        check(!GePurchaseAccounting.returnedStock(Integer.MAX_VALUE, Integer.MAX_VALUE, 1, 0));
        GePurchaseAccounting ledger = new GePurchaseAccounting();
        ledger.stage(450);
        check(ledger.confirmed() == 0);
        check(ledger.acknowledgeCollection(false) == 450);
        check(ledger.acknowledgeCollection(false) == 0);
        check(ledger.confirmed() == 450);

        ledger.stage(250);
        check(ledger.acknowledgeCollection(true) == 250);
        ledger.stage(140);
        check(ledger.acknowledgeCollection(true) == 140);
        check(ledger.confirmed() == 450);
        ledger.confirmRecipeStock();
        ledger.confirmRecipeStock();
        check(ledger.confirmed() == 840);

        ledger.stage(900);
        ledger.acknowledgeCollection(true);
        ledger.stage(600);
        ledger.clearUnconfirmed();
        ledger.confirmRecipeStock();
        check(ledger.confirmed() == 840);
        ledger.reset();
        check(ledger.confirmed() == 0);
        System.out.println("GE purchase collection accounting tests passed.");
    }

    private static void check(boolean passed)
    {
        if (!passed) throw new AssertionError(StackWalker.getInstance().walk(
                frames -> frames.skip(1).findFirst().orElseThrow().toString()));
    }
}
