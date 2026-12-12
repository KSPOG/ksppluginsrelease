package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

public final class GeInputLimitsTest
{
    public static void main(String[] args)
    {
        AtomicInteger calls = new AtomicInteger();
        GeInputLimits limits = new GeInputLimits(id ->
        {
            calls.incrementAndGet();
            if (id == 1) throw new IllegalStateException();
            return id == 453 ? 20 : 100;
        });
        var steel = ProcessingProfitMethod.STEEL_BAR.recipe;
        check(limits.constrain(steel, 100, Map.of(440, 100L), 0) == 10);
        check(calls.get() == 1);
        limits.purchase(453, 3, 10);
        limits.purchase(453, 4, 20);
        check(limits.constrain(steel, 100, Map.of(440, 100L, 453, 1L), 30) == 7);
        check(limits.remaining(453, GeInputLimits.WINDOW + 10) == 16);
        check(limits.remaining(453, GeInputLimits.WINDOW + 20) == 20);
        check(limits.remaining(1, 0) == 0);
        int before = calls.get();
        check(limits.remaining(1, 100) == 0 && calls.get() == before);
        limits.purchase(1733, 100, 100);
        var gloves = ProcessingProfitMethod.LEATHER_GLOVES.recipe;
        check(limits.constrain(gloves, 20, Map.of(), 200) == 0);
        check(limits.constrain(gloves, 20, Map.of(1733, 1L), 200) == 20);
        limits.clear();
        check(limits.remaining(1733, 300) == 100);
        System.out.println("GE input limit, partial fills, expiry and reusable tool tests passed.");
    }

    private static void check(boolean valid)
    {
        if (!valid) throw new AssertionError();
    }
}
