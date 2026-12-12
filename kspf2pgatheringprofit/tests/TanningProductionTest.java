package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import static net.runelite.client.plugins.microbot.kspf2pgatheringprofit.ProcessingProfitMethod.*;
import static net.runelite.client.plugins.microbot.kspf2pgatheringprofit.TanningProduction.*;

public final class TanningProductionTest
{
    public static void main(String[] args)
    {
        assert TAN_LEATHER.recipe.feePerAttempt() == 1 && TAN_HARD_LEATHER.recipe.feePerAttempt() == 3;
        assert child(1741) == 92 && child(1743) == 93;
        assert allOption(new String[]{null, "Tan 1", "Tan All"}) == 3;
        assert allOption(new String[]{"Tan X"}) == 0 && allOption(null) == 0;
        assert plannedUnits(28, 28, 0, 0, 100, 3) == 27;
        assert plannedUnits(20, 10, 0, 3, 100, 1) == 12;
        assert plannedUnits(20, 10, 1, 3, 100, 1) == 13;
        assert plannedUnits(27, 0, 0, 28, 80, 3) == 26;
        assert !complete(27, 10, 10, 30, 3);
        assert !complete(27, 27, 27, 0, 3);
        assert complete(27, 27, 27, 81, 3);
        assert !confirmed(27, 27, 0, 0);
        assert units(28, Long.MAX_VALUE, 3) == 27 && units(4, 2, 3) == 0;
        assert units(27, 80, 3) == 26 && units(1, 1, 1) == 1;
        assert confirmed(27, 27, 81, 3) && !confirmed(27, 26, 81, 3);
        assert !confirmed(27, 27, 27, 3) && !confirmed(0, 0, 0, 1);
        assert TAN_HARD_LEATHER.recipe.acquisitionCost(27, id -> 0, id -> 100) == 2781;
        CostBasis basis = new CostBasis();
        basis.buy(1739, 27, 2700, 0);
        basis.batch(TAN_HARD_LEATHER, 27, 27, 0, 27, 0, 0, 0);
        assert basis.inventoryCost() == 2781;
        System.out.println("Ellis choices, tanning fee budget, output verification and cost basis passed.");
    }
}
