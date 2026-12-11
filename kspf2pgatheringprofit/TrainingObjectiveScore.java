package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import net.runelite.client.plugins.microbot.kspf2pgatheringprofit.KspF2pGatheringProfitConfig.Objective;

final class TrainingObjectiveScore
{
    // Fixed F2P comparison references keep scores comparable across skill families.
    private static final double GP_REFERENCE = 100_000;
    private static final double XP_REFERENCE = 50_000;

    private TrainingObjectiveScore() {}

    static double score(Objective objective, int gpPerHour, int xpPerHour, int gpWeight, int xpWeight)
    {
        double gp = gpPerHour / GP_REFERENCE;
        double xp = Math.max(0, xpPerHour) / XP_REFERENCE;
        switch (objective)
        {
            case MAX_GP: return gp;
            case MAX_XP: return xp;
            case GP_PRIORITY: return gp * 0.75 + xp * 0.25;
            case XP_PRIORITY: return gp * 0.25 + xp * 0.75;
            case COMBINED: return (gp + xp) / 2;
            case BALANCED:
            case CUSTOM:
                double profitWeight = Math.max(0, gpWeight);
                double experienceWeight = Math.max(0, xpWeight);
                double total = profitWeight + experienceWeight;
                return total == 0 ? (gp + xp) / 2 : (gp * profitWeight + xp * experienceWeight) / total;
            default: throw new IllegalArgumentException("Unrecognized training objective " + objective);
        }
    }
    static boolean prioritizesExperience(Objective objective, int gpWeight, int xpWeight)
    {
        return objective == Objective.MAX_XP || objective == Objective.XP_PRIORITY
                || (objective == Objective.CUSTOM && Math.max(0, xpWeight) > Math.max(0, gpWeight));
    }
}
