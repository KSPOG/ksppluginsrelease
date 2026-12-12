package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import static net.runelite.client.plugins.microbot.kspf2pgatheringprofit.InventoryProduction.*;

public final class InventoryProductionTest
{
    public static void main(String[] args)
    {
        int count = 0;
        for (ProcessingProfitMethod method : ProcessingProfitMethod.values())
        {
            if (method.recipe.station() != ProductionRecipe.Station.NONE) continue;
            count++;
            assert action(method, true) == Action.QUANTITY;
            if (method.toolId > 0) assert action(method, false) == Action.TOOL;
            else assert method.secondId > 0 && action(method, false) == Action.COMBINE;
        }
        assert count == 27;
        try { action(ProcessingProfitMethod.STEEL_BAR, false); throw new AssertionError(); }
        catch (IllegalArgumentException expected) { }
        System.out.println("Inventory interaction routing passed for 27 recipes.");
    }
}
