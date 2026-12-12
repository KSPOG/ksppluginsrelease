package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ResearchSignalTest.*;

public final class ResearchAllocationTest {
    public static void main(String[] args) {
        var q = quote(NOW, 1000, 1100, 6000);
        var signal = ResearchSignal.evaluate(history(48, true), q, NOW, POLICY);
        var prices = new MarketAnalysis.Prices(1000, 1100);
        long margin = StandaloneFlipperStrategy.margin(1000, 1100);
        var top = new MarketScan.Top();
        top.add(new MarketScan.Entry(q, prices, 100, 5000, margin * 100,
                RANKING.hourly(q, margin, 100), 1, signal));
        var member = new StandaloneFlipperMarket.Quote(43,"Members",true,5000,1000,1100,
                1000,NOW/1000,NOW/1000,0,0,0);
        top.add(new MarketScan.Entry(member, prices, 100, 5000, margin * 100, 1));
        var resized = SlotBook.allocate(top.snapshot(NOW, 2, 2, ""), 60000, 2, 100, RANKING);
        assert resized.entries.size() == 2 && resized.best().quote == member;
        var e = resized.entries.get(1);
        assert e.signal == signal && e.quantity < 100 && e.quantity > 0;
        assert e.quantity + resized.best().quantity <= 60;
        assert e.hourly == signal.rate(RANKING.hourly(q, margin, e.quantity));
        assert e.fillSeconds(true) == Math.ceil(q.analysis.fillMillis(true, e.quantity) * .85 / 1000);
        assert e.minutes() == Math.ceil(q.analysis.cycleHours(e.quantity) * 60 * .85);
        assert e.profit == margin * e.quantity;
        assert POLICY.decisions(resized, 0).stream().anyMatch(row -> row[0].equals("Estimated fills"));
    }
}
