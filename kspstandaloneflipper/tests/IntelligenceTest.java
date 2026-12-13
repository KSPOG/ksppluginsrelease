package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ResearchSignalTest.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.RiskModelTest.*;

public final class IntelligenceTest {
    static final class Settings implements StandaloneFlipperConfig {
        int mask;
        public boolean automaticPaperTrading() { return (mask & 1) != 0; }
        public boolean useResearchData() { return (mask & 2) != 0; }
        public boolean adaptivePricing() { return (mask & 4) != 0; }
        public boolean adaptiveOfferTiming() { return (mask & 8) != 0; }
        public boolean adaptiveMarketRisk() { return (mask & 16) != 0; }
    }

    public static void main(String[] args) throws Exception {
        assert new Intelligence(new StandaloneFlipperConfig() {}).mask == 1;
        Settings c = new Settings();
        var q = quote(NOW, 1000, 1100, 6000);
        var profile = history(48, true);
        var weak = history(48, false);
        var pause = RiskModel.EMPTY.observe(batch(NOW-STEP, 0), NOW-STEP).observe(batch(NOW, 8), NOW);
        var book = StrategyStoreTest.book(48);
        for (int mask = 0; mask < 32; mask++) {
            c.mask = mask;
            var p = new AdaptivePolicy(c, SlotBook.EMPTY, 1000000, RANKING, NOW, pause);
            Intelligence s = p.intelligence;
            assert s.mask == mask && s.paper == ((mask & 1) != 0);
            assert (p.cash == 0) == s.risk;
            assert p.observedRisk == pause;
            var raw = ResearchSignal.evaluate(profile, q, NOW, p);
            var live = raw.live(s);
            assert (live.quality > 0) == s.data;
            assert (ResearchSignal.evaluate(weak, q, NOW, p).live(s).sizing < 1) == s.data;
            assert (live.pricing != 1) == s.pricing;
            assert (live.duration != 1) == s.timing;
            assert (raw.adapt(book, q, NOW, p, StandaloneFlipperConfig.Pricing.BALANCED)
                    .live(s).validatedOffset != 100) == s.pricing;
            assert p.crashBlocked(item(1, NOW, 850, 6000), 10, NOW);
            c.mask ^= 31;
            assert s.mask == mask && policy(c).intelligence.mask == c.mask;
        }
        // A 10% crash remains protected even after the moving reference starts smoothing.
        var first = sample(RiskModel.EMPTY, NOW-STEP, 1000, 6000);
        var crash = sample(first, NOW, 900, 6000);
        var defaults = new AdaptivePolicy(new StandaloneFlipperConfig() {}, SlotBook.EMPTY, 100000,
                RANKING, NOW, crash);
        assert defaults.cash > 0 && defaults.crashBlocked(item(42, NOW, 900, 6000), 10, NOW);
        var manual = new StandaloneFlipperConfig() {
            public boolean adaptiveMarketRisk() { return true; }
            public boolean manualCapital() { return true; }
            public int budget() { return 10000; }
            public int reserve() { return 0; }
        };
        assert new AdaptivePolicy(manual, SlotBook.EMPTY, 100000, RANKING, NOW, pause).cash == 10000;
    }
}
