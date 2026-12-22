package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import net.runelite.client.plugins.microbot.kspsupport.KspGePrices;

import net.runelite.client.config.ConfigSection;
import net.runelite.client.plugins.microbot.kspsupport.KspBreakConfig;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.Range;

@ConfigGroup(KspF2pGatheringProfitConfig.GROUP)
public interface KspF2pGatheringProfitConfig extends Config, KspBreakConfig {

    @ConfigItem(keyName = "priceSource", name = "Price Source",
            description = "Choose CoPilot with Wiki fallback, CoPilot only, Wiki only, GE Guide Prices (Jagex estimates), or RuneLite Prices (cached Wiki valuations). Reference prices are not live trades. Re-start the plugin after changing the source to rebuild any in-progress plan; existing GE offers are not automatically cancelled.",
            position = -100)
    default KspGePrices.PriceSource priceSource() { return KspGePrices.PriceSource.FLIPPING_COPILOT; }

    @ConfigSection(name = "Break Handler", description = "Randomized logout breaks", position = 100)
    String breakHandlerSection = KspBreakConfig.SECTION;

    @ConfigSection(name = "Combat Profit", description = "Monster profit, gear, food and loot controls", position = 50)
    String combatSection = "combatProfit";

    @ConfigSection(name = "Processing Profit", description = "F2P Cooking, Crafting and Smithing", position = 60)
    String processingSection = "processingProfit";

    @ConfigSection(name = "Grand Exchange Automation", description = "Trade only plugin-produced outputs and required inputs", position = 70)
    String geSection = "geAutomation";

    @ConfigSection(name = "Training objectives", description = "Training objectives", position = 45)
    String trainingSection = "training";

    @ConfigSection(name = "Capital management", description = "Capital management", position = 65)
    String capitalSection = "capital";

    @ConfigSection(name = "Overlay", description = "Overlay", position = 80)
    String overlaySection = "overlay";

    String GROUP = "ksp-f2p-gathering-profit";

    enum Objective
    {
        MAX_GP("Profit only"),
        MAX_XP("Experience only"),
        BALANCED("Balanced (saved weights)"),
        GP_PRIORITY("Profit priority"),
        XP_PRIORITY("Experience priority"),
        COMBINED("Combined (50/50)"),
        CUSTOM("Custom weights"),
        CAPITAL_GROWTH("Capital growth");

        private final String label;

        Objective(String label) { this.label = label; }

        @Override
        public String toString() { return label; }
    }
    enum AutoScope { CONFIGURED, GATHERING_ONLY, PROCESSING_ONLY, SKILL_GOALS_ONLY }
    enum SkillMode { AUTO, MINING, WOODCUTTING, FISHING, COMBAT, COOKING, CRAFTING, SMITHING }
    enum MiningTarget { AUTO, COPPER, TIN, IRON, COAL, MITHRIL, ADAMANTITE, RUNITE }
    enum WoodcuttingTarget { AUTO, TREE, OAK, WILLOW, YEW }
    enum FishingTarget { AUTO, SHRIMPS_ANCHOVIES, TROUT_SALMON, LOBSTER, TUNA_SWORDFISH }
    enum CombatStyle { AUTO, MELEE, RANGED }
    enum ProcessingTarget {
        AUTO, CHOCOLATE_DUST, PASTRY_DOUGH, PIE_SHELL, UNCOOKED_BERRY_PIE,
        CHOCOLATE_CAKE, SOFT_CLAY, CUT_SAPPHIRE, CUT_EMERALD,
        CUT_RUBY, CUT_DIAMOND, BRONZE_BAR, IRON_BAR, SILVER_BAR,
        STEEL_BAR, GOLD_BAR, MITHRIL_BAR, ADAMANTITE_BAR, RUNITE_BAR,
        BREAD_DOUGH, PIZZA_BASE, UNCOOKED_MEAT_PIE, MEAT_PIZZA, ANCHOVY_PIZZA,
        STRING_GOLD_AMULET, STRING_SAPPHIRE_AMULET, STRING_EMERALD_AMULET,
        STRING_RUBY_AMULET, STRING_DIAMOND_AMULET,
        CRAFT_GOLD_RING, CRAFT_GOLD_NECKLACE, CRAFT_GOLD_AMULET,
        CRAFT_SAPPHIRE_RING, CRAFT_SAPPHIRE_NECKLACE, CRAFT_SAPPHIRE_AMULET,
        CRAFT_EMERALD_RING, CRAFT_EMERALD_NECKLACE, CRAFT_EMERALD_AMULET,
        CRAFT_RUBY_RING, CRAFT_RUBY_NECKLACE, CRAFT_RUBY_AMULET,
        CRAFT_DIAMOND_RING, CRAFT_DIAMOND_NECKLACE, CRAFT_DIAMOND_AMULET,
        LEATHER_GLOVES, LEATHER_BOOTS, LEATHER_COWL, LEATHER_VAMBRACES,
        LEATHER_BODY, LEATHER_CHAPS, HARDLEATHER_BODY,
        SMITH_BRONZE_DAGGER, SMITH_BRONZE_SCIMITAR, SMITH_BRONZE_WARHAMMER,
        SMITH_BRONZE_PLATEBODY, SMITH_IRON_SCIMITAR, SMITH_IRON_WARHAMMER,
        SMITH_IRON_PLATEBODY, SMITH_STEEL_SCIMITAR, SMITH_STEEL_WARHAMMER,
        SMITH_STEEL_PLATEBODY,
        SMITH_MITHRIL_DAGGER, SMITH_MITHRIL_SCIMITAR,
        SMITH_MITHRIL_WARHAMMER, SMITH_MITHRIL_PLATEBODY,
        SMITH_ADAMANT_DAGGER, SMITH_ADAMANT_SCIMITAR,
        SMITH_ADAMANT_WARHAMMER, SMITH_ADAMANT_PLATEBODY,
        SMITH_RUNE_DAGGER, SMITH_RUNE_SCIMITAR,
        SMITH_RUNE_WARHAMMER, SMITH_RUNE_PLATEBODY, SPIN_WOOL,
        COOK_SHRIMPS, COOK_ANCHOVIES, COOK_SARDINE, COOK_HERRING,
        COOK_TROUT, COOK_PIKE, COOK_SALMON, COOK_TUNA,
        COOK_LOBSTER, COOK_SWORDFISH,
        BAKE_BREAD, BAKE_REDBERRY_PIE, BAKE_MEAT_PIE, BAKE_APPLE_PIE, BAKE_PLAIN_PIZZA, BAKE_CAKE,
        TAN_LEATHER, TAN_HARD_LEATHER
    }
    enum CombatTarget {
        AUTO, CHICKENS, COWS, MONKEYS, BEARS, IMPS, WIZARDS,
        DARK_WIZARDS, ZAMORAK_MONKS, HILL_GIANTS, ELEMENTAL_WIZARDS,
        MOSS_GIANTS, FLESH_CRAWLERS, GIANT_SPIDERS, LESSER_DEMONS,
        CHAOS_DWARVES, ANKOU, OGRESSES, OGRE_SHAMANS
    }

    @ConfigItem(keyName = "skillMode", name = "Skill", description = "AUTO compares F2P gathering and combat profit methods; COMBAT chooses only monsters.", position = 0)
    default SkillMode skillMode() { return SkillMode.AUTO; }

    @ConfigItem(keyName = "objective", name = "Objective", description = "How GP and XP are prioritized.", section = trainingSection, position = 1)
    default Objective objective() { return Objective.BALANCED; }

    @ConfigItem(keyName = "gpWeight", name = "GP weight", description = "GP weight for Custom and the legacy Balanced mode.", section = trainingSection, position = 2)
    @Range(min = 0, max = 100)
    default int gpWeight() { return 60; }

    @ConfigItem(keyName = "xpWeight", name = "XP weight", description = "XP weight for Custom and the legacy Balanced mode.", section = trainingSection, position = 3)
    @Range(min = 0, max = 100)
    default int xpWeight() { return 40; }

    @ConfigItem(keyName = "reevaluateMinutes", name = "Re-evaluate minutes", description = "Refresh market target periodically.", position = 4)
    @Range(min = 1, max = 120)
    default int reevaluateMinutes() { return 10; }

    @ConfigItem(keyName = "miningTarget", name = "Mining target", description = "Mining target or AUTO.", position = 5)
    default MiningTarget miningTarget() { return MiningTarget.AUTO; }

    @ConfigItem(keyName = "woodcuttingTarget", name = "Woodcutting target", description = "Woodcutting target or AUTO.", position = 6)
    default WoodcuttingTarget woodcuttingTarget() { return WoodcuttingTarget.AUTO; }

    @ConfigItem(keyName = "fishingTarget", name = "Fishing target", description = "Fishing target or AUTO.", position = 7)
    default FishingTarget fishingTarget() { return FishingTarget.AUTO; }

    @ConfigItem(keyName = "bankWhenFull", name = "Bank when full", description = "Bank resources rather than drop them.", position = 8)
    default boolean bankWhenFull() { return true; }

    @ConfigItem(keyName = "stopIfMembersWorld", name = "F2P world only", description = "Stop on a members world.", position = 9)
    default boolean stopIfMembersWorld() { return true; }

    @ConfigItem(keyName = "avoidWilderness", name = "Avoid Wilderness", description = "Exclude Wilderness Runite from AUTO.", position = 10)
    default boolean avoidWilderness() { return true; }

    @ConfigItem(keyName = "failureLimit", name = "Failure limit", description = "Consecutive failures before shutdown.", position = 11)
    @Range(min = 2, max = 20)
    default int failureLimit() { return 5; }

    @ConfigItem(keyName = "progressive", name = "Progressive skilling", description = "Automatically upgrade targets as levels unlock.", position = 12)
    default boolean progressive() { return true; }

    @ConfigItem(keyName = "autoLocation", name = "Automatic location", description = "Choose the closest supported location for the selected method.", position = 13)
    default boolean autoLocation() { return true; }

    @ConfigItem(keyName = "worldHop", name = "World hopping", description = "Hop F2P worlds when competition or depleted resources persist.", position = 14)
    default boolean worldHop() { return true; }

    @ConfigItem(keyName = "competitionSeconds", name = "Competition timeout", description = "Seconds without a usable resource before considering a hop.", position = 15)
    @Range(min = 10, max = 180)
    default int competitionSeconds() { return 35; }

    @ConfigItem(keyName = "respawnGraceSeconds", name = "Respawn grace", description = "Wait this long for depleted mining nodes before hopping.", position = 16)
    @Range(min = 5, max = 120)
    default int respawnGraceSeconds() { return 20; }

    @ConfigItem(keyName = "playerCompetitionRadius", name = "Competition radius", description = "Nearby player radius used by competition detection.", position = 17)
    @Range(min = 2, max = 20)
    default int playerCompetitionRadius() { return 7; }

    @ConfigItem(keyName = "wildernessThreatRadius", name = "Wilderness threat radius", description = "Player radius that triggers Runite escape state.", position = 18)
    @Range(min = 4, max = 30)
    default int wildernessThreatRadius() { return 14; }

    @ConfigItem(keyName = "wildernessEscapeHp", name = "Emergency HP %", description = "Runite escape triggers below this HP percentage.", position = 19)
    @Range(min = 10, max = 100)
    default int wildernessEscapeHp() { return 65; }
    @ConfigItem(keyName = "autoIncludeCombat", name = "Combat in Skill AUTO",
            description = "Let Skill=AUTO select combat as well as Mining, Woodcutting and Fishing.", position = 19, section = combatSection)
    default boolean autoIncludeCombat() { return true; }

    @ConfigItem(keyName = "combatTarget", name = "Combat target",
            description = "AUTO selects profitable, level-appropriate targets; dungeon/quest targets require being nearby.", position = 20, section = combatSection)
    default CombatTarget combatTarget() { return CombatTarget.AUTO; }

    @ConfigItem(keyName = "combatStyle", name = "Combat style",
            description = "AUTO selects a suitable melee or Ranged style by your unlocked levels; Magic is not automated.", position = 21, section = combatSection)
    default CombatStyle combatStyle() { return CombatStyle.AUTO; }

    @ConfigItem(keyName = "combatAutoGear", name = "Prepare combat weapon",
            description = "Withdraw and wield a suitable scimitar or bow if no weapon is equipped.", position = 22, section = combatSection)
    default boolean combatAutoGear() { return true; }

    @ConfigItem(keyName = "combatFood", name = "Combat food",
            description = "Food to eat and replenish from the bank. Food must already be in the bank.", position = 23, section = combatSection)
    default String combatFood() { return "Trout"; }

    @Range(min = 10, max = 80)
    @ConfigItem(keyName = "combatEatAtPercent", name = "Eat at HP (%)",
            description = "Heal at or below this health percentage before attacking again.", position = 24, section = combatSection)
    default int combatEatAtPercent() { return 55; }

    @Range(min = 0, max = 100000)
    @ConfigItem(keyName = "combatMinLootGp", name = "Minimum loot (GP)",
            description = "Take owned ground items worth this much or the target's preferred drops.", position = 25, section = combatSection)
    default int combatMinLootGp() { return 250; }

    @Range(min = 5, max = 30)
    @ConfigItem(keyName = "combatAreaRadius", name = "Combat area radius",
            description = "NPC search and target-area radius. No NPC outside this radius is attacked.", position = 26, section = combatSection)
    default int combatAreaRadius() { return 16; }

    @Range(min = 2, max = 20)
    @ConfigItem(keyName = "combatLootRadius", name = "Combat loot radius",
            description = "Maximum distance to search for owned loot around the player.", position = 27, section = combatSection)
    default int combatLootRadius() { return 10; }

    @ConfigItem(keyName = "combatAllowDangerousAuto", name = "Auto-select dangerous combat",
            description = "Opt into auto-selecting nearby ogresses, ankou and other high-risk monsters.", position = 28, section = combatSection)
    default boolean combatAllowDangerousAuto() { return false; }

    @ConfigItem(keyName = "autoIncludeProcessing", name = "Processing in Skill AUTO",
            description = "AUTO compares positive-margin, stocked Cooking/Crafting/Smithing recipes with gathering and combat.", position = 29, section = processingSection)
    default boolean autoIncludeProcessing() { return true; }

    @ConfigItem(keyName = "processingTarget", name = "Processing recipe",
            description = "AUTO chooses a profitable recipe for the selected processing skill.", position = 30, section = processingSection)
    default ProcessingTarget processingTarget() { return ProcessingTarget.AUTO; }

    @ConfigItem(keyName = "geAutoTrade", name = "Enable GE automation",
            description = "Automatically buy missing production inputs and sell tracked outputs.", position = 0, section = geSection)
    default boolean geAutoTrade() { return true; }

    @ConfigItem(keyName = "geAutoBuy", name = "Buy missing inputs",
            description = "Purchase inputs for a positive-margin processing recipe within budget.", position = 1, section = geSection)
    default boolean geAutoBuy() { return true; }

    @ConfigItem(keyName = "geAutoSell", name = "Sell generated outputs",
            description = "Sell tracked loot and products, including existing stock of the selected processing output when restocking.", position = 2, section = geSection)
    default boolean geAutoSell() { return true; }

    @Range(min = 1, max = 500)
    @ConfigItem(keyName = "geBatchUnits", name = "Gathering supply batch units",
            description = "Target quantity for gathering supplies only. Processing purchases are calculated from available coins and spending limits.", position = 3, section = geSection)
    default int geBatchUnits() { return 100; }

    @Range(min = 2, max = 10000)
    @ConfigItem(keyName = "geMinProcessingBatchUnits", name = "Minimum processing buy batch",
            description = "Do not buy inputs for fewer than this many complete production units (minimum 2). Existing stock may still be processed.",
            position = 12, section = geSection)
    default int geMinProcessingBatchUnits() { return 2; }

    @Range(min = 0, max = 10000000)
    @ConfigItem(keyName = "geMaxSpendGp", name = "Max GE spending (GP)",
            description = "Maximum GP for a restock; 0 uses all available bank and inventory coins minus the reserve.", position = 4, section = capitalSection)
    default int geMaxSpendGp() { return 0; }

    @Range(min = 0, max = 10000000)
    @ConfigItem(keyName = "geCoinReserve", name = "Coins to reserve",
            description = "Retain this many coins when purchasing inputs.", position = 5, section = capitalSection)
    default int geCoinReserve() { return 5000; }

    @Range(min = 0, max = 100)
    @ConfigItem(keyName = "geCoinReservePercent", name = "Coin reserve (%)",
            description = "Retain at least this percentage of combined coins, or the fixed reserve if larger. Zero disables the percentage reserve.",
            position = 13, section = capitalSection)
    default int geCoinReservePercent() { return 0; }

    @Range(min = 0, max = 100000)
    @ConfigItem(keyName = "geMinProfitGpHour", name = "Minimum projected GP/h",
            description = "Do not buy inputs unless modeled hourly net margin exceeds this amount.", position = 6, section = geSection)
    default int geMinProfitGpHour() { return 2500; }

    @Range(min = 1, max = 120)
    @ConfigItem(keyName = "geSellIntervalMinutes", name = "Sell interval (minutes)",
            description = "Sell accumulated outputs after this time even without a restock; restocks always sell first.", position = 8, section = geSection)
    default int geSellIntervalMinutes() { return 20; }

    @Range(min = 1, max = 10)
    @ConfigItem(keyName = "geRepriceMinutes", name = "Reprice unfilled offers (min)",
            description = "Minutes before adjusting an unfilled offer (owned GE offers only).",
            position = 9, section = geSection)
    default int geRepriceMinutes() { return 2; }

    @Range(min = 1, max = 50)
    @ConfigItem(keyName = "geRepricePercent", name = "Price adjustment (%)",
            description = "Increase pending buys or decrease pending sells by this percentage, within limits.",
            position = 10, section = geSection)
    default int geRepricePercent() { return 5; }

    @Range(min = 0, max = 10)
    @ConfigItem(keyName = "geMaxReprices", name = "Maximum price adjustments",
            description = "Maximum cancels/relistings per offer. Zero disables automatic repricing.",
            position = 11, section = geSection)
    default int geMaxReprices() { return 3; }


    @ConfigItem(keyName = "miningGoal", name = "Mining goal", description = "Stop selecting Mining at this real level. Zero disables the goal.", section = trainingSection, position = 10)
    @Range(min = 0, max = 99)
    default int miningGoal() { return 0; }

    @ConfigItem(keyName = "woodcuttingGoal", name = "Woodcutting goal", description = "Stop selecting Woodcutting at this real level. Zero disables the goal.", section = trainingSection, position = 11)
    @Range(min = 0, max = 99)
    default int woodcuttingGoal() { return 0; }

    @ConfigItem(keyName = "fishingGoal", name = "Fishing goal", description = "Stop selecting Fishing at this real level. Zero disables the goal.", section = trainingSection, position = 12)
    @Range(min = 0, max = 99)
    default int fishingGoal() { return 0; }

    @ConfigItem(keyName = "cookingGoal", name = "Cooking goal", description = "Stop selecting Cooking at this real level. Zero disables the goal.", section = trainingSection, position = 13)
    @Range(min = 0, max = 99)
    default int cookingGoal() { return 0; }

    @ConfigItem(keyName = "craftingGoal", name = "Crafting goal", description = "Stop selecting Crafting at this real level. Zero disables the goal.", section = trainingSection, position = 14)
    @Range(min = 0, max = 99)
    default int craftingGoal() { return 0; }

    @ConfigItem(keyName = "smithingGoal", name = "Smithing goal", description = "Stop selecting Smithing at this real level. Zero disables the goal.", section = trainingSection, position = 15)
    @Range(min = 0, max = 99)
    default int smithingGoal() { return 0; }

    @ConfigItem(keyName = "coinGoal", name = "Coin goal", description = "Display progress using inventory and cached bank coins. Zero hides progress.", section = capitalSection, position = 14)
    @Range(min = 0, max = 2147483647)
    default int coinGoal() { return 0; }

    @ConfigItem(keyName = "showFinance", name = "Show finance", description = "Display finance on the overlay.", section = overlaySection, position = 0)
    default boolean showFinance() { return true; }

    @ConfigItem(keyName = "showSkills", name = "Show skills", description = "Display skills on the overlay.", section = overlaySection, position = 1)
    default boolean showSkills() { return true; }

    @ConfigItem(keyName = "showProduction", name = "Show production", description = "Display production on the overlay.", section = overlaySection, position = 2)
    default boolean showProduction() { return true; }

    @ConfigItem(keyName = "showDetails", name = "Show details", description = "Display details on the overlay.", section = overlaySection, position = 3)
    default boolean showDetails() { return true; }

    @ConfigItem(keyName = "saveGeHistory", name = "Save GE history",
            description = "Save purchases, receipts, production costs and performance locally by account.",
            section = geSection, position = 14)
    default boolean saveGeHistory() { return false; }

    @ConfigItem(keyName = "allowTrainingLoss", name = "Allow projected losses",
            description = "XP-focused training with owned inputs only. Both projected loss limits must be set.",
            section = trainingSection, position = 4)
    default boolean allowTrainingLoss() { return false; }

    @ConfigItem(keyName = "maxLossHour", name = "Projected loss per hour (GP)",
            description = "Maximum modeled hourly loss at baseline speed.", section = trainingSection, position = 5)
    @Range(min = 0, max = 10000000)
    default int maxLossHour() { return 0; }

    @ConfigItem(keyName = "maxLossSession", name = "Projected session loss (GP)",
            description = "Reserve estimated loss for each inventory before processing.", section = trainingSection, position = 6)
    @Range(min = 0, max = 10000000)
    default int maxLossSession() { return 0; }

    @ConfigItem(keyName = "maxRestockUnits", name = "Maximum processing restock",
            description = "Limit planned recipe units per GE trip. Zero uses the available budget.",
            section = processingSection, position = 15)
    @Range(min = 0, max = 10000)
    default int maxRestockUnits() { return 0; }

    @ConfigItem(keyName = "adaptivePace", name = "Use observed activity speed",
            description = "Use measured gathering sites and production cycles after three samples. Never raises baseline rates.",
            section = processingSection, position = 16)
    default boolean adaptivePace() { return false; }

    @ConfigItem(keyName = "marketScreen", name = "Require market history",
            description = "Require recent hourly output prices, volume and verified GE input limits for restocks.",
            section = processingSection, position = 17)
    default boolean marketScreen() { return false; }

    @ConfigItem(keyName = "pauseOnBurn", name = "Pause after a burnt bake",
            description = "Pause baking for review if a burnt product appears at the expected no-burn level. Otherwise bank it.",
            section = processingSection, position = 18)
    default boolean pauseOnBurn() { return true; }

    @ConfigItem(keyName = "sessionTrends", name = "Record and show session trends",
            description = "Requires Save GE history. Keep up to 30 session summaries with XP, time and GP.",
            section = overlaySection, position = 6)
    default boolean sessionTrends() { return false; }

    @ConfigItem(keyName = "showBasis", name = "Show tracked costs and margins",
            description = "Requires Save GE history. Excludes unmatched stock and unverified receipts.",
            section = overlaySection, position = 5)
    default boolean showBasis() { return false; }

    @ConfigItem(keyName = "autoScope", name = "AUTO activity scope",
            description = "Configured uses existing toggles. Other choices restrict AUTO to the named activities.",
            section = trainingSection, position = 7)
    default AutoScope autoScope() { return AutoScope.CONFIGURED; }

    @ConfigItem(keyName = "preferGoals", name = "Prioritize unfinished goals",
            description = "Rank eligible skills with unfinished goals ahead of other activities in AUTO.",
            section = trainingSection, position = 8)
    default boolean preferGoals() { return false; }

    @ConfigItem(keyName = "stockOnly", name = "Owned processing inputs only",
            description = "Use existing inputs. Skip processing purchases and automatic capital recovery.",
            section = processingSection, position = 19)
    default boolean stockOnly() { return false; }

    @ConfigItem(keyName = "reinvestPercent", name = "Reinvest per restock (%)",
            description = "Use at most this percentage of coins left after reserves, before the spending cap.",
            section = capitalSection, position = 15)
    @Range(min = 0, max = 100)
    default int reinvestPercent() { return 100; }

    @ConfigItem(keyName = "protectCoinGoal", name = "Protect coin goal",
            description = "Keep the coin goal as an additional minimum balance during purchases.",
            section = capitalSection, position = 16)
    default boolean protectCoinGoal() { return false; }

    @ConfigItem(keyName = "allowRangeBurns", name = "Cook before no-burn level",
            description = "Early salmon and redberry pie use estimates and require a fixed recipe with stock-only mode. Burns are banked.",
            section = processingSection, position = 20)
    default boolean allowRangeBurns() { return false; }
}
