package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.List;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ResearchSignalTest.NOW;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperScript.buySlot;
import net.runelite.client.plugins.microbot.util.grandexchange.GrandExchangeSlots;
import static net.runelite.client.plugins.microbot.util.grandexchange.GrandExchangeSlots.*;

public final class IndependentBuySlotTest {
    public static void main(String[] args) {
        var sale = FireRuneCapitalTest.sale(NOW);
        var positions = new SlotBook(List.of(sale));
        var v = new StandaloneFlipperScript.View();
        v.capacity = 3;
        v.coins = 450762;
        v.spaces = 27;
        v.offers.put(2, new Trade.Offer(554, 2, 3658, 1500, 6, 9000, "SELLING"));
        v.occupied.add(554);
        var slots = new GrandExchangeSlots[]{FOUR, THREE, ONE, TWO};
        assert positions.entrySlots(2, 3) == 2 && positions.stable(v);
        assert buySlot(positions, v, 558, slots) == ONE;
        assert buySlot(positions, v, 554, slots) == null;
        v.offers.put(0, new Trade.Offer(999, 0, 10, 0, 5, 0, "BUYING"));
        v.occupied.add(999);
        assert buySlot(positions, v, 558, slots) == TWO;
        assert buySlot(positions, v, 999, slots) == null;
        v.offers.put(1, new Trade.Offer(123, 1, 10, 0, 5, 0, "BUYING"));
        assert buySlot(positions, v, 558, slots) == null;
        v.capacity = 8;
        assert buySlot(positions, v, 558, slots) == FOUR;
        v.offers.put(2, new Trade.Offer(554, 2, 3658, 1501, 6, 9006, "SELLING"));
        assert buySlot(positions, v, 558, slots) == null;
        assert buySlot(positions, v, 558, null) == null;
    }
}
