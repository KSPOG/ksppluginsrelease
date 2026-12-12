package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import java.util.Objects;

/** Calculates spendable coins across the bank and inventory. */
final class GeSpendingBudget
{
    private final long reserve;
    private final long spendable;

    GeSpendingBudget(long reserve, long spendable)
    {
        this.reserve = reserve;
        this.spendable = spendable;
    }

    public long reserve() { return reserve; }
    public long spendable() { return spendable; }

    @Override
    public boolean equals(Object obj)
    {
        if (this == obj) return true;
        if (!(obj instanceof GeSpendingBudget)) return false;
        GeSpendingBudget other = (GeSpendingBudget) obj;
        return reserve == other.reserve
                && spendable == other.spendable;
    }

    @Override
    public int hashCode()
    {
        return Objects.hash(reserve, spendable);
    }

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
