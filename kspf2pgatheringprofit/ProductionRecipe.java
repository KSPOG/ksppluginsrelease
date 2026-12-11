package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.IntToLongFunction;
import java.util.function.IntUnaryOperator;
import net.runelite.api.Skill;
import net.runelite.client.plugins.microbot.kspf2pgatheringprofit.ProcessingProfitMethod.Ingredient;
import net.runelite.client.plugins.microbot.kspf2pgatheringprofit.ProcessingProfitMethod.ProductionType;

record ProductionRecipe(Skill skill, int level, ProductionType type, int outputId,
                        int outputQuantity, List<Ingredient> ingredients,
                        List<Integer> reusableTools, List<Ingredient> consumables,
                        double xpPerSuccess, int attemptsPerHour, double successProbability,
                        Station station, Interface interaction, int feePerAttempt)
{
    enum Station { NONE, FURNACE, SPINNING_WHEEL, RANGE, ANVIL, TANNER }
    enum Interface { SINGLE_ACTION, MAKE_QUANTITY, FURNACE_SMELTING, GOLD_JEWELLERY, ANVIL_SMITHING }

    ProductionRecipe
    {
        Objects.requireNonNull(skill);
        Objects.requireNonNull(type);
        Objects.requireNonNull(station);
        Objects.requireNonNull(interaction);
        if (level < 1 || level > 99 || outputId < 1 || outputQuantity < 1
                || !Double.isFinite(xpPerSuccess) || xpPerSuccess < 0
                || attemptsPerHour < 1 || !Double.isFinite(successProbability)
                || successProbability <= 0 || successProbability > 1 || feePerAttempt < 0)
        {
            throw new IllegalArgumentException("Invalid production recipe");
        }
        ingredients = List.copyOf(ingredients);
        reusableTools = List.copyOf(reusableTools);
        consumables = List.copyOf(consumables);
        if (ingredients.isEmpty()) throw new IllegalArgumentException("Recipe has no inputs");

        Set<Integer> ids = new HashSet<>();
        ids.add(outputId);
        for (Ingredient ingredient : ingredients) addItem(ids, ingredient.itemId);
        for (Ingredient consumable : consumables) addItem(ids, consumable.itemId);
        for (int tool : reusableTools) addItem(ids, tool);
    }

    private static void addItem(Set<Integer> ids, int itemId)
    {
        if (itemId <= 0 || !ids.add(itemId))
            throw new IllegalArgumentException("Invalid or duplicate recipe item: " + itemId);
    }

    int estimatedXpPerHour()
    {
        return (int) Math.round(xpPerSuccess * successProbability * attemptsPerHour);
    }

    boolean hasRequirements(IntUnaryOperator quantity)
    {
        return ingredients.stream().allMatch(item -> quantity.applyAsInt(item.itemId) >= item.quantity)
                && consumables.stream().allMatch(item -> quantity.applyAsInt(item.itemId) >= item.quantity)
                && reusableTools.stream().allMatch(id -> quantity.applyAsInt(id) > 0);
    }

    Map<Integer, Long> requirementsFor(int attempts)
    {
        if (attempts <= 0) throw new IllegalArgumentException("Expected a positive batch size");
        Map<Integer, Long> requirements = new LinkedHashMap<>();
        for (int id : reusableTools) requirements.put(id, 1L);
        for (List<Ingredient> inputs : List.of(ingredients, consumables))
        {
            for (Ingredient item : inputs)
                requirements.put(item.itemId, item.requiredFor(attempts));
        }
        return Collections.unmodifiableMap(requirements);
    }

    long acquisitionCost(int attempts, IntToLongFunction owned, IntUnaryOperator buyPrice)
    {
        long cost = (long) attempts * feePerAttempt;
        for (Map.Entry<Integer, Long> item : requirementsFor(attempts).entrySet())
        {
            long missing = Math.max(0L, item.getValue() - Math.max(0L, owned.applyAsLong(item.getKey())));
            if (missing == 0) continue;
            int price = buyPrice.applyAsInt(item.getKey());
            if (price <= 0 || missing > (Long.MAX_VALUE - cost) / price) return Long.MAX_VALUE;
            cost += missing * price;
        }
        return cost;
    }

    int ownedUnits(IntToLongFunction owned)
    {
        for (int id : reusableTools)
            if (owned.applyAsLong(id) <= 0) return 0;
        long units = Integer.MAX_VALUE;
        for (List<Ingredient> inputs : List.of(ingredients, consumables))
        {
            for (Ingredient item : inputs)
                units = Math.min(units, item.supportedAttempts(owned.applyAsLong(item.itemId)));
        }
        return (int) units;
    }

    /** Empty when an input or output quote is unavailable. Returns signed estimates. */
    java.util.OptionalInt estimatedProfitPerHour(IntUnaryOperator buyPrice, int outputPrice)
    {
        if (outputPrice <= 0) return java.util.OptionalInt.empty();
        double inputCost = feePerAttempt;
        for (List<Ingredient> inputs : List.of(ingredients, consumables))
        {
            for (Ingredient item : inputs)
            {
                int price = buyPrice.applyAsInt(item.itemId);
                if (price <= 0) return java.util.OptionalInt.empty();
                inputCost += (double) price * item.quantity / item.attemptsPerUse;
            }
        }
        double netOutputPerAttempt = ((long) outputPrice - outputPrice / 50)
                * outputQuantity * successProbability;
        double hourly = (netOutputPerAttempt - inputCost) * attemptsPerHour;
        return java.util.OptionalInt.of((int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, hourly)));
    }
}
