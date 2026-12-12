package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

/** Limits projected training losses, independently of the GE coin reserve. */
final class ProductionPolicy
{
    private long committedLoss;

    long committedLoss() { return committedLoss; }

    static int restockLimit(int affordable, int maximum)
    {
        return maximum > 0 ? Math.min(affordable, maximum) : affordable;
    }

    boolean permits(KspF2pGatheringProfitConfig config, int hourly, int xp, int attemptsPerHour,
                    int inventoryAttempts, boolean stocked)
    {
        boolean training = TrainingObjectiveScore.prioritizesExperience(
                config.objective(), config.gpWeight(), config.xpWeight());
        if (hourly >= 0)
        {
            if (config.processingTarget() != KspF2pGatheringProfitConfig.ProcessingTarget.AUTO) return true;
            return training ? xp > 0 : hourly >= Math.max(1, config.geMinProfitGpHour());
        }
        if (!stocked || !training || xp <= 0 || !config.allowTrainingLoss()
                || inventoryAttempts <= 0 || attemptsPerHour <= 0 || -(long) hourly > config.maxLossHour())
            return false;
        return loss(hourly, attemptsPerHour, inventoryAttempts) <= config.maxLossSession() - committedLoss;
    }

    void commit(int hourly, int attemptsPerHour, int attempts)
    {
        if (hourly < 0 && attempts > 0) committedLoss += loss(hourly, attemptsPerHour, attempts);
    }

    private static long loss(int hourly, int rate, int attempts)
    {
        return (-(long) hourly * attempts + rate - 1L) / rate;
    }
}
