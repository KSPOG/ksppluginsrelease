package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import net.runelite.api.Skill;
import net.runelite.client.plugins.microbot.kspf2pgatheringprofit.KspF2pGatheringProfitConfig.AutoScope;

public final class ObjectiveIntegrationTest
{
    private static final class Settings implements KspF2pGatheringProfitConfig
    {
        AutoScope scope = AutoScope.CONFIGURED;
        int percent = 50;
        @Override public AutoScope autoScope() { return scope; }
        @Override public int cookingGoal() { return 50; }
        @Override public boolean preferGoals() { return true; }
        @Override public int reinvestPercent() { return percent; }
        @Override public boolean protectCoinGoal() { return true; }
        @Override public int coinGoal() { return 6000; }
        @Override public int geMaxSpendGp() { return 3000; }
    }

    public static void main(String[] args)
    {
        Settings config = new Settings();
        check(KspF2pProcessingController.combinedStock(28, Integer.MAX_VALUE) == Integer.MAX_VALUE);
        check(KspF2pProcessingController.combinedStock(-1, 24) == 24);
        check(KspF2pProcessingController.combinedStock(3, 5) == 8);
        KspF2pGatheringProfitConfig multiple = new KspF2pGatheringProfitConfig()
        {
            public int cookingGoal() { return 50; }
            public int fishingGoal() { return 70; }
        };
        int xp50 = net.runelite.api.Experience.getXpForLevel(50);
        int xp70 = net.runelite.api.Experience.getXpForLevel(70);
        SkillGoals.Progress progress = SkillGoals.progress(multiple, skill -> xp50);
        check(progress.complete == 1 && progress.configured == 2 && progress.remainingXp == xp70 - xp50);
        check(SkillGoals.progress(multiple, skill -> xp70).finished());
        check(SkillGoals.progress(multiple, skill -> -1) == null);
        check(!SkillGoals.progress(new KspF2pGatheringProfitConfig() {}, skill -> xp70).finished());
        check(GeSpendingBudget.configured(10000, config).spendable() == 2000);
        check(GeSpendingBudget.configured(50000, config).spendable() == 3000);
        check(GeSpendingBudget.configured(5000, config).spendable() == 0);
        config.percent = 0;
        check(GeSpendingBudget.configured(Long.MAX_VALUE, config).spendable() == 0);
        config.scope = AutoScope.GATHERING_ONLY;
        check(!SkillGoals.includeProcessing(config) && SkillGoals.allows(config, Skill.MINING));
        config.scope = AutoScope.PROCESSING_ONLY;
        check(SkillGoals.includeProcessing(config) && !SkillGoals.allows(config, Skill.MINING));
        config.scope = AutoScope.SKILL_GOALS_ONLY;
        check(SkillGoals.allows(config, Skill.COOKING) && !SkillGoals.allows(config, Skill.SMITHING));
        check(SkillGoals.preferred(config, Skill.COOKING));
        check(SkillGoals.better(true, 1, false, 5));
        check(!SkillGoals.better(true, Double.NEGATIVE_INFINITY, false, 5));
        check(!SkillGoals.better(false, 5, true, 1));
        check(!SkillGoals.better(true, 5, true, 5));
        check(SkillGoals.secondsRemaining(1000, 100, 60000) == 600);
        check(SkillGoals.secondsRemaining(1000, 0, 60000) == -1);
        check(SkillGoals.secondsRemaining(1000, 100, 1000) == -1);
        check(KspF2pProcessingController.depositedProducts(4, 10, 0) == 4);
        check(KspF2pProcessingController.depositedProducts(4, 10, 8) == 2);
        check(KspF2pProcessingController.depositedProducts(4, 10, 10) == 0);
        System.out.println("AUTO scopes, goal priority, reinvestment, ETA and deposit bounds passed.");
    }

    private static void check(boolean valid)
    {
        if (!valid) throw new AssertionError();
    }
}
