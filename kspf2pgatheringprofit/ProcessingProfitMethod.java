package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import net.runelite.api.Skill;
import java.util.ArrayList;
import java.util.List;

/**
 * Supported bank-stock F2P processing recipes. Prices are read at selection
 * time; a recipe with no verified margin must not be run.
 */
public enum ProcessingProfitMethod
{
    CHOCOLATE_DUST(Skill.COOKING, 1, "Chocolate dust", 1975, 1973, 1, 0, 0, "Knife", 946, 1800, false, 0, 1.0),
    PASTRY_DOUGH(Skill.COOKING, 1, "Pastry dough", 1953, 1933, 1, 1937, 1, null, 0, 1200, false, 0, 1.0),
    PIE_SHELL(Skill.COOKING, 1, "Pie shell", 2315, 2313, 1, 1953, 1, null, 0, 1450, false, 0, 1.0),
    UNCOOKED_BERRY_PIE(Skill.COOKING, 10, "Uncooked berry pie", 2321, 2315, 1, 1951, 1, null, 0, 1400, false, 0, 1.0),
    CHOCOLATE_CAKE(Skill.COOKING, 50, "Chocolate cake", 1897, 1891, 1, 1973, 1, null, 0, 1800, false, 30, 1.0),
    SOFT_CLAY(Skill.CRAFTING, 1, "Soft clay", 1761, 434, 1, 1937, 1, null, 0, 1300, false, 0, 1.0),
    CUT_SAPPHIRE(Skill.CRAFTING, 20, "Sapphire", 1607, 1623, 1, 0, 0, "Chisel", 1755, 2000, false, 50, 1.0),
    CUT_EMERALD(Skill.CRAFTING, 27, "Emerald", 1605, 1621, 1, 0, 0, "Chisel", 1755, 2000, false, 67.5, 1.0),
    CUT_RUBY(Skill.CRAFTING, 34, "Ruby", 1603, 1619, 1, 0, 0, "Chisel", 1755, 2000, false, 85, 1.0),
    CUT_DIAMOND(Skill.CRAFTING, 43, "Diamond", 1601, 1617, 1, 0, 0, "Chisel", 1755, 2000, false, 107.5, 1.0),
    BRONZE_BAR(Skill.SMITHING, 1, "Bronze bar", 2349, 436, 1, 438, 1, null, 0, 900, true, 6.2, 1.0),
    IRON_BAR(Skill.SMITHING, 15, "Iron bar", 2351, 440, 1, 0, 0, null, 0, 850, true, 12.5, 0.5),
    SILVER_BAR(Skill.SMITHING, 20, "Silver bar", 2355, 442, 1, 0, 0, null, 0, 900, true, 13.7, 1.0),
    STEEL_BAR(Skill.SMITHING, 30, "Steel bar", 2353, 440, 1, 453, 2, null, 0, 850, true, 17.5, 1.0),
    GOLD_BAR(Skill.SMITHING, 40, "Gold bar", 2357, 444, 1, 0, 0, null, 0, 900, true, 22.5, 1.0),
    MITHRIL_BAR(Skill.SMITHING, 50, "Mithril bar", 2359, 447, 1, 453, 4, null, 0, 650, true, 30, 1.0),
    ADAMANTITE_BAR(Skill.SMITHING, 70, "Adamantite bar", 2361, 449, 1, 453, 6, null, 0, 550, true, 37.5, 1.0),
    RUNITE_BAR(Skill.SMITHING, 85, "Runite bar", 2363, 451, 1, 453, 8, null, 0, 450, true, 50, 1.0),
    BREAD_DOUGH(Skill.COOKING, 1, "Bread dough", 2307, 1933, 1, 1937, 1, null, 0, 1200, false, 0, 1.0),
    PIZZA_BASE(Skill.COOKING, 1, "Pizza base", 2283, 1933, 1, 1937, 1, null, 0, 1200, false, 0, 1.0),
    UNCOOKED_MEAT_PIE(Skill.COOKING, 20, "Uncooked meat pie", 2319, 2315, 1, 2142, 1, null, 0, 1400, false, 0, 1.0),
    MEAT_PIZZA(Skill.COOKING, 45, "Meat pizza", 2293, 2289, 1, 2142, 1, null, 0, 1400, false, 26, 1.0),
    ANCHOVY_PIZZA(Skill.COOKING, 55, "Anchovy pizza", 2297, 2289, 1, 319, 1, null, 0, 1400, false, 39, 1.0),
    STRING_GOLD_AMULET(Skill.CRAFTING, 1, "Gold amulet", 1692, 1673, 1, 1759, 1, null, 0, 1600, false, 4, 1.0),
    STRING_SAPPHIRE_AMULET(Skill.CRAFTING, 1, "Sapphire amulet", 1694, 1675, 1, 1759, 1, null, 0, 1600, false, 4, 1.0),
    STRING_EMERALD_AMULET(Skill.CRAFTING, 1, "Emerald amulet", 1696, 1677, 1, 1759, 1, null, 0, 1600, false, 4, 1.0),
    STRING_RUBY_AMULET(Skill.CRAFTING, 1, "Ruby amulet", 1698, 1679, 1, 1759, 1, null, 0, 1600, false, 4, 1.0),
    STRING_DIAMOND_AMULET(Skill.CRAFTING, 1, "Diamond amulet", 1700, 1681, 1, 1759, 1, null, 0, 1600, false, 4, 1.0),

    CRAFT_GOLD_RING(5, "Gold ring", 1635, 0, "Ring mould", 1592, 15.0),
    CRAFT_GOLD_NECKLACE(6, "Gold necklace", 1654, 0, "Necklace mould", 1597, 20.0),
    CRAFT_GOLD_AMULET(8, "Gold amulet (u)", 1673, 0, "Amulet mould", 1595, 30.0),
    CRAFT_SAPPHIRE_RING(20, "Sapphire ring", 1637, 1607, "Ring mould", 1592, 40.0),
    CRAFT_SAPPHIRE_NECKLACE(22, "Sapphire necklace", 1656, 1607, "Necklace mould", 1597, 55.0),
    CRAFT_SAPPHIRE_AMULET(24, "Sapphire amulet (u)", 1675, 1607, "Amulet mould", 1595, 65.0),
    CRAFT_EMERALD_RING(27, "Emerald ring", 1639, 1605, "Ring mould", 1592, 55.0),
    CRAFT_EMERALD_NECKLACE(29, "Emerald necklace", 1658, 1605, "Necklace mould", 1597, 60.0),
    CRAFT_EMERALD_AMULET(31, "Emerald amulet (u)", 1677, 1605, "Amulet mould", 1595, 70.0),
    CRAFT_RUBY_RING(34, "Ruby ring", 1641, 1603, "Ring mould", 1592, 70.0),
    CRAFT_RUBY_NECKLACE(40, "Ruby necklace", 1660, 1603, "Necklace mould", 1597, 75.0),
    CRAFT_RUBY_AMULET(50, "Ruby amulet (u)", 1679, 1603, "Amulet mould", 1595, 85.0),
    CRAFT_DIAMOND_RING(43, "Diamond ring", 1643, 1601, "Ring mould", 1592, 85.0),
    CRAFT_DIAMOND_NECKLACE(56, "Diamond necklace", 1662, 1601, "Necklace mould", 1597, 90.0),
    CRAFT_DIAMOND_AMULET(70, "Diamond amulet (u)", 1681, 1601, "Amulet mould", 1595, 100.0),

    LEATHER_GLOVES(1, "Leather gloves", 1059, 1741, 13.8),
    LEATHER_BOOTS(7, "Leather boots", 1061, 1741, 16.3),
    LEATHER_COWL(9, "Leather cowl", 1167, 1741, 18.5),
    LEATHER_VAMBRACES(11, "Leather vambraces", 1063, 1741, 22),
    LEATHER_BODY(14, "Leather body", 1129, 1741, 25),
    LEATHER_CHAPS(18, "Leather chaps", 1095, 1741, 27),
    HARDLEATHER_BODY(28, "Hardleather body", 1131, 1743, 35),

    SMITH_BRONZE_DAGGER(1, "Bronze dagger", 1205, 2349, 1, 12.5, 9),
    SMITH_BRONZE_SCIMITAR(5, "Bronze scimitar", 1321, 2349, 2, 25.0, 11),
    SMITH_BRONZE_WARHAMMER(9, "Bronze warhammer", 1337, 2349, 3, 37.5, 16),
    SMITH_BRONZE_PLATEBODY(18, "Bronze platebody", 1117, 2349, 5, 62.5, 22),
    SMITH_IRON_SCIMITAR(20, "Iron scimitar", 1323, 2351, 2, 50.0, 11),
    SMITH_IRON_WARHAMMER(24, "Iron warhammer", 1335, 2351, 3, 75.0, 16),
    SMITH_IRON_PLATEBODY(33, "Iron platebody", 1115, 2351, 5, 125.0, 22),
    SMITH_STEEL_SCIMITAR(35, "Steel scimitar", 1325, 2353, 2, 75.0, 11),
    SMITH_STEEL_WARHAMMER(39, "Steel warhammer", 1339, 2353, 3, 112.5, 16),
    SMITH_STEEL_PLATEBODY(48, "Steel platebody", 1119, 2353, 5, 187.5, 22),

    SMITH_MITHRIL_DAGGER(50, "Mithril dagger", 1209, 2359, 1, 50.0, 9),
    SMITH_MITHRIL_SCIMITAR(55, "Mithril scimitar", 1329, 2359, 2, 100.0, 11),
    SMITH_MITHRIL_WARHAMMER(59, "Mithril warhammer", 1343, 2359, 3, 150.0, 16),
    SMITH_MITHRIL_PLATEBODY(68, "Mithril platebody", 1121, 2359, 5, 250.0, 22),
    SMITH_ADAMANT_DAGGER(70, "Adamant dagger", 1211, 2361, 1, 62.5, 9),
    SMITH_ADAMANT_SCIMITAR(75, "Adamant scimitar", 1331, 2361, 2, 125.0, 11),
    SMITH_ADAMANT_WARHAMMER(79, "Adamant warhammer", 1345, 2361, 3, 187.5, 16),
    SMITH_ADAMANT_PLATEBODY(88, "Adamant platebody", 1123, 2361, 5, 312.5, 22),
    SMITH_RUNE_DAGGER(85, "Rune dagger", 1213, 2363, 1, 75.0, 9),
    SMITH_RUNE_SCIMITAR(90, "Rune scimitar", 1333, 2363, 2, 150.0, 11),
    SMITH_RUNE_WARHAMMER(94, "Rune warhammer", 1347, 2363, 3, 225.0, 16),
    SMITH_RUNE_PLATEBODY(99, "Rune platebody", 1127, 2363, 5, 375.0, 22),

    SPIN_WOOL(Skill.CRAFTING, 1, "Ball of wool", 1759, 1737, 1, 0, 0, null, 0,
            950, ProductionType.SPINNING, 2.5, 1.0, 0),

    COOK_SHRIMPS(1, 34, "Shrimps", 315, 317, 30),
    COOK_ANCHOVIES(1, 34, "Anchovies", 319, 321, 30),
    COOK_SARDINE(1, 38, "Sardine", 325, 327, 40),
    COOK_HERRING(5, 41, "Herring", 347, 345, 50),
    COOK_TROUT(15, 49, "Trout", 333, 335, 70),
    COOK_PIKE(20, 54, "Pike", 351, 349, 80),
    COOK_SALMON(25, 58, "Salmon", 329, 331, 90),
    COOK_TUNA(30, 63, "Tuna", 361, 359, 100),
    COOK_LOBSTER(40, 74, "Lobster", 379, 377, 120),
    COOK_SWORDFISH(45, 80, "Swordfish", 373, 371, 140),

    BAKE_BREAD(1, 38, "Bread", 2309, 2307, 40),
    BAKE_REDBERRY_PIE(10, 45, "Redberry pie", 2325, 2321, 78),
    BAKE_MEAT_PIE(20, 54, "Meat pie", 2327, 2319, 110),
    BAKE_APPLE_PIE(30, 63, "Apple pie", 2323, 2317, 130),
    BAKE_PLAIN_PIZZA(35, 68, "Plain pizza", 2289, 2287, 143),
    BAKE_CAKE(40, 74, "Cake", 1891, 1889, 180),

    TAN_LEATHER(Skill.CRAFTING, 1, "Leather", 1741, 1739, 1, 0, 0, null, 0,
            1500, ProductionType.TANNING, 0, 1.0, 0),
    TAN_HARD_LEATHER(Skill.CRAFTING, 1, "Hard leather", 1743, 1739, 1, 0, 0, null, 0,
            1500, ProductionType.TANNING, 0, 1.0, 0);

    public final Skill skill;
    public final int level;
    public final String outputName;
    public final int outputId;
    public final int firstId, firstAmount, secondId, secondAmount;
    public final String toolName;
    public final int toolId, unitsHour;
    public final boolean furnace;

    /** Read-only recipe metadata; legacy fields remain source compatible. */
    public enum ProductionType { INVENTORY_COMBINATION, TOOL_BASED, FURNACE_SMELTING, JEWELLERY, LEATHER_CRAFTING, SPINNING, COOKING, ANVIL_SMITHING, TANNING }

    public static final class Ingredient
    {
        public final int itemId;
        public final int quantity;
        public final boolean stackable;
        final int attemptsPerUse;

        public Ingredient(int itemId, int quantity, boolean stackable)
        {
            this(itemId, quantity, stackable, 1);
        }

        Ingredient(int itemId, int quantity, boolean stackable, int attemptsPerUse)
        {
            if (itemId <= 0 || quantity <= 0 || attemptsPerUse <= 0)
                throw new IllegalArgumentException("Invalid ingredient");
            this.attemptsPerUse = attemptsPerUse;
            this.itemId = itemId;
            this.quantity = quantity;
            this.stackable = stackable;
        }

        long requiredFor(long attempts)
        {
            if (attempts <= 0) return 0;
            // A partially used stack's first unit may have only one use left.
            return attemptsPerUse == 1 ? attempts * quantity
                    : (1 + (attempts + attemptsPerUse - 2) / attemptsPerUse) * quantity;
        }

        long supportedAttempts(long stock)
        {
            long units = Math.max(0, stock) / quantity;
            return units == 0 ? 0 : 1 + (Math.min(units, Integer.MAX_VALUE) - 1) * attemptsPerUse;
        }
    }

    public final ProductionType productionType;
    public final List<Ingredient> ingredients;
    public final int outputQuantity;
    public final List<Integer> reusableTools;
    final ProductionRecipe recipe;
    final int extraSlotsPerAttempt;
    final int anvilProductChild;
    final int minimumSelectionLevel;

    ProcessingProfitMethod(int level, int noBurnLevel, String outputName, int outputId,
                           int rawId, double xp)
    {
        this(Skill.COOKING, level, outputName, outputId, rawId, 1, 0, 0,
                null, 0, 1000, ProductionType.COOKING, xp, 1.0, 0, noBurnLevel);
    }

    ProcessingProfitMethod(int level, String outputName, int outputId, int barId,
                           int bars, double xp, int productChild)
    {
        this(Skill.SMITHING, level, outputName, outputId, barId, bars, 0, 0,
                "Hammer", 2347, 450, ProductionType.ANVIL_SMITHING, xp, 1.0, productChild);
    }

    ProcessingProfitMethod(int level, String outputName, int outputId, int leatherId, double xp)
    {
        this(Skill.CRAFTING, level, outputName, outputId, leatherId, 1, 0, 0,
                "Needle", 1733, 1400, ProductionType.LEATHER_CRAFTING, xp, 1.0, 0);
    }

    ProcessingProfitMethod(int level, String outputName, int outputId, int gemId,
                           String mouldName, int mouldId, double xp)
    {
        this(Skill.CRAFTING, level, outputName, outputId, 2357, 1, gemId, gemId == 0 ? 0 : 1,
                mouldName, mouldId, 550, ProductionType.JEWELLERY, xp, 1.0, 0);
    }

    ProcessingProfitMethod(Skill skill, int level, String outputName, int outputId,
                           int firstId, int firstAmount, int secondId, int secondAmount,
                           String toolName, int toolId, int unitsHour, boolean furnace, double xp, double successProbability)
    {
        this(skill, level, outputName, outputId, firstId, firstAmount, secondId, secondAmount,
                toolName, toolId, unitsHour, furnace ? ProductionType.FURNACE_SMELTING
                        : toolId > 0 ? ProductionType.TOOL_BASED : ProductionType.INVENTORY_COMBINATION,
                xp, successProbability, 0);
    }

    ProcessingProfitMethod(Skill skill, int level, String outputName, int outputId,
                           int firstId, int firstAmount, int secondId, int secondAmount,
                           String toolName, int toolId, int unitsHour, ProductionType productionType,
                           double xp, double successProbability, int anvilProductChild)
    {
        this(skill, level, outputName, outputId, firstId, firstAmount, secondId, secondAmount,
                toolName, toolId, unitsHour, productionType, xp, successProbability, anvilProductChild, level);
    }

    ProcessingProfitMethod(Skill skill, int level, String outputName, int outputId,
                           int firstId, int firstAmount, int secondId, int secondAmount,
                           String toolName, int toolId, int unitsHour, ProductionType productionType,
                           double xp, double successProbability, int anvilProductChild, int minimumSelectionLevel)
    {
        this.skill = skill;
        this.level = level;
        if (minimumSelectionLevel < level || minimumSelectionLevel > 99)
            throw new IllegalArgumentException("Invalid production selection level");
        this.minimumSelectionLevel = minimumSelectionLevel;
        this.outputName = outputName;
        this.outputId = outputId;
        this.firstId = firstId;
        this.firstAmount = firstAmount;
        this.secondId = secondId;
        this.secondAmount = secondAmount;
        this.toolName = toolName;
        this.toolId = toolId;
        this.unitsHour = unitsHour;
        this.productionType = productionType;
        this.anvilProductChild = anvilProductChild;
        this.furnace = productionType == ProductionType.FURNACE_SMELTING;
        boolean jewellery = productionType == ProductionType.JEWELLERY;
        boolean anvil = productionType == ProductionType.ANVIL_SMITHING;
        boolean spinning = productionType == ProductionType.SPINNING;
        boolean tanning = productionType == ProductionType.TANNING;
        boolean cooking = productionType == ProductionType.COOKING;
        List<Ingredient> inputs = new ArrayList<>();
        if (firstId > 0 && firstAmount > 0) inputs.add(new Ingredient(firstId, firstAmount, false));
        if (secondId > 0 && secondAmount > 0) inputs.add(new Ingredient(secondId, secondAmount, false));
        // Flour and water leave an empty pot and jug in addition to the dough.
        // Baking a cake also returns a cake tin.
        this.extraSlotsPerAttempt = (firstId == 1933 && secondId == 1937) || firstId == 1889 ? 1 : 0;
        this.recipe = new ProductionRecipe(skill, level, productionType, outputId, 1, inputs,
                toolId > 0 ? List.of(toolId) : List.of(),
                productionType == ProductionType.LEATHER_CRAFTING
                        ? List.of(new Ingredient(1734, 1, true, 5)) : List.of(),
                xp, unitsHour, successProbability,
                tanning ? ProductionRecipe.Station.TANNER : anvil ? ProductionRecipe.Station.ANVIL
                        : spinning ? ProductionRecipe.Station.SPINNING_WHEEL
                        : cooking ? ProductionRecipe.Station.RANGE
                        : furnace || jewellery ? ProductionRecipe.Station.FURNACE : ProductionRecipe.Station.NONE,
                tanning ? ProductionRecipe.Interface.TAN_ALL : anvil ? ProductionRecipe.Interface.ANVIL_SMITHING
                        : jewellery ? ProductionRecipe.Interface.GOLD_JEWELLERY
                        : furnace ? ProductionRecipe.Interface.FURNACE_SMELTING : ProductionRecipe.Interface.MAKE_QUANTITY,
                tanning ? TanningProduction.fee(outputId) : 0);
        this.ingredients = recipe.ingredients();
        this.outputQuantity = recipe.outputQuantity();
        this.reusableTools = recipe.reusableTools();
    }
}
