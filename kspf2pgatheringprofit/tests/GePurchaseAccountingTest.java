package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

public final class GePurchaseAccountingTest
{
    public static void main(String[] args)
    {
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
