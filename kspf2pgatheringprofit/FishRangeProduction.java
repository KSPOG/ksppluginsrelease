package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.util.bank.enums.BankLocation;
import net.runelite.client.plugins.microbot.util.widget.Rs2Widget;

/** Uses the same Edgeville stove and approach as Account Builder. */
final class FishRangeProduction
{
    static final int STOVE_ID = 12269;
    static final WorldPoint APPROACH = new WorldPoint(3079, 3494, 0);
    static final BankLocation BANK = BankLocation.EDGEVILLE;

    private FishRangeProduction() {}

    static boolean isOpen(WorldPoint player)
    {
        return player != null && player.getPlane() == APPROACH.getPlane()
                && player.distanceTo2D(APPROACH) <= 5 && Rs2Widget.isProductionWidgetOpen();
    }

    static boolean cookAll(String outputName)
    {
        Rs2Widget.enableQuantityOption("All");
        return Rs2Widget.handleProcessingInterface(outputName);
    }
}
