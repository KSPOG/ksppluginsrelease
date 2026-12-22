package net.runelite.client.plugins.microbot.kspbankseller;

import net.runelite.client.plugins.microbot.kspsupport.KspGePrices;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.Range;

@ConfigGroup(BankSellerConfig.GROUP)
public interface BankSellerConfig extends Config {

    @ConfigItem(keyName = "priceSource", name = "Price Source",
            description = "Choose CoPilot with Wiki fallback, CoPilot only, Wiki only, GE Guide Prices (Jagex estimates), or RuneLite Prices (cached Wiki valuations). Reference prices are not live trades. Re-start the plugin after changing the source to rebuild any in-progress plan; existing GE offers are not automatically cancelled.",
            position = -100)
    default KspGePrices.PriceSource priceSource() { return KspGePrices.PriceSource.FLIPPING_COPILOT; }

    String GROUP = "kspbankseller";

    @ConfigItem(keyName = "publicFeedEnabled", name = "Enable Copilot public data",
            description = "Enable only if permitted to use the provider's public market data.", position = 0)
    default boolean publicFeedEnabled() { return false; }

    @ConfigItem(keyName = "executeSales", name = "Automatically sell bank items",
            description = "WARNING: sells eligible bank assets for GP. Review exclusions before enabling. Start at the Grand Exchange.", position = 1)
    default boolean executeSales() { return false; }

    @ConfigItem(keyName = "quickSell", name = "Quick sell",
            description = "Use Copilot's recent low price. When disabled use the recent high price. Neither guarantees a fill.", position = 2)
    default boolean quickSell() { return false; }

    @Range(min = 1, max = 120)
    @ConfigItem(keyName = "maxPriceAgeMinutes", name = "Maximum price age (minutes)",
            description = "Both sides of the Copilot quote must be recent.", position = 3)
    default int maxPriceAgeMinutes() { return 30; }

    @ConfigItem(keyName = "excludeItems", name = "Protected items",
            description = "Comma-separated exact item IDs or names (case insensitive). Coins, platinum tokens and untradeables are always protected.", position = 4)
    default String excludeItems() { return ""; }

    @Range(min = 0, max = Integer.MAX_VALUE)
    @ConfigItem(keyName = "keepEach", name = "Keep per item",
            description = "Withdraw-All cannot leave a partial reserve. If greater than zero, all stacks are skipped; set to 0 to sell entire stacks.", position = 5)
    default int keepEach() { return 0; }

    @Range(min = 1, max = Integer.MAX_VALUE)
    @ConfigItem(keyName = "maxBatch", name = "Maximum units per whole stack",
            description = "Skip bank stacks larger than this limit; never use Withdraw-X to split them.", position = 6)
    default int maxBatch() { return Integer.MAX_VALUE; }

    @Range(min = 1, max = Integer.MAX_VALUE)
    @ConfigItem(keyName = "minUnitPrice", name = "Minimum unit price (GP)",
            description = "Ignore eligible items with a Copilot sell quote below this threshold.", position = 7)
    default int minUnitPrice() { return 1; }

    @Range(min = 1, max = 8)
    @ConfigItem(keyName = "maxConcurrentOffers", name = "Maximum concurrent offers",
            description = "Limit active offers, not inventory withdrawals. Respects F2P and members slot limits; bank trips fill available inventory spaces.", position = 8)
    default int maxConcurrentOffers() { return 8; }

    @ConfigItem(keyName = "collectUnmanagedOffers", name = "Collect all GE results",
            description = "Use the global Collect-to-bank action even if other offers are present. Never modifies or cancels them; their proceeds are not counted as seller revenue.", position = 9)
    default boolean collectUnmanagedOffers() { return true; }

    @ConfigItem(keyName = "showOverlay", name = "Show overlay",
            description = "Show current sale, actual units sold and collected GP.", position = 10)
    default boolean showOverlay() { return true; }
}
