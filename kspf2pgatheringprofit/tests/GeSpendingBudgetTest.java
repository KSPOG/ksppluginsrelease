package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

public final class GeSpendingBudgetTest
{
    public static void main(String[] args)
    {
        check(GeSpendingBudget.calculate(0, 100, 25, 0), 100, 0);
        check(GeSpendingBudget.calculate(1_000, 400, 20, 0), 400, 600);
        check(GeSpendingBudget.calculate(1_000, 100, 30, 0), 300, 700);
        check(GeSpendingBudget.calculate(1_000, 100, 30, 250), 300, 250);
        check(GeSpendingBudget.calculate(7, 0, 50, 0), 3, 4);
        check(GeSpendingBudget.calculate(Long.MAX_VALUE, 0, 100, 0), Long.MAX_VALUE, 0);
        check(GeSpendingBudget.calculate(-5, -1, -3, -1), 0, 0);
        System.out.println("GE reserve and spending cap tests passed.");
    }

    private static void check(GeSpendingBudget actual, long reserve, long spendable)
    {
        if (actual.reserve() != reserve || actual.spendable() != spendable)
            throw new AssertionError(actual);
    }
}
