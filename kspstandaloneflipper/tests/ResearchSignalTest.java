package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.List;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperMarket.Quote;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperConfig.Pricing;

public final class ResearchSignalTest {
    static final long NOW = 1800000000000L;
    static final Ranking RANKING = new Ranking(List.of());
    static final AdaptivePolicy POLICY = policy(new StandaloneFlipperConfig() {});

    static AdaptivePolicy policy(StandaloneFlipperConfig c) {
        return new AdaptivePolicy(c, SlotBook.EMPTY, 1_000_000, RANKING, NOW);
    }

    static Quote quote(long time, int low, int high, int flow) {
        return new Quote(42, "Example", false, 5000, low, high, flow,
                time / 1000, time / 1000, 0, 90, 90,
                new MarketAnalysis(low, high, low, high, low, high, flow, flow, -1, -1));
    }

    static AutoResearch.Profile history(int count, boolean strong) {
        AutoResearch.Profile p = new AutoResearch.Profile(42);
        for (int i = count - 1; i >= 0; i--) {
            long time = NOW - i * 60000L;
            int price = strong ? 1000 : 1000 + (i % 2) * 90;
            Quote q = quote(time, price, strong ? 1100 : price + 1, strong ? 12000 : 100);
            p.observe(q, MarketTape.Point.fresh(q, time));
        }
        p.check(NOW);
        return p;
    }

    public static void main(String[] args) {
        var q = quote(NOW, 1000, 1100, 6000);
        var base = q.analysis.prices(q.low, q.high, Pricing.BALANCED);
        var profile = history(48, true);
        var strong = ResearchSignal.evaluate(profile, q, NOW, POLICY);
        var weak = ResearchSignal.evaluate(history(48, false), q, NOW, POLICY);
        assert strong.rate(100) > 100 && weak.rate(100) < 100;
        assert strong.prices(q, base).buy > base.buy && strong.prices(q, base).sell < base.sell;
        assert weak.prices(q, base).buy < base.buy && weak.prices(q, base).sell > base.sell;
        assert strong.duration == .85 && weak.duration == 1.30;
        assert strong.allocation(10000) == 10000 && weak.allocation(10000) >= 6500
                && weak.allocation(10000) < 10000;
        assert ResearchSignal.evaluate(history(11, true), q, NOW, POLICY) == ResearchSignal.NONE;
        assert ResearchSignal.evaluate(profile, quote(NOW+900000,1000,1100,6000),
                NOW+900000, POLICY) == ResearchSignal.NONE;
        assert ResearchSignal.evaluate(profile, q, NOW-1, POLICY) == ResearchSignal.NONE;
        assert ResearchSignal.evaluate(profile, q, NOW+301000, POLICY) == ResearchSignal.NONE;
        assert ResearchSignal.evaluate(null, q, NOW, POLICY) == ResearchSignal.NONE;
        var degraded = new Quote(42,"Example",false,5000,1000,1100,6000,NOW/1000,NOW/1000,0,90,90,
                MarketAnalysis.fiveMinuteOnly(1000,1100,1000,1100,6000,6000));
        assert ResearchSignal.evaluate(profile, degraded, NOW, POLICY) == ResearchSignal.NONE;
        var manual = policy(new StandaloneFlipperConfig() {
            public boolean automatic() { return false; }
        });
        assert ResearchSignal.evaluate(profile, q, NOW, manual) == ResearchSignal.NONE;
        var custom = policy(new StandaloneFlipperConfig() {
            public boolean manualMarket() { return true; }
            public boolean manualTiming() { return true; }
        });
        var capOnly = ResearchSignal.evaluate(history(48, false), q, NOW, custom);
        assert capOnly.prices(q, base) == base && capOnly.rate(100) == 100 && capOnly.allocation(100) < 100;
        profile.members = true;
        assert ResearchSignal.evaluate(profile, q, NOW, POLICY) == ResearchSignal.NONE;
    }
}
