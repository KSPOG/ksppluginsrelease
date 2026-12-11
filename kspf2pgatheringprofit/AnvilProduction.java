package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.util.widget.Rs2Widget;

/** Varrock West anvil and the smithing interface used by Account Builder. */
final class AnvilProduction
{
    static final WorldPoint APPROACH = new WorldPoint(3188, 3424, 0);
    private static final int GROUP = 312;
    private static final int ALL_CHILD = 7;
    private static final int MAKE_QUANTITY_VARBIT = 2224;

    private AnvilProduction() {}

    static boolean isOpen()
    {
        return Rs2Widget.isWidgetVisible(GROUP, ALL_CHILD);
    }

    static boolean needsQuantityChange(int products)
    {
        return Microbot.getVarbitPlayerValue(MAKE_QUANTITY_VARBIT) < products;
    }

    static boolean selectAll()
    {
        return Rs2Widget.clickWidget(GROUP, ALL_CHILD);
    }

    static boolean selectProduct(int child)
    {
        return child > 0 && Rs2Widget.isWidgetVisible(GROUP, child) && Rs2Widget.clickWidget(GROUP, child);
    }
}
