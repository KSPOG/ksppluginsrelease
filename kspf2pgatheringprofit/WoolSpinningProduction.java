package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.util.bank.enums.BankLocation;
import net.runelite.client.plugins.microbot.util.widget.Rs2Widget;

/** The first-floor wheel at Lumbridge Castle, one floor below its bank. */
final class WoolSpinningProduction
{
    static final WorldPoint WHEEL = new WorldPoint(3209, 3214, 1);
    static final BankLocation BANK = BankLocation.LUMBRIDGE_TOP;

    private WoolSpinningProduction() {}

    static boolean isOpen(WorldPoint player)
    {
        return player != null && player.getPlane() == WHEEL.getPlane()
                && player.distanceTo2D(WHEEL) <= 3 && Rs2Widget.isProductionWidgetOpen();
    }

    static boolean spinAll(String outputName)
    {
        Rs2Widget.enableQuantityOption("All");
        return Rs2Widget.handleProcessingInterface(outputName);
    }
}
