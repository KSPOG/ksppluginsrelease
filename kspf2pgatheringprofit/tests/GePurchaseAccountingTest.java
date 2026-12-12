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
        check(GePurchaseAccounting.returnedStock(20, 20, 0, 0));
        check(!GePurchaseAccounting.returnedStock(20, 20, 0, 1));
        check(!GePurchaseAccounting.returnedStock(20, 0, 0, 20));
        check(GePurchaseAccounting.returnedStock(50, 20, 10, 30));
        check(GePurchaseAccounting.returnedStock(30, 0, 30, 30));
        check(!GePurchaseAccounting.returnedStock(50, 20, 10, 20));
        check(!GePurchaseAccounting.returnedStock(50, 20, 10, 31));
        check(!GePurchaseAccounting.returnedStock(20, 20, 10, 0));
        check(!GePurchaseAccounting.returnedStock(Integer.MAX_VALUE, Integer.MAX_VALUE, 1, 0));
        GePurchaseAccounting ledger = new GePurchaseAccounting();
        ledger.stage(450);
        check(ledger.confirmed() == 0);
        check(ledger.acknowledgeCollection() == 450);
        check(ledger.acknowledgeCollection() == 0);
        check(ledger.confirmed() == 450);

        ledger.stage(250);
        check(!GePurchaseAccounting.purchasedStock(5, 10, 14));
        check(!GePurchaseAccounting.purchasedStock(5, 10, 16));
        check(!GePurchaseAccounting.purchasedStock(-1, 10, 9));
        check(GePurchaseAccounting.purchasedStock(5, 10, 15));
        check(GePurchaseAccounting.purchasedStock(Integer.MAX_VALUE, 1, 2147483648L));
        check(ledger.acknowledgeCollection() == 250 && ledger.confirmed() == 700);
        ledger.stage(140);
        check(ledger.acknowledgeCollection() == 140 && ledger.confirmed() == 840);
        ledger.stage(600);
        ledger.clearUnconfirmed();
        check(ledger.acknowledgeCollection() == 0 && ledger.confirmed() == 840);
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
