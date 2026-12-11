package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.IntUnaryOperator;
import net.runelite.api.Skill;
import net.runelite.client.plugins.microbot.kspf2pgatheringprofit.ProcessingProfitMethod.Ingredient;
import net.runelite.client.plugins.microbot.kspf2pgatheringprofit.ProcessingProfitMethod.ProductionType;

public final class ProductionRecipeTest
{
    public static void main(String[] args)
    {
        for (ProcessingProfitMethod method : ProcessingProfitMethod.values())
        {
            check(KspF2pGatheringProfitConfig.ProcessingTarget.valueOf(method.name()) != null);
            ProductionRecipe recipe = method.recipe;
            check(recipe.outputQuantity() == 1 && recipe.outputId() == method.outputId);
            check(recipe.ingredients().getFirst().itemId == method.firstId);
            if (method.secondId > 0)
                check(recipe.ingredients().get(1).quantity == method.secondAmount);
        }
        check(ProcessingProfitMethod.values().length == 83);
        int jewelleryCount = 0;
        for (ProcessingProfitMethod method : ProcessingProfitMethod.values())
        {
            if (method.productionType != ProductionType.JEWELLERY) continue;
            jewelleryCount++;
            check(!method.furnace && method.recipe.station() == ProductionRecipe.Station.FURNACE);
            check(method.recipe.interaction() == ProductionRecipe.Interface.GOLD_JEWELLERY);
            check(method.firstId == 2357 && method.firstAmount == 1 && method.toolId > 0);
        }
        ProductionRecipe gloves = ProcessingProfitMethod.LEATHER_GLOVES.recipe;
        check(gloves.requirementsFor(26).equals(Map.of(1733, 1L, 1741, 26L, 1734, 6L)));
        check(gloves.ownedUnits(id -> id == 1734 ? 1 : 100) == 1);
        check(gloves.ownedUnits(id -> id == 1734 ? 0 : 100) == 0);
        check(gloves.ownedUnits(id -> id == 1734 ? 2 : 100) == 6);
        check(ProductionBatchCalculator.units(gloves, id -> 100, id -> 0, 28, 28, 0) == 26);
        check(gloves.estimatedProfitPerHour(id -> id == 1734 ? 10 : 5, 10).orElseThrow() == 4200);
        ProcessingProfitMethod platebody = ProcessingProfitMethod.SMITH_STEEL_PLATEBODY;
        check(platebody.recipe.station() == ProductionRecipe.Station.ANVIL);
        check(platebody.recipe.interaction() == ProductionRecipe.Interface.ANVIL_SMITHING);
        check(platebody.recipe.requirementsFor(5).equals(Map.of(2347, 1L, 2353, 25L)));
        check(platebody.recipe.xpPerSuccess() == 187.5 && platebody.outputId == 1119);
        check(ProductionBatchCalculator.units(platebody.recipe, id -> 100, id -> 0, 28, 28, 0) == 5);
        ProductionRecipe runePlate = ProcessingProfitMethod.SMITH_RUNE_PLATEBODY.recipe;
        check(runePlate.outputId() == 1127 && runePlate.level() == 99 && runePlate.xpPerSuccess() == 375);
        check(runePlate.requirementsFor(5).equals(Map.of(2347, 1L, 2363, 25L)));
        ProductionRecipe adamantHammer = ProcessingProfitMethod.SMITH_ADAMANT_WARHAMMER.recipe;
        check(adamantHammer.level() == 79 && adamantHammer.xpPerSuccess() == 187.5);
        check(adamantHammer.requirementsFor(9).equals(Map.of(2347, 1L, 2361, 27L)));
        ProductionRecipe mithrilSword = ProcessingProfitMethod.SMITH_MITHRIL_SCIMITAR.recipe;
        check(mithrilSword.level() == 55 && mithrilSword.xpPerSuccess() == 100);
        check(mithrilSword.requirementsFor(1).equals(Map.of(2347, 1L, 2359, 2L)));
        check(!AnvilProduction.hasMixedBars(2363, lookup(Map.of(2363, 25, 2357, 1))));
        check(AnvilProduction.hasMixedBars(2363, lookup(Map.of(2363, 25, 2359, 1))));
        ProductionRecipe wool = ProcessingProfitMethod.SPIN_WOOL.recipe;
        check(wool.station() == ProductionRecipe.Station.SPINNING_WHEEL);
        check(wool.outputId() == 1759 && wool.xpPerSuccess() == 2.5 && wool.level() == 1);
        check(wool.requirementsFor(28).equals(Map.of(1737, 28L)));
        check(ProductionBatchCalculator.units(wool, id -> 28, id -> 0, 28, 28, 0) == 28);
        check(WoolSpinningProduction.WHEEL.getPlane() == 1);
        check(WoolSpinningProduction.BANK.getWorldPoint().getPlane() == 2);
        ProcessingProfitMethod shrimp = ProcessingProfitMethod.COOK_SHRIMPS;
        check(shrimp.recipe.station() == ProductionRecipe.Station.RANGE);
        check(shrimp.level == 1 && shrimp.minimumSelectionLevel == 34);
        check(shrimp.recipe.requirementsFor(28).equals(Map.of(317, 28L)));
        check(shrimp.recipe.xpPerSuccess() == 30 && shrimp.recipe.successProbability() == 1.0);
        ProcessingProfitMethod swordfish = ProcessingProfitMethod.COOK_SWORDFISH;
        check(swordfish.level == 45 && swordfish.minimumSelectionLevel == 80);
        check(swordfish.recipe.outputId() == 373 && swordfish.recipe.xpPerSuccess() == 140);
        check(jewelleryCount == 15);
        ProductionRecipe goldRing = ProcessingProfitMethod.CRAFT_GOLD_RING.recipe;
        check(goldRing.outputId() == 1635 && goldRing.reusableTools().equals(List.of(1592)));
        check(ProductionBatchCalculator.units(goldRing, id -> 100, id -> 0, 28, 28, 0) == 27);
        ProductionRecipe diamondAmulet = ProcessingProfitMethod.CRAFT_DIAMOND_AMULET.recipe;
        check(diamondAmulet.outputId() == 1681 && diamondAmulet.level() == 70);
        check(diamondAmulet.requirementsFor(13).equals(Map.of(1595, 1L, 2357, 13L, 1601, 13L)));
        check(ProductionBatchCalculator.units(diamondAmulet, id -> 100, id -> 0, 28, 28, 0) == 13);
        check(!diamondAmulet.hasRequirements(id -> id == 1595 ? 0 : 13));
        check(ProcessingProfitMethod.UNCOOKED_MEAT_PIE.firstId == 2315);
        check(TrainingObjectiveScore.score(KspF2pGatheringProfitConfig.Objective.BALANCED,
                100_000, 50_000, 50, 50) == 1);
        check(TrainingObjectiveScore.score(KspF2pGatheringProfitConfig.Objective.GP_PRIORITY,
                100_000, 0, 0, 0) == 0.75);
        check(TrainingObjectiveScore.score(KspF2pGatheringProfitConfig.Objective.XP_PRIORITY,
                0, 50_000, 0, 0) == 0.75);
        check(TrainingObjectiveScore.score(KspF2pGatheringProfitConfig.Objective.BALANCED,
                -100_000, 50_000, -1, 0) == 0);
        check(TrainingObjectiveScore.score(KspF2pGatheringProfitConfig.Objective.COMBINED,
                100_000, 0, 100, 0) == 0.5);
        check(TrainingObjectiveScore.score(KspF2pGatheringProfitConfig.Objective.CUSTOM,
                100_000, 0, 80, 20) == 0.8);
        check(TrainingObjectiveScore.score(KspF2pGatheringProfitConfig.Objective.BALANCED,
                100_000, 0, 80, 20) == 0.8);
        check(TrainingObjectiveScore.prioritizesExperience(
                KspF2pGatheringProfitConfig.Objective.CUSTOM, 20, 80));
        check(!TrainingObjectiveScore.prioritizesExperience(
                KspF2pGatheringProfitConfig.Objective.COMBINED, 20, 80));
        ProcessingProfitMethod dough = ProcessingProfitMethod.BREAD_DOUGH;
        check(ProductionBatchCalculator.units(dough.recipe, id -> 100, id -> 0,
                28, 28, dough.extraSlotsPerAttempt) == 9);
        check(ProductionBatchCalculator.units(dough.recipe, id -> 100, id -> 9,
                10, 28, dough.extraSlotsPerAttempt) == 9);
        check(ProcessingProfitMethod.IRON_BAR.recipe.estimatedXpPerHour() == 5313);

        List<Ingredient> ingredients = new ArrayList<>(List.of(
                new Ingredient(1, 2, false), new Ingredient(2, 1, false),
                new Ingredient(3, 5, true)));
        ProductionRecipe recipe = create(ingredients);
        ingredients.clear();
        check(recipe.ingredients().size() == 3);
        IntUnaryOperator stock = lookup(Map.of(1, 40, 2, 20, 3, 100, 4, 1, 5, 20));
        check(recipe.hasRequirements(stock));
        check(!recipe.hasRequirements(id -> id == 4 ? 0 : stock.applyAsInt(id)));
        check(!recipe.hasRequirements(id -> id == 5 ? 0 : stock.applyAsInt(id)));
        check(ProductionBatchCalculator.units(recipe, stock, id -> 0, 28, 20, 0) == 8);
        check(ProductionBatchCalculator.units(recipe, stock, lookup(Map.of(3, 5, 4, 1, 5, 1)), 27, 20, 0) == 9);
        check(ProductionBatchCalculator.units(recipe, stock, id -> 0, 28, 2, 0) == 2);
        check(ProductionBatchCalculator.units(recipe, id -> id == 4 ? 0 : stock.applyAsInt(id),
                id -> 0, 28, 20, 0) == 0);

        check(recipe.ownedUnits(stock::applyAsInt) == 20);
        check(recipe.ownedUnits(id -> id == 5 ? 2 : stock.applyAsInt(id)) == 2);
        check(recipe.acquisitionCost(2, id -> 0, id -> 10) == 194);
        check(recipe.acquisitionCost(2, stock::applyAsInt, id -> 0) == 4);
        check(recipe.acquisitionCost(2, id -> 0, id -> id == 4 ? 0 : 10) == Long.MAX_VALUE);
        check(recipe.acquisitionCost(Integer.MAX_VALUE, id -> 0, id -> Integer.MAX_VALUE) == Long.MAX_VALUE);
        check(recipe.estimatedProfitPerHour(id -> id == 2 ? 0 : 10, 100).isEmpty());
        check(recipe.estimatedProfitPerHour(id -> 10, 0).isEmpty());
        // Two outputs at 98 GP after tax, half succeed. Nine inputs at 10 GP, plus a 2 GP fee.
        check(recipe.estimatedProfitPerHour(id -> 10, 100).orElseThrow() == 600);
        check(recipe.estimatedProfitPerHour(id -> 100, 100).orElseThrow() == -80400);
        check(recipe.estimatedProfitPerHour(id -> Integer.MAX_VALUE, 100).orElseThrow() == Integer.MIN_VALUE);
        try
        {
            create(List.of(new Ingredient(1, 1, false), new Ingredient(1, 2, false)));
            throw new AssertionError("Duplicate ingredient accepted");
        }
        catch (IllegalArgumentException expected)
        {
            check(expected.getMessage().contains("duplicate"));
        }
        System.out.println("Production recipe and batch tests passed (83 recipes, including 18 legacy definitions).");
    }

    private static ProductionRecipe create(List<Ingredient> inputs)
    {
        return new ProductionRecipe(Skill.CRAFTING, 1, ProductionType.TOOL_BASED, 6, 2,
                inputs, List.of(4), List.of(new Ingredient(5, 1, true)), 20, 100, 0.5,
                ProductionRecipe.Station.NONE, ProductionRecipe.Interface.MAKE_QUANTITY, 2);
    }

    private static IntUnaryOperator lookup(Map<Integer, Integer> quantities)
    {
        return id -> quantities.getOrDefault(id, 0);
    }

    private static void check(boolean passed)
    {
        if (!passed) throw new AssertionError(StackWalker.getInstance().walk(
                frames -> frames.skip(1).findFirst().orElseThrow().toString()));
    }
}
