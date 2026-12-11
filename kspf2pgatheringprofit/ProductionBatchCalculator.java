package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntUnaryOperator;
import net.runelite.client.plugins.microbot.kspf2pgatheringprofit.ProcessingProfitMethod.Ingredient;

final class ProductionBatchCalculator
{
    private ProductionBatchCalculator() {}

    /**
     * Finds the largest batch that fits without depositing any inventory items.
     * Available stock includes the amount already held.
     */
    static int units(ProductionRecipe recipe, IntUnaryOperator available, IntUnaryOperator held,
                     int emptySlots, int maxUnits, int extraSlotsPerAttempt)
    {
        if (emptySlots < 0 || maxUnits < 0 || extraSlotsPerAttempt < 0)
            throw new IllegalArgumentException("Invalid batch limits");
        int toolSlots = 0;
        for (int id : recipe.reusableTools())
        {
            if (available.applyAsInt(id) <= 0) return 0;
            if (held.applyAsInt(id) <= 0) toolSlots++;
        }
        if (toolSlots > emptySlots) return 0;

        List<Ingredient> inputs = new ArrayList<>(recipe.ingredients());
        inputs.addAll(recipe.consumables());
        int upper = maxUnits;
        for (Ingredient item : inputs)
            upper = Math.min(upper, (int) Math.min(Integer.MAX_VALUE, item.supportedAttempts(available.applyAsInt(item.itemId))));

        int lower = 0;
        while (lower < upper)
        {
            int middle = lower + (int) (((long) upper - lower + 1) / 2);
            long requiredSlots = toolSlots + (long) middle * extraSlotsPerAttempt;
            for (Ingredient item : inputs)
            {
                int heldCount = Math.max(0, held.applyAsInt(item.itemId));
                long missing = Math.max(0L, item.requiredFor(middle) - heldCount);
                requiredSlots += item.stackable ? (missing > 0 && heldCount == 0 ? 1 : 0) : missing;
                if (requiredSlots > emptySlots) break;
            }
            if (requiredSlots <= emptySlots) lower = middle;
            else upper = middle - 1;
        }
        return lower;
    }
}
