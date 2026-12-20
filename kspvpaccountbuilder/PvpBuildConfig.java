package net.runelite.client.plugins.microbot.kspvpaccountbuilder;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;

/** Retain the original group so upgrades preserve per-account XP baselines. */
@ConfigGroup(PvpBuildConfig.GROUP)
public interface PvpBuildConfig extends Config
{
    String GROUP = "ksppvpaccountbuilder";

    @ConfigItem(keyName="hideUnsafeOptions", name="Hide unsafe menu options",
        description="Remove unsafe choices from opened right-click menus. Unsafe clicks are always blocked, even with this setting off.", position=0)
    default boolean hideUnsafeOptions(){return true;}

    @ConfigItem(keyName="allowSafeAutoRetaliate", name="Allow safe auto-retaliate",
        description="Allow auto-retaliate only with a verified Strength, Ranged or Magic style and no known passive Prayer XP equipment. Turn it off before swapping weapons.", position=1)
    default boolean allowSafeAutoRetaliate(){return true;}

    @ConfigItem(keyName="chatWarnings", name="Chat warnings",
        description="Show rate-limited notices when unsafe actions are blocked or protected XP changes.", position=2)
    default boolean chatWarnings(){return true;}
}
