package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ResearchSignalTest.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperConfig.Pricing.BALANCED;

public final class ExecutionReceiptTest {
    static final StandaloneFlipperMarket.Quote Q = quote(NOW, 1000, 1100, 6000);
    static final ExecutionModel EMPTY = new ExecutionModel(List.of(), NOW);

    static Trade order(ExecutionModel model, int target) {
        var t = new Trade(42, "Example", 10, 1000, 1100, 0);
        t.created = t.updated = NOW - 20000;
        t.buyForecast = model.predict(quote(t.created, 1000, 1100, 6000), true,
                BALANCED, false, target, 10, 1000, t.created);
        t.dispatched = true;
        return t;
    }

    static Trade collect(Trade t, int filled, long refund) {
        t.observe(new Trade.Offer(42, 0, 10, filled, 1000, filled * 1000,
                filled == 10 ? "BOUGHT" : "CANCELLED_BUY"));
        t.beginCollection(0);
        var next = Trade.read(t.snapshot());
        next.settle(filled, refund);
        next.updated = NOW - 10000;
        if (next.phase == Trade.Phase.HELD) next.buySettledAt = next.updated;
        ExecutionModel.confirm(t, next);
        return next;
    }

    static Trade receipt(int target, int filled) {
        return collect(order(EMPTY, target), filled, (10 - filled) * 1000);
    }

    static List<Trade> batch(int target, int count, int hits) {
        List<Trade> list = new ArrayList<>();
        for (int i = 0; i < count; i++) list.add(receipt(target, i < hits ? 10 : 0));
        return list;
    }

    static Trade sale(int filled) {
        var t = receipt(100, 10);
        t.beginSale(0, 1100);
        t.dispatched = true;
        t.abortSent = true;
        t.abortAt = NOW - 200;
        t.sellForecast = EMPTY.predict(Q, false, BALANCED, false, 75, 10, 1100, NOW);
        t.observe(new Trade.Offer(42, 0, 10, filled, 1100, filled * 1100,
                filled == 10 ? "SOLD" : "CANCELLED_SELL"));
        t.beginCollection(0);
        var next = Trade.read(t.snapshot());
        next.settle(10 - filled, 1078L * filled, 1);
        next.updated = NOW;
        ExecutionModel.confirm(t, next);
        return next;
    }

    public static void main(String[] args) {
        var uncertain = collect(order(EMPTY, 75), 3, 6999);
        assert uncertain.phase == Trade.Phase.REVIEW && uncertain.buyForecast.verified == 0;
        var recovered = order(EMPTY, 75);
        recovered.recovered = true;
        assert collect(recovered, 10, 0).buyForecast.verified == 0;
        var unsent = order(EMPTY, 75);
        unsent.dispatched = false;
        assert collect(unsent, 0, 10000).buyForecast.verified == 0;
        var full = receipt(75, 10);
        var model = new ExecutionModel(List.of(full, full, uncertain, receipt(75, 3), receipt(75, 0)), NOW);
        assert model.report(NOW).contains("1/3") : model.report(NOW);
        var retry = sale(4);
        assert retry.sellForecast.verified == NOW && retry.phase == Trade.Phase.HELD;
        retry.beginSale(0, 1099);
        var sales = new ExecutionModel(List.of(sale(10), retry), NOW);
        assert sales.report(NOW).contains("Sell STABLE BALANCED 75%   1/2") : sales.report(NOW);
    }
}
