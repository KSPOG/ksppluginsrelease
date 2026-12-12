package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import net.runelite.api.Skill;

final class SkillGoals
{
    private SkillGoals() {}

    private static final Skill[] TRACKED = {Skill.MINING, Skill.WOODCUTTING, Skill.FISHING,
            Skill.COOKING, Skill.CRAFTING, Skill.SMITHING};

    static final class Progress
    {
        final int complete, configured;
        final long remainingXp;

        Progress(int complete, int configured, long remainingXp)
        {
            this.complete = complete;
            this.configured = configured;
            this.remainingXp = remainingXp;
        }

        boolean finished() { return configured > 0 && complete == configured; }
    }

    static Progress progress(KspF2pGatheringProfitConfig config, java.util.function.ToIntFunction<Skill> xp)
    {
        int configured = 0, complete = 0;
        long remaining = 0;
        for (Skill skill : TRACKED)
        {
            int target = target(config, skill);
            if (target == 0) continue;
            configured++;
            int current = xp.applyAsInt(skill);
            if (current < 0) return null;
            int left = net.runelite.api.Experience.getXpForLevel(target) - current;
            if (left <= 0) complete++;
            else remaining += left;
        }
        return new Progress(complete, configured, remaining);
    }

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
