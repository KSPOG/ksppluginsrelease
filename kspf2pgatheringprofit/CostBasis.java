package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

/** Weighted-average cost for fully tracked inventory. Unknown stock is never free. */
final class CostBasis
{
    private static final long DAY = 86_400_000L;

    private static final class Stock
    {
        long units;
        long cost;
        ProcessingProfitMethod source;

        Stock(long units, long cost, ProcessingProfitMethod source)
        {
            this.units = units;
            this.cost = cost;
            this.source = source;
        }
    }

    private final Map<Integer, Stock> stock = new HashMap<>();
    private final Map<ProcessingProfitMethod, Long> byRecipe = new EnumMap<>(ProcessingProfitMethod.class);
    private final Map<Long, Long> daily = new HashMap<>();
    private long matched, soldCost, unknownSales, writeOffs;

    synchronized long writeOffs() { return writeOffs; }

    synchronized java.util.OptionalLong unrealized(java.util.function.IntUnaryOperator cachedPrice)
    {
        long margin = 0;
        for (var entry : stock.entrySet())
        {
            int price = cachedPrice.applyAsInt(entry.getKey());
            if (price <= 0) return java.util.OptionalLong.empty();
            Stock item = entry.getValue();
            long net = Math.multiplyExact(item.units, price - price / 50L);
            margin = Math.addExact(margin, net - item.cost);
        }
        return java.util.OptionalLong.of(margin);
    }

    static final class Allocation
    {
        final long total, produced;

        Allocation(long total, long produced)
        {
            this.total = total;
            this.produced = produced;
        }
    }

    private Allocation cached;

    synchronized Allocation allocation()
    {
        if (cached != null) return cached;
        long total = 0, produced = 0;
        for (Stock entry : stock.values())
        {
            total = Math.addExact(total, entry.cost);
            if (entry.source != null) produced = Math.addExact(produced, entry.cost);
        }
        cached = new Allocation(total, produced);
        return cached;
    }

    synchronized long inventoryCost()
    {
        return allocation().total;
    }

    synchronized long matched() { return matched; }
    synchronized long soldCost() { return soldCost; }
    synchronized long unknownSales() { return unknownSales; }
    synchronized long day(long time) { return daily.getOrDefault(time / DAY, 0L); }
    synchronized long recipe(ProcessingProfitMethod method) { return byRecipe.getOrDefault(method, 0L); }

    synchronized void buy(int item, int quantity, long amount, int before)
    {
        add(item, quantity, amount, before, null);
    }

    private void add(int item, int quantity, long amount, int before, ProcessingProfitMethod source)
    {
        cached = null;
        Stock current = stock.get(item);
        if (before == 0) current = null;
        if (amount < 0 || before < 0 || (before > 0 && (current == null || current.units != before)))
        {
            stock.remove(item);
            return;
        }
        if (current == null) stock.put(item, new Stock(quantity, amount, source));
        else
        {
            current.units = Math.addExact(current.units, quantity);
            current.cost = Math.addExact(current.cost, amount);
            if (source != current.source) current.source = null;
        }
    }

    private long remove(int item, int quantity, int before)
    {
        if (quantity == 0) return 0;
        cached = null;
        Stock current = stock.get(item);
        if (current == null || current.units != before || quantity > before)
        {
            stock.remove(item);
            return -1;
        }
        // Keep the rounding remainder on the unsold units.
        long cost = current.cost / before * quantity + current.cost % before * quantity / before;
        current.units -= quantity;
        current.cost -= cost;
        if (current.units == 0) stock.remove(item);
        return cost;
    }

    synchronized void batch(ProcessingProfitMethod method, int attempts, int outputs, int thread,
                            int firstBefore, int secondBefore, int threadBefore, int outputBefore)
    {
        long first = remove(method.firstId, attempts * method.firstAmount, firstBefore);
        long second = remove(method.secondId, attempts * method.secondAmount, secondBefore);
        long consumable = remove(1734, thread, threadBefore);
        long total = first < 0 || second < 0 || consumable < 0 ? -1
                : Math.addExact(Math.addExact(first, second),
                        Math.addExact(consumable, (long) attempts * method.recipe.feePerAttempt()));
        if (outputs == 0)
        {
            if (total >= 0) writeOffs = Math.addExact(writeOffs, total);
            return;
        }
        add(method.outputId, outputs, total, outputBefore, method);
    }

    synchronized void sale(long time, int item, int quantity, long received, int before, long consideration)
    {
        Stock current = stock.get(item);
        long basis = remove(item, quantity, before);
        // Reject unrelated coin increases and receipts outside the supported tax range.
        if (basis < 0 || !GePurchaseAccounting.plausibleReceipt(consideration, received))
        {
            unknownSales = Math.addExact(unknownSales, quantity);
            return;
        }
        long margin = received - basis;
        matched = Math.addExact(matched, margin);
        soldCost = Math.addExact(soldCost, basis);
        daily.merge(time / DAY, margin, Math::addExact);
        if (current.source != null) byRecipe.merge(current.source, margin, Math::addExact);
    }
}
