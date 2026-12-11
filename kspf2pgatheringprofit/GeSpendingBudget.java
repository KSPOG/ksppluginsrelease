package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

/** Calculates spendable coins across the bank and inventory. */
record GeSpendingBudget(long reserve, long spendable)
{
    static GeSpendingBudget calculate(long balance, long fixedReserve, int percentage, long cap)
    {
        long coins = Math.max(0, balance);
        int percent = Math.max(0, Math.min(100, percentage));
        long proportional = coins / 100 * percent + coins % 100 * percent / 100;
        long reserve = Math.max(Math.max(0, fixedReserve), proportional);
        long afterReserve = Math.max(0, coins - reserve);
        return new GeSpendingBudget(reserve, cap > 0 ? Math.min(afterReserve, cap) : afterReserve);
    }
}
