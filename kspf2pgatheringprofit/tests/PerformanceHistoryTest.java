package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import java.nio.file.Files;
import java.util.UUID;

public final class PerformanceHistoryTest
{
    public static void main(String[] args) throws Exception
    {
        var root = Files.createTempDirectory("ksp-performance");
        try
        {
            var method = GatheringMethod.IRON;
            var near = method.locations[0];
            var far = method.locations[1];
            var recipe = ProcessingProfitMethod.IRON_BAR;
            var journal = new GeCollectionJournal(root, 77);
            journal.batch(UUID.randomUUID(), 1000, recipe, 10, 4, 0, 10, 0, 0, 0);
            for (int i = 1; i <= 5; i++)
            {
                journal.pace(PerformanceHistory.site(method, near), 4, 60000, 60000L * i);
                journal.pace(PerformanceHistory.site(method, far), 12, 60000, 60000L * i);
                journal.pace(recipe.name(), 10, 60000, 60000L * i);
            }
            PerformanceHistory stats = new GeCollectionJournal(root, 77).performance;
            check(stats.attempts(recipe) == 10 && stats.successes(recipe) == 4);
            check(stats.observed(recipe.name()) == 600);
            check(stats.factor(recipe.name(), 1000, 300000) == 0.8);
            ProductionPace.Summary recent = stats.summary(recipe.name(), 300000);
            check(recent.weight == 50 && recent.historical == 600 && recent.age == 0);
            check(stats.summary(recipe.name(), 3900001).weight == 0);
            stats.observe("TEST", 10, 60000, 100000);
            stats.observe("TEST", 10, 120000, 220000);
            check(stats.summary("TEST", 220000).historical == 400);
            check(stats.summary("TEST", 220000).recent == 525);
            check(stats.summary("missing", 220000) == null);
            check(stats.choose(method, near, 300000).equals(far));
            check(stats.choose(method, near, 3900001).equals(near));
            check(stats.factor(recipe.name(), 1000, 100000) == 1);
            check(new GeCollectionJournal(root, 78).performance.observed(recipe.name()) == 0);
            System.out.println("Per-account performance replay, success counts and location scoring passed.");
        }
        finally
        {
            Files.deleteIfExists(root.resolve("77.v2.csv"));
            Files.deleteIfExists(root);
        }
    }

    private static void check(boolean valid)
    {
        if (!valid) throw new AssertionError();
    }
}
