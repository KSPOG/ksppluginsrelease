package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import net.runelite.api.Skill;
import net.runelite.client.plugins.microbot.kspf2pgatheringprofit.KspF2pGatheringProfitConfig.Objective;

public final class TrainingGoalsTest
{
    public static void main(String[] args)
    {
        KspF2pGatheringProfitConfig config = new KspF2pGatheringProfitConfig()
        {
            @Override public int miningGoal() { return 50; }
            @Override public int craftingGoal() { return 99; }
        };
        check(!SkillGoals.reached(config, Skill.MINING, 49));
        check(SkillGoals.reached(config, Skill.MINING, 50));
        check(SkillGoals.reached(config, Skill.MINING, 51));
        check(!SkillGoals.reached(config, Skill.FISHING, 99));
        check(SkillGoals.reached(config, Skill.CRAFTING, 99));
        check(!SkillGoals.reached(config, Skill.ATTACK, 99));

        for (Objective objective : Objective.values())
        {
            double baseline = TrainingObjectiveScore.score(objective, 50000, 20000, 60, 40);
            double adjusted = TrainingObjectiveScore.productionScore(objective, 50000, 20000, 60, 40, 100000);
            check(adjusted == (objective == Objective.CAPITAL_GROWTH ? baseline / 2 : baseline));
        }
        check(TrainingObjectiveScore.productionScore(Objective.CAPITAL_GROWTH,
                100, 0, 0, 0, Long.MAX_VALUE) == Double.NEGATIVE_INFINITY);

        ProductionRecipe iron = ProcessingProfitMethod.IRON_BAR.recipe;
        check(iron.attemptsConsumed(10, 8) == 2);
        check(iron.attemptsConsumed(8, 10) == 0);
        check(ProcessingProfitMethod.SMITH_STEEL_PLATEBODY.recipe.attemptsConsumed(15, 5) == 2);
        System.out.println("Skill goals, capital scoring and production attempt tests passed.");
    }

    private static void check(boolean valid)
    {
        if (!valid) throw new AssertionError();
    }
}
