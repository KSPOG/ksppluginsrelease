package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import net.runelite.api.Skill;

final class SkillGoals
{
    private SkillGoals() {}

    static boolean includeProcessing(KspF2pGatheringProfitConfig config)
    {
        switch (config.autoScope())
        {
            case GATHERING_ONLY: return false;
            case PROCESSING_ONLY: return true;
            case SKILL_GOALS_ONLY: return config.cookingGoal() > 0 || config.craftingGoal() > 0 || config.smithingGoal() > 0;
            default: return config.autoIncludeProcessing();
        }
    }

    static boolean allows(KspF2pGatheringProfitConfig config, Skill skill)
    {
        if (config.skillMode() != KspF2pGatheringProfitConfig.SkillMode.AUTO) return true;
        boolean production = skill == Skill.COOKING || skill == Skill.CRAFTING || skill == Skill.SMITHING;
        switch (config.autoScope())
        {
            case PROCESSING_ONLY: return production;
            case GATHERING_ONLY: return !production;
            case SKILL_GOALS_ONLY: return target(config, skill) > 0;
            default: return !production || config.autoIncludeProcessing();
        }
    }

    static boolean preferred(KspF2pGatheringProfitConfig config, Skill skill)
    {
        return config.skillMode() == KspF2pGatheringProfitConfig.SkillMode.AUTO
                && config.preferGoals() && target(config, skill) > 0;
    }

    static boolean better(boolean priority, double score, boolean currentPriority, double best)
    {
        return Double.isFinite(score) && (priority != currentPriority ? priority : score > best);
    }

    static long secondsRemaining(int remainingXp, int gainedXp, long elapsedMillis)
    {
        if (remainingXp <= 0) return 0;
        if (gainedXp <= 0 || elapsedMillis < 60000) return -1;
        return (long) Math.ceil(remainingXp * (elapsedMillis / 1000.0) / gainedXp);
    }

    static int target(KspF2pGatheringProfitConfig config, Skill skill)
    {
        return Math.max(0, Math.min(99, configured(config, skill)));
    }

    private static int configured(KspF2pGatheringProfitConfig config, Skill skill)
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
