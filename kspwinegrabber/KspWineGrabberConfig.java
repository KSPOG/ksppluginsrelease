package net.runelite.client.plugins.microbot.kspwinegrabber;

import net.runelite.client.plugins.microbot.kspsupport.KspGePrices;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import net.runelite.client.plugins.microbot.kspsupport.KspBreakConfig;

@ConfigGroup("KspWineGrabber")
public interface KspWineGrabberConfig extends Config, KspBreakConfig
{

    @ConfigItem(keyName="priceSource", name="Price Source",
            description="GE price source for estimated GP and profit. CoPilot + Wiki fallback is recommended; GE Guide and RuneLite are reference estimates; missing strict-source quotes leave estimates unavailable, not gameplay blocked.", position=-100)
    default KspGePrices.PriceSource priceSource() { return KspGePrices.PriceSource.FLIPPING_COPILOT; }

    @ConfigSection(name = "Break Handler", description = "Randomized logout breaks", position = 100)
    String breakHandlerSection = KspBreakConfig.SECTION;

    @ConfigItem(keyName = "useTeleport", name = "Use teleport?",
            description = "Withdraw all banked water runes and use Falador Teleport to return from the temple when possible.",
            position = 0)
    default boolean useTeleport() { return false; }
}
