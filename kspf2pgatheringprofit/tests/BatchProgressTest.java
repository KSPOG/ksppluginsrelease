package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import static net.runelite.client.plugins.microbot.kspf2pgatheringprofit.ProcessingProfitMethod.*;

public final class BatchProgressTest
{
    public static void main(String[] args)
    {
        BatchProgress smith = new BatchProgress(SMITH_BRONZE_PLATEBODY, 11);
        assert smith.newAttempts(8, 0) == 0;
        assert smith.newAttempts(6, 0) == 1;
        assert smith.newAttempts(6, 1) == 0;
        assert smith.newAttempts(1, 1) == 1;
        assert !smith.settled(1, 2, 1, 0, false);
        assert !smith.settled(0, 2, 2, 0, false);
        assert smith.settled(1, 2, 2, 0, false);
        assert new BatchProgress(IRON_BAR, 5).settled(0, 5, 0, 0, false);
        BatchProgress fish = new BatchProgress(COOK_SALMON, 20);
        assert !fish.settled(0, 20, 15, 4, true);
        assert !fish.settled(0, 20, 15, 6, true);
        assert fish.settled(0, 20, 15, 5, true);
        assert !fish.settled(0, 19, 15, 4, true);
        System.out.println("Split input consumption, late output, failed smelts and burn reconciliation passed.");
    }
}
