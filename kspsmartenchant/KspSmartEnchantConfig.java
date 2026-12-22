package net.runelite.client.plugins.microbot.kspsmartenchant;

import net.runelite.client.plugins.microbot.kspsupport.KspGePrices;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import net.runelite.client.config.Range;
import net.runelite.client.plugins.microbot.kspsupport.KspBreakConfig;

@ConfigGroup("kspSmartEnchant")
public interface KspSmartEnchantConfig extends Config, KspBreakConfig {

    @ConfigItem(keyName = "priceSource", name = "Price Source",
            description = "Choose CoPilot with Wiki fallback, CoPilot only, Wiki only, GE Guide Prices (Jagex estimates), or RuneLite Prices (cached Wiki valuations). Reference prices are not live trades. Re-start the plugin after changing the source to rebuild any in-progress plan; existing GE offers are not automatically cancelled.",
            position = -100)
    default KspGePrices.PriceSource priceSource() { return KspGePrices.PriceSource.FLIPPING_COPILOT; }

    @ConfigSection(name = "Recipe", description = "Choose what to enchant", position = 0)
    String RECIPE = "recipe";
    @ConfigSection(name = "Market & budget", description = "Grand Exchange safeguards", position = 1)
    String MARKET = "market";
    @ConfigSection(name = "Bank & casting", description = "Processing behaviour", position = 2)
    String BANK = "bank";
    @ConfigSection(name = "Break Handler", description = "KSP shared break handler", position = 100)
    String breakHandlerSection = KspBreakConfig.SECTION;

    @ConfigItem(keyName="recipeSelection", name="Recipe selection", description="Automatic selection or a single fixed output.", section=RECIPE, position=0)
    default EnchantRecipe recipeSelection() { return EnchantRecipe.AUTOMATIC; }
    @ConfigItem(keyName="priority", name="Automatic priority", description="All automatic modes obey minimum profit gates.", section=RECIPE, position=1)
    default EnchantPriority priority() { return EnchantPriority.BALANCED; }
    @ConfigItem(keyName="allowLossInFixedMode", name="Allow loss in fixed mode", description="Explicitly allow a fixed recipe below configured profit gates. Automatic recipes never bypass the gates for purchases.", section=RECIPE, position=2)
    default boolean allowLossInFixedMode() { return false; }
    @ConfigItem(keyName="useLossMakingBankStock", name="Process below-gate bank stock", description="Use complete input batches already owned even if their replacement-cost quote is below the gate.", section=RECIPE, position=3)
    default boolean useLossMakingBankStock() { return false; }

    @Range(min=0,max=1000000)
    @ConfigItem(keyName="minProfit", name="Minimum profit / item", description="Minimum GP margin after rune costs, markup, discount and tax.", section=MARKET, position=0)
    default int minProfit() { return 10; }
    @Range(min=0,max=100)
    @ConfigItem(keyName="minRoi", name="Minimum ROI (%)", description="Minimum percentage return per cast.", section=MARKET, position=1)
    default int minRoi() { return 1; }
    @Range(min=0,max=10000000)
    @ConfigItem(keyName="minGpHour", name="Minimum projected GP/h", description="Optional hourly-profit floor.", section=MARKET, position=2)
    default int minGpHour() { return 0; }
    @Range(min=0,max=20)
    @ConfigItem(keyName="buyMarkup", name="Buy markup (%)", description="Added to live low-side passive buy quote before budget and profit calculations.", section=MARKET, position=3)
    default int buyMarkup() { return 0; }
    @Range(min=0,max=20)
    @ConfigItem(keyName="sellDiscount", name="Sell discount (%)", description="Subtracted from live high-side passive sell quote before profit calculations.", section=MARKET, position=4)
    default int sellDiscount() { return 0; }
    @Range(min=0,max=2000000000)
    @ConfigItem(keyName="cashReserve", name="Cash reserve", description="Leave these coins unspent.", section=MARKET, position=5)
    default int cashReserve() { return 10000; }
    @Range(min=1,max=100)
    @ConfigItem(keyName="maxSpendPercent", name="Max spend (%)", description="Percentage of cash above reserve committed to a restock plan.", section=MARKET, position=6)
    default int maxSpendPercent() { return 85; }
    @Range(min=1,max=1000)
    @ConfigItem(keyName="maxRestock", name="Max items per restock", description="Upper bound on jewellery quantities replenished per plan.", section=MARKET, position=7)
    default int maxRestock() { return 500; }
    @Range(min=1,max=100)
    @ConfigItem(keyName="minRestock", name="Minimum restock items", description="Avoid repeated uneconomic single-item restocks.", section=MARKET, position=8)
    default int minRestock() { return 5; }
    @Range(min=15,max=300)
    @ConfigItem(keyName="priceRefresh", name="Market recheck (seconds)", description="Delay after a market scan finds no valid route.", section=MARKET, position=9)
    default int priceRefresh() { return 60; }
    @Range(min=5,max=120)
    @ConfigItem(keyName="quoteMaxAge", name="Maximum trade quote age (minutes)", description="Reject old individual Wiki trade prices.", section=MARKET, position=10)
    default int quoteMaxAge() { return 30; }
    @Range(min=15,max=300)
    @ConfigItem(keyName="offerTimeout", name="GE offer timeout (seconds)", description="Time without progress per GE slot. Modify stalled offers in place; collect the completed wave and replan when needed.", section=MARKET, position=11)
    default int offerTimeout() { return 60; }

    @ConfigItem(keyName="buyMissingInputs", name="Buy missing inputs", description="Use the Grand Exchange to replenish jewellery and paid runes.", section=BANK, position=0)
    default boolean buyMissingInputs() { return true; }
    @ConfigItem(keyName="autoSellOutput", name="Auto-sell produced jewellery", description="Sell output before committing fresh cash.", section=BANK, position=1)
    default boolean autoSellOutput() { return true; }
    @ConfigItem(keyName="sellExistingOutputs", name="Also sell pre-existing outputs", description="Sell supported enchanted jewellery already owned before this session. Enabled by default; disable to protect existing bank stock. Fixed mode only sells the selected output.", section=BANK, position=2)
    default boolean sellExistingOutputs() { return true; }
    @ConfigItem(keyName="bankWholeInventory", name="Bank whole inventory", description="Deposit inventory before preparing; otherwise bank only supported inputs, runes, outputs and coins.", section=BANK, position=3)
    default boolean bankWholeInventory() { return true; }
    @ConfigItem(keyName="equipBankedStaff", name="Equip basic banked elemental staff", description="Consider basic elemental staves already owned and equip one if it improves the quote. Never buys or sells staves.", section=BANK, position=4)
    default boolean equipBankedStaff() { return true; }
    @ConfigItem(keyName="activeCasting", name="Active casting", description="Recast after confirmed conversion and the three-tick spell interval. Disabled uses the game's automatic enchantment.", section=BANK, position=5)
    default boolean activeCasting() { return true; }
    @Range(min=1,max=20)
    @ConfigItem(keyName="bankOverhead", name="Estimated bank seconds", description="Bank time for projected rates, rather than a fixed artificial wait.", section=BANK, position=6)
    default int bankOverhead() { return 5; }
}
