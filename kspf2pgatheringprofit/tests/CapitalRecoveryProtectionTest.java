package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import java.util.List;
import java.util.Set;
import net.runelite.client.plugins.microbot.kspf2pgatheringprofit.KspF2pProfitGe.Sale;

public final class CapitalRecoveryProtectionTest
{
    public static void main(String[] args)
    {
        Sale sapphire = new Sale(1607, "Sapphire", 10);
        Sale bar = new Sale(2357, "Gold bar", 10);
        Sale clay = new Sale(1761, "Soft clay", 5);
        var queue = List.of(sapphire, bar, clay);

        Set<Integer> ringInputs = KspF2pProfitGe.protectedInputIds(ProcessingProfitMethod.CRAFT_SAPPHIRE_RING);
        check(ringInputs.equals(Set.of(2357, 1607, 1592)));
        check(KspF2pProfitGe.firstEligibleSale(queue, ringInputs) == clay);
        check(KspF2pProfitGe.firstEligibleSale(List.of(sapphire, bar), ringInputs) == null);
        check(KspF2pProfitGe.firstEligibleSale(queue, Set.of()) == sapphire);
        check(KspF2pProfitGe.protectedInputIds(ProcessingProfitMethod.LEATHER_GLOVES)
                .equals(Set.of(1741, 1733, 1734)));
        check(KspF2pProfitGe.protectedInputIds(null).isEmpty());
        System.out.println("Capital recovery recipe input protection tests passed.");
    }

    private static void check(boolean passed)
    {
        if (!passed) throw new AssertionError(StackWalker.getInstance().walk(
                frames -> frames.skip(1).findFirst().orElseThrow().toString()));
    }
}
