package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import net.runelite.api.widgets.Widget;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.util.widget.Rs2Widget;

/** Selects gold jewellery by item ID, including unstrung amulets. */
final class GoldJewelleryProduction
{
    // Gold crafting root used by KSP Jewellery Crafter.
    private static final int GOLD_CRAFTING_GROUP = 446;

    private GoldJewelleryProduction() {}

    static boolean isOpen()
    {
        return Rs2Widget.isGoldCraftingWidgetOpen();
    }

    static boolean selectOutput(int itemId)
    {
        Widget output = Microbot.getClientThread().runOnClientThreadOptional(() ->
                findOutput(Microbot.getClient().getWidget(GOLD_CRAFTING_GROUP, 0), itemId)).orElse(null);
        return output != null && Rs2Widget.clickWidget(output);
    }

    private static Widget findOutput(Widget root, int itemId)
    {
        if (root == null) return null;
        ArrayDeque<Widget> pending = new ArrayDeque<>();
        Set<Widget> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        pending.add(root);
        while (!pending.isEmpty())
        {
            Widget widget = pending.removeFirst();
            if (!visited.add(widget) || widget.isHidden()) continue;
            if (widget.getItemId() == itemId) return widget;
            Widget[][] groups = {widget.getChildren(), widget.getDynamicChildren(),
                    widget.getStaticChildren(), widget.getNestedChildren()};
            for (Widget[] children : groups)
            {
                if (children == null) continue;
                for (Widget child : children)
                    if (child != null) pending.addLast(child);
            }
        }
        return null;
    }
}
