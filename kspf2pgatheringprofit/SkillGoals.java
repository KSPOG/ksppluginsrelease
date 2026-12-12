package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import net.runelite.api.Skill;

final class SkillGoals
{
    private SkillGoals() {}

    static int target(KspF2pGatheringProfitConfig config, Skill skill)
    {
        switch (skill)
        {
            case MINING: return config.miningGoal();
            case WOODCUTTING: return config.woodcuttingGoal();
            case FISHING: return config.fishingGoal();
            case COOKING: return config.cookingGoal();
            case CRAFTING: return config.craftingGoal();
            case SMITHING: return config.smithingGoal();
            default: return 0;
        }
    }

    static boolean reached(KspF2pGatheringProfitConfig config, Skill skill, int level)
    {
        int goal = target(config, skill);
        return goal > 0 && level >= goal;
    }
}
