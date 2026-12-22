package net.runelite.client.plugins.microbot.kspcopilotpriceassistant;

import net.runelite.client.plugins.microbot.kspsupport.KspGePrices;

import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.Keybind;
import net.runelite.client.config.Range;

@ConfigGroup(CopilotPriceConfig.GROUP)
public interface CopilotPriceConfig extends Config {

    @ConfigItem(keyName = "priceSource", name = "Price Source",
            description = "Choose CoPilot with Wiki fallback, CoPilot only, Wiki only, GE Guide Prices (Jagex estimates), or RuneLite Prices (cached Wiki valuations). Reference prices are not live trades. Re-start the plugin after changing the source to rebuild any in-progress plan; existing GE offers are not automatically cancelled.",
            position = -100)
    default KspGePrices.PriceSource priceSource() { return KspGePrices.PriceSource.FLIPPING_COPILOT; }

    String GROUP = "kspcopilotpriceassistant";

    @ConfigItem(keyName = "publicFeedEnabled", name = "Enable Copilot public data",
            description = "Enable only if permitted to access the provider's public market feed. No login or account data is transmitted.",
            position = 0)
    default boolean publicFeedEnabled() { return false; }

    @ConfigItem(keyName = "fillPriceHotkey", name = "Fill price hotkey",
            description = "Fills the suggested price when the GE price prompt is open. Does not submit.",
            position = 1)
    default Keybind fillPriceHotkey() { return new Keybind(KeyEvent.VK_P, InputEvent.CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK); }

    @ConfigItem(keyName = "pricingMode", name = "Pricing mode",
            description = "Flip uses recent low for buy / high for sell. Quick trade reverses the sides. Neither guarantees a fill.",
            position = 2)
    default PricingMode pricingMode() { return PricingMode.FLIP; }

    @Range(min = 1, max = 120)
    @ConfigItem(keyName = "maxPriceAgeMinutes", name = "Maximum price age (minutes)",
            description = "Reject quotes when either price timestamp is older than this limit.",
            position = 3)
    default int maxPriceAgeMinutes() { return 30; }

    @ConfigItem(keyName = "showOverlay", name = "Show price overlay",
            description = "Show item, world, suggested buy and sell, quote age and status for the current GE offer.",
            position = 4)
    default boolean showOverlay() { return true; }

    enum PricingMode {
        FLIP("Flip / passive"), QUICK_TRADE("Quick trade / aggressive");
        private final String label;
        PricingMode(String label) { this.label = label; }
        @Override public String toString() { return label; }
    }
}
