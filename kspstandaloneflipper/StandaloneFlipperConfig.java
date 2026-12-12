package net.runelite.client.plugins.microbot.kspstandaloneflipper;
import net.runelite.client.config.*;
@ConfigGroup("kspstandaloneflipper")
public interface StandaloneFlipperConfig extends Config {
    @ConfigItem(keyName="budget",name="Maximum GP per flip",description="Capital cap for one buy offer",position=1)
    default int budget(){return 1000000;}
    @ConfigItem(keyName="minMargin",name="Minimum net GP per item",description="Estimated margin after tax",position=2)
    default int minMargin(){return 10;}
    @ConfigItem(keyName="minVolume",name="Minimum hourly volume per side",description="Liquidity threshold",position=3)
    default int minVolume(){return 100;}
    @ConfigItem(keyName="maxQuantity",name="Maximum quantity",description="Maximum units per order",position=4)
    default int maxQuantity(){return 1000;}
    @ConfigItem(keyName="allowMembers",name="Allow members items",description="Only enable on a members account and world",position=5)
    default boolean allowMembers(){return false;}
    @ConfigItem(keyName="excludedIds",name="Excluded item IDs",description="Comma-separated item IDs",position=6)
    default String excludedIds(){return "";}
    @ConfigItem(keyName="execute",name="Execute offers",description="Off: scan and display recommendations only",position=7)
    default boolean execute(){return false;}
}
