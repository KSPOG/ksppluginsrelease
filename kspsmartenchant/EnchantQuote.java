package net.runelite.client.plugins.microbot.kspsmartenchant;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.IntToLongFunction;

final class EnchantQuote {
    final EnchantRecipe recipe;
    final int staffId;
    final Map<Integer, Integer> requirements;
    final Map<Integer, Integer> buyPrices;
    final int sellPrice, tax, inventoryCapacity;
    final long inputCost, profit, gpHour;
    final double roi, xpHour;

    EnchantQuote(EnchantRecipe recipe, int staffId, Map<Integer, Integer> requirements,
                 Map<Integer, Integer> buyPrices, int sellPrice,
                 int bankOverhead, boolean activeCasting) {
        this.recipe = recipe;
        this.staffId = staffId;
        this.requirements = Collections.unmodifiableMap(new LinkedHashMap<>(requirements));
        this.buyPrices = Collections.unmodifiableMap(new LinkedHashMap<>(buyPrices));
        this.sellPrice = sellPrice;
        this.tax = tax(sellPrice);
        long cost = 0;
        for (Map.Entry<Integer, Integer> e : requirements.entrySet())
            cost += (long) e.getValue() * buyPrices.get(e.getKey());
        inputCost = cost;
        profit = (long) sellPrice - tax - inputCost;
        roi = cost > 0 ? profit * 100.0 / cost : 0;
        inventoryCapacity = 28 - (requirements.size() - 1); // jewellery + stackable runes
        double castsHour = inventoryCapacity * 3600.0 /
            (inventoryCapacity * (activeCasting ? 1.8 : 4.2) + bankOverhead);
        gpHour = Math.round(profit * castsHour);
        xpHour = recipe.tier.xp * castsHour;
    }

    static int tax(int price) { return (int) Math.min(5_000_000L, Math.max(0L, price) * 2L / 100L); }

    boolean meets(KspSmartEnchantConfig c) {
        return profit >= c.minProfit() && roi >= c.minRoi() && gpHour >= c.minGpHour();
    }

    long craftable(IntToLongFunction stock) {
        long count = Long.MAX_VALUE;
        for (Map.Entry<Integer,Integer> e : requirements.entrySet())
            count = Math.min(count, Math.max(0, stock.applyAsLong(e.getKey())) / e.getValue());
        return count == Long.MAX_VALUE ? 0 : count;
    }

    long deficitCost(int casts, IntToLongFunction stock) {
        long cost = 0;
        for (Map.Entry<Integer,Integer> e : requirements.entrySet())
            cost += Math.max(0L, (long) casts * e.getValue() - Math.max(0, stock.applyAsLong(e.getKey())))
                * buyPrices.get(e.getKey());
        return cost;
    }

    int affordable(long budget, int max, IntToLongFunction stock) {
        int lo = 0, hi = max;
        while (lo < hi) {
            int mid = lo + (hi - lo + 1) / 2;
            if (deficitCost(mid, stock) <= budget) lo = mid;
            else hi = mid - 1;
        }
        return lo;
    }

    double score(EnchantPriority priority) {
        switch (priority) {
            case MAGIC_XP: return xpHour;
            case BALANCED: return gpHour + xpHour * 2.0; // 2 GP per Magic XP for ranking only
            default: return gpHour;
        }
    }
}
