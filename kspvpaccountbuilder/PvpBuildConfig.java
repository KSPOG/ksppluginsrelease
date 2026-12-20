package net.runelite.client.plugins.microbot.kspvpaccountbuilder;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.Range;

@ConfigGroup(PvpBuildConfig.GROUP)
public interface PvpBuildConfig extends Config
{
    String GROUP = "ksppvpaccountbuilder";

    enum Membership { F2P, MEMBERS }

    @ConfigItem(keyName="preventProtectedXp", name="Prevent protected XP", description="Block verified hazardous menu actions while the builder is active. The XP monitor remains active even when disabled.", position=11)
    default boolean preventProtectedXp(){return true;}

    @ConfigItem(keyName="questGuide", name="Quest guide", description="Prioritize eligible quests and the selected quest's requirements. Disable to resume the fast membership combat sprint.", position=9)
    default boolean questGuide(){return false;}

    @ConfigItem(keyName="guideQuest", name="Quest guide target", description="Internal selected quest target.", hidden=true, position=10)
    default String guideQuest(){return "";}

    @ConfigItem(keyName="autoXpLamps", name="Use XP lamps", description="With auto advance enabled, open supported XP lamps and confirm only verified Strength, Ranged or Magic rewards. Sprint prioritizes Strength and Ranged.", position=8)
    default boolean autoXpLamps() { return true; }

    @ConfigItem(keyName="autoAdvance", name="Auto advance", description="Automatically select the next task and travel when the current task completes. Starts the built-in crab trainer when the required style and supplies are ready.", position=7)
    default boolean autoAdvance() { return true; }

    @ConfigItem(keyName="membershipSprint", name="Membership sprint", description="In members mode prioritize Ranged and Strength, ignore the normal combat cap, skip optional quests, and fund only missing supplies.", position=6)
    default boolean membershipSprint() { return true; }

    @ConfigItem(keyName="membership", name="Account mode", description="F2P or members progression plan.", position=0)
    default Membership membership() { return Membership.F2P; }

    @Range(min=1, max=99)
    @ConfigItem(keyName="strength", name="Strength target", description="Training recommendation target, not a hard in-game XP cap.", position=1)
    default int strength() { return 40; }

    @Range(min=1, max=99)
    @ConfigItem(keyName="ranged", name="Ranged target", description="Training recommendation target.", position=2)
    default int ranged() { return 40; }

    @Range(min=1, max=99)
    @ConfigItem(keyName="magic", name="Magic target", description="Training recommendation target.", position=3)
    default int magic() { return 40; }

    @Range(min=3, max=126)
    @ConfigItem(keyName="combatCap", name="Combat level ceiling", description="Stops recommending combat progression at this level. Incidental HP can still change combat level.", position=4)
    default int combatCap() { return 40; }

    @Range(min=0, max=2147483647)
    @ConfigItem(keyName="cashGoal", name="Total GP goal", description="Suggest funding tasks until inventory coins plus last synchronized bank coins meet this goal.", position=5)
    default int cashGoal() { return 10000; }
}
