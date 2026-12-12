package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.widget.Rs2Widget;

/** One dispatch per attempt. Inventory deltas, never clicks, establish progress. */
final class InventoryProduction
{
    enum Action { TOOL, COMBINE, QUANTITY }

    static Action action(ProcessingProfitMethod method, boolean widget)
    {
        if (method.recipe.station() != ProductionRecipe.Station.NONE)
            throw new IllegalArgumentException("Expected an inventory recipe");
        if (widget) return Action.QUANTITY;
        return method.toolId > 0 ? Action.TOOL : Action.COMBINE;
    }

    static boolean dispatch(ProcessingProfitMethod method, Action action)
    {
        if (action == Action.QUANTITY)
        {
            Rs2Widget.enableQuantityOption("All");
            return Rs2Widget.handleProcessingInterface(method.outputName);
        }
        var first = Rs2Inventory.get(method.firstId);
        if (first == null) return false;
        if (action == Action.TOOL)
            return Rs2Inventory.get(method.toolId) != null && Rs2Inventory.combine(method.toolName, first.getName());
        var second = Rs2Inventory.get(method.secondId);
        return second != null && Rs2Inventory.combine(first.getName(), second.getName());
    }
}
