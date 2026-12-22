package net.runelite.client.plugins.microbot.kspkebabbuyer;

import net.runelite.client.config.ConfigItem;

import net.runelite.client.plugins.microbot.kspsupport.KspGePrices;

import net.runelite.client.config.ConfigSection;
import net.runelite.client.plugins.microbot.kspsupport.KspBreakConfig;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;

@ConfigGroup("KspKebabBuyer")
public interface KspKebabBuyerConfig extends Config, KspBreakConfig {

    @ConfigItem(keyName="priceSource", name="Price Source",
            description="GE price source for estimated GP and profit. CoPilot + Wiki fallback is recommended; GE Guide and RuneLite are reference estimates; missing strict-source quotes leave estimates unavailable, not gameplay blocked.", position=-100)
    default KspGePrices.PriceSource priceSource() { return KspGePrices.PriceSource.FLIPPING_COPILOT; }

    @ConfigSection(name = "Break Handler", description = "Randomized logout breaks", position = 100)
    String breakHandlerSection = KspBreakConfig.SECTION;

}
