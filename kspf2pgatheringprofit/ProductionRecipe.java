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

final class ProductionRecipe
{
    private final Skill skill;
    private final int level;
    private final ProductionType type;
    private final int outputId;
    private final int outputQuantity;
    private final List<Ingredient> ingredients;
    private final List<Integer> reusableTools;
    private final List<Ingredient> consumables;
    private final double xpPerSuccess;
    private final int attemptsPerHour;
    private final double successProbability;
    private final Station station;
    private final Interface interaction;
    private final int feePerAttempt;

    enum Station { NONE, FURNACE, SPINNING_WHEEL, RANGE, ANVIL, TANNER }
    enum Interface { SINGLE_ACTION, MAKE_QUANTITY, FURNACE_SMELTING, GOLD_JEWELLERY, ANVIL_SMITHING, TAN_ALL }

    ProductionRecipe(Skill skill, int level, ProductionType type, int outputId,
                        int outputQuantity, List<Ingredient> ingredients,
                        List<Integer> reusableTools, List<Ingredient> consumables,
                        double xpPerSuccess, int attemptsPerHour, double successProbability,
                        Station station, Interface interaction, int feePerAttempt)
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

        this.skill = skill;
        this.level = level;
        this.type = type;
        this.outputId = outputId;
        this.outputQuantity = outputQuantity;
        this.ingredients = ingredients;
        this.reusableTools = reusableTools;
        this.consumables = consumables;
        this.xpPerSuccess = xpPerSuccess;
        this.attemptsPerHour = attemptsPerHour;
        this.successProbability = successProbability;
        this.station = station;
        this.interaction = interaction;
        this.feePerAttempt = feePerAttempt;
    }

    public Skill skill() { return skill; }
    public int level() { return level; }
    public ProductionType type() { return type; }
    public int outputId() { return outputId; }
    public int outputQuantity() { return outputQuantity; }
    public List<Ingredient> ingredients() { return ingredients; }
    public List<Integer> reusableTools() { return reusableTools; }
    public List<Ingredient> consumables() { return consumables; }
    public double xpPerSuccess() { return xpPerSuccess; }
    public int attemptsPerHour() { return attemptsPerHour; }
    public double successProbability() { return successProbability; }
    public Station station() { return station; }
    public Interface interaction() { return interaction; }
    public int feePerAttempt() { return feePerAttempt; }

    @Override
    public boolean equals(Object obj)
    {
        if (this == obj) return true;
        if (!(obj instanceof ProductionRecipe)) return false;
        ProductionRecipe other = (ProductionRecipe) obj;
        return skill == other.skill
                && level == other.level
                && type == other.type
                && outputId == other.outputId
                && outputQuantity == other.outputQuantity
                && ingredients.equals(other.ingredients)
                && reusableTools.equals(other.reusableTools)
                && consumables.equals(other.consumables)
                && Double.compare(xpPerSuccess, other.xpPerSuccess) == 0
                && attemptsPerHour == other.attemptsPerHour
                && Double.compare(successProbability, other.successProbability) == 0
                && station == other.station
                && interaction == other.interaction
                && feePerAttempt == other.feePerAttempt;
    }

    @Override
    public int hashCode()
    {
        return Objects.hash(skill, level, type, outputId, outputQuantity, ingredients, reusableTools,
                consumables, xpPerSuccess, attemptsPerHour, successProbability, station, interaction, feePerAttempt);
    }

    private static void addItem(Set<Integer> ids, int itemId)
    {
        if (itemId <= 0 || !ids.add(itemId))
            throw new IllegalArgumentException("Invalid or duplicate recipe item: " + itemId);
    }

    int attemptsConsumed(int before, int after)
    {
        return Math.max(0, before - after) / ingredients.get(0).quantity;
    }

    int estimatedXpPerHour()
    {
        return estimatedXpPerHour(successProbability);
    }

    int estimatedXpPerHour(double chance)
    {
        return (int) Math.round(xpPerSuccess * chance * attemptsPerHour);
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
        return estimatedProfitPerHour(buyPrice, outputPrice, successProbability);
    }

    java.util.OptionalInt estimatedProfitPerHour(IntUnaryOperator buyPrice, int outputPrice, double chance)
    {
        if (outputPrice <= 0 || !Double.isFinite(chance) || chance <= 0 || chance > 1)
            return java.util.OptionalInt.empty();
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
                * outputQuantity * chance;
        double hourly = (netOutputPerAttempt - inputCost) * attemptsPerHour;
        return java.util.OptionalInt.of((int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, hourly)));
    }
}
