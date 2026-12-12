package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import net.runelite.api.ItemID;
import net.runelite.api.NpcID;
import net.runelite.client.plugins.microbot.globval.WidgetIndices.TanningWindow;
import net.runelite.client.plugins.microbot.util.bank.enums.BankLocation;
import net.runelite.client.plugins.microbot.util.npc.Rs2Npc;
import net.runelite.client.plugins.microbot.util.widget.Rs2Widget;

/** Ellis charges a fee per hide. Coins occupy one stack and are never a GE ingredient. */
final class TanningProduction
{
    static final int COINS = ItemID.COINS_995;
    static final BankLocation BANK = BankLocation.AL_KHARID;

    private TanningProduction() {}

    static int fee(int output)
    {
        if (output == ItemID.LEATHER) return 1;
        if (output == ItemID.HARD_LEATHER) return 3;
        throw new IllegalArgumentException("Unknown tanning product");
    }

    static int units(int hides, long spendable, int fee)
    {
        if (hides <= 0 || spendable <= 0 || fee <= 0) return 0;
        return (int) Math.min(Math.min(hides, 27), spendable / fee);
    }

    static int plannedUnits(int availableUnits, int held, int coins, int emptySlots, long budget, int fee)
    {
        int capacity = Math.max(0, held + emptySlots - (coins == 0 ? 1 : 0));
        return units(Math.min(availableUnits, capacity), budget, fee);
    }

    static boolean complete(int expected, int consumed, int gained, int spent, int fee)
    {
        return expected == consumed && confirmed(consumed, gained, spent, fee);
    }

    static boolean confirmed(int consumed, int gained, int spent, int fee)
    {
        return (fee == 1 || fee == 3) && consumed > 0 && consumed <= 27 && consumed == gained && spent == consumed * fee;
    }

    static int child(int output)
    {
        if (output == ItemID.LEATHER) return TanningWindow.FIRST_CHOICE_CONTAINER;
        if (output == ItemID.HARD_LEATHER) return TanningWindow.SECOND_CHOICE_CONTAINER;
        throw new IllegalArgumentException("Unknown tanning product");
    }

    static boolean open(int output)
    {
        return Rs2Widget.isWidgetVisible(TanningWindow.GROUP_INDEX, child(output));
    }

    static boolean ellisLoaded() { return Rs2Npc.getNpc(NpcID.ELLIS) != null; }
    static boolean trade() { return Rs2Npc.interact(NpcID.ELLIS, "Trade"); }

    static int allOption(String[] actions)
    {
        if (actions != null)
            for (int i = 0; i < actions.length; i++)
                if ("Tan All".equalsIgnoreCase(actions[i]) || "Tan-All".equalsIgnoreCase(actions[i]))
                    return i + 1;
        return 0;
    }

    static boolean tanAll(int output)
    {
        var widget = Rs2Widget.getWidget(TanningWindow.GROUP_INDEX, child(output));
        if (widget == null || widget.isHidden()) return false;
        int option = allOption(widget.getActions());
        if (option == 0) return false;
        Rs2Widget.clickWidgetFast(widget, widget.getIndex(), option);
        return true;
    }
}
