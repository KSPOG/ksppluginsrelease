package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ExecutionReceiptTest.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ResearchSignalTest.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperConfig.Pricing.*;

public final class ExecutionPaceTest {
    public static void main(String[] args) {
        var sparse = new ExecutionModel(batch(100, 7, 0), NOW);
        var mature = new ExecutionModel(batch(100, 8, 0), NOW);
        assert sparse.completionWeight(Q, BALANCED, 100, 100, NOW) == 1;
        double weight = mature.completionWeight(Q, BALANCED, 100, 100, NOW);
        assert weight > .75 && weight < .8;
        assert mature.completionWeight(Q, AGGRESSIVE, 100, 100, NOW) == 1;
        assert mature.completionWeight(Q, BALANCED, 75, 100, NOW) == 1;
        assert mature.completionWeight(Q, BALANCED, 100, 100, NOW + ExecutionModel.WINDOW) == 1;
        var t = new Trade(42, "Example", 100, 1000, 1100, 0);
        t.created = NOW - 1200000;
        t.legStarted = NOW - 300000;
        t.updated = NOW;
        t.dispatched = true;
        t.phase = Trade.Phase.BUYING;
        t.purchased = 10;
        var fast = quote(NOW, 1000, 1100, 30000);
        int paced = OfferTiming.threshold(t, fast, 15, NOW, false);
        t.recovered = true;
        assert paced == OfferTiming.threshold(t, fast, 15, NOW, false) + 2;
        t.recovered = false;
        t.phase = Trade.Phase.SELLING;
        t.purchased = 100;
        t.soldBefore = 80;
        t.sold = 82;
        int relisted = OfferTiming.threshold(t, fast, 15, NOW, false);
        t.purchased = 20;
        t.soldBefore = 0;
        t.sold = 2;
        assert relisted == OfferTiming.threshold(t, fast, 15, NOW, false);
        t.legStarted = 0;
        assert relisted == OfferTiming.threshold(t, fast, 15, NOW, false) + 2;
    }
}
