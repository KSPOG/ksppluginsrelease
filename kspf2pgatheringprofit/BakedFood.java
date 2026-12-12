package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import java.util.function.IntUnaryOperator;
import net.runelite.api.ItemID;

/** Prepared pizza and cake have no GE input quote. Never request them from the GE. */
final class BakedFood
{
    private BakedFood() {}

    static boolean stockOnly(int input)
    {
        return input == ItemID.UNCOOKED_PIZZA || input == ItemID.UNCOOKED_CAKE;
    }

    static int cost(int input, IntUnaryOperator quote)
    {
        if (input == ItemID.UNCOOKED_PIZZA)
            return sum(quote, ItemID.PIZZA_BASE, ItemID.TOMATO, ItemID.CHEESE);
        if (input == ItemID.UNCOOKED_CAKE)
            return sum(quote, ItemID.EGG, ItemID.BUCKET_OF_MILK, ItemID.POT_OF_FLOUR);
        return quote.applyAsInt(input);
    }

    private static int sum(IntUnaryOperator quote, int... items)
    {
        long total = 0;
        for (int item : items)
        {
            int price = quote.applyAsInt(item);
            if (price <= 0) return 0;
            total += price;
        }
        return total > Integer.MAX_VALUE ? 0 : (int) total;
    }

    static int burntId(int input)
    {
        switch (input)
        {
            case ItemID.BREAD_DOUGH: return ItemID.BURNT_BREAD;
            case ItemID.UNCOOKED_APPLE_PIE:
            case ItemID.UNCOOKED_BERRY_PIE:
            case ItemID.UNCOOKED_MEAT_PIE: return ItemID.BURNT_PIE;
            case ItemID.UNCOOKED_CAKE: return ItemID.BURNT_CAKE;
            case ItemID.UNCOOKED_PIZZA: return ItemID.BURNT_PIZZA;
            default: return 0;
        }
    }
}
