package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

public final class ProductionPolicyTest
{
    public static void main(String[] args)
    {
        ProductionPolicy policy = new ProductionPolicy();
        KspF2pGatheringProfitConfig manual = new KspF2pGatheringProfitConfig()
        {
            @Override public ProcessingTarget processingTarget() { return ProcessingTarget.IRON_BAR; }
        };
        KspF2pGatheringProfitConfig xp = new KspF2pGatheringProfitConfig()
        {
            @Override public Objective objective() { return Objective.MAX_XP; }
            @Override public boolean allowTrainingLoss() { return true; }
            @Override public int maxLossHour() { return 1000; }
            @Override public int maxLossSession() { return 10; }
        };
        check(!policy.permits(manual, -1, 100, 1000, 1, true));
        check(policy.permits(manual, 1, 100, 1000, 1, true));
        check(!policy.permits(xp, -1000, 100, 1000, 1, false));
        check(!policy.permits(xp, -1000, 0, 1000, 1, true));
        check(!policy.permits(xp, -1001, 100, 1000, 1, true));
        check(!policy.permits(xp, Integer.MIN_VALUE, 100, 1000, 1, true));
        check(!policy.permits(xp, -1000, 100, 1000, 11, true));
        check(policy.permits(xp, -1000, 100, 1000, 10, true));
        policy.commit(-999, 1000, 10);
        check(policy.committedLoss() == 10);
        check(!policy.permits(xp, -1, 100, 1000, 1, true));
        check(policy.permits(xp, 0, 100, 1000, 1, true));
        check(ProductionPolicy.restockLimit(100, 0) == 100);
        check(ProductionPolicy.restockLimit(100, 10) == 10);
        check(ProductionPolicy.restockLimit(1, 10) == 1);

        ProductionPace pace = new ProductionPace();
        pace.observe(20, 2000, 2000);
        pace.observe(20, 950000, 952000);
        check(pace.observed() == 0);
        for (int i = 1; i <= 10; i++)
        {
            pace.observe(10, 60000, i * 60000L);
            check(pace.factor(1200, i * 60000L) == (i < 3 ? 1 : 1 - i / 20.0));
            check(pace.factor(500, i * 60000L) == 1);
        }
        check(pace.observed() == 600);
        check(pace.factor(1200, 4200001) == 1);
        System.out.println("Production loss limits, restock bounds and measured pace tests passed.");
    }

    private static void check(boolean valid)
    {
        if (!valid) throw new AssertionError();
    }
}
