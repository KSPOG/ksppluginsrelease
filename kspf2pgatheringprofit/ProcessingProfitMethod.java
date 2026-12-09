package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import net.runelite.api.Skill;

/**
 * Supported bank-stock F2P processing recipes. Prices are read at selection
 * time; a recipe with no verified margin must not be run.
 */
public enum ProcessingProfitMethod
{
    CHOCOLATE_DUST(Skill.COOKING, 1, "Chocolate dust", 1975, 1973, 1, 0, 0, "Knife", 946, 1800, false),
    PASTRY_DOUGH(Skill.COOKING, 1, "Pastry dough", 1953, 1933, 1, 1937, 1, null, 0, 1200, false),
    PIE_SHELL(Skill.COOKING, 1, "Pie shell", 2315, 2313, 1, 1953, 1, null, 0, 1450, false),
    UNCOOKED_BERRY_PIE(Skill.COOKING, 10, "Uncooked berry pie", 2321, 2315, 1, 1951, 1, null, 0, 1400, false),
    CHOCOLATE_CAKE(Skill.COOKING, 50, "Chocolate cake", 1897, 1891, 1, 1973, 1, null, 0, 1800, false),
    SOFT_CLAY(Skill.CRAFTING, 1, "Soft clay", 1761, 434, 1, 1937, 1, null, 0, 1300, false),
    CUT_SAPPHIRE(Skill.CRAFTING, 20, "Sapphire", 1607, 1623, 1, 0, 0, "Chisel", 1755, 2000, false),
    CUT_EMERALD(Skill.CRAFTING, 27, "Emerald", 1605, 1621, 1, 0, 0, "Chisel", 1755, 2000, false),
    CUT_RUBY(Skill.CRAFTING, 34, "Ruby", 1603, 1619, 1, 0, 0, "Chisel", 1755, 2000, false),
    CUT_DIAMOND(Skill.CRAFTING, 43, "Diamond", 1601, 1617, 1, 0, 0, "Chisel", 1755, 2000, false),
    BRONZE_BAR(Skill.SMITHING, 1, "Bronze bar", 2349, 436, 1, 438, 1, null, 0, 900, true),
    IRON_BAR(Skill.SMITHING, 15, "Iron bar", 2351, 440, 1, 0, 0, null, 0, 850, true),
    SILVER_BAR(Skill.SMITHING, 20, "Silver bar", 2355, 442, 1, 0, 0, null, 0, 900, true),
    STEEL_BAR(Skill.SMITHING, 30, "Steel bar", 2353, 440, 1, 453, 2, null, 0, 850, true),
    GOLD_BAR(Skill.SMITHING, 40, "Gold bar", 2357, 444, 1, 0, 0, null, 0, 900, true),
    MITHRIL_BAR(Skill.SMITHING, 50, "Mithril bar", 2359, 447, 1, 453, 4, null, 0, 650, true),
    ADAMANTITE_BAR(Skill.SMITHING, 70, "Adamantite bar", 2361, 449, 1, 453, 6, null, 0, 550, true),
    RUNITE_BAR(Skill.SMITHING, 85, "Runite bar", 2363, 451, 1, 453, 8, null, 0, 450, true);

    public final Skill skill;
    public final int level;
    public final String outputName;
    public final int outputId;
    public final int firstId, firstAmount, secondId, secondAmount;
    public final String toolName;
    public final int toolId, unitsHour;
    public final boolean furnace;

    ProcessingProfitMethod(Skill skill, int level, String outputName, int outputId,
                           int firstId, int firstAmount, int secondId, int secondAmount,
                           String toolName, int toolId, int unitsHour, boolean furnace)
    {
        this.skill = skill;
        this.level = level;
        this.outputName = outputName;
        this.outputId = outputId;
        this.firstId = firstId;
        this.firstAmount = firstAmount;
        this.secondId = secondId;
        this.secondAmount = secondAmount;
        this.toolName = toolName;
        this.toolId = toolId;
        this.unitsHour = unitsHour;
        this.furnace = furnace;
    }
}
