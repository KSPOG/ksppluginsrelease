package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperConfig.Pricing;

import java.util.List;

public final class AdaptivePolicyTest {
    private static class Settings implements StandaloneFlipperConfig {
        Pricing risk = Pricing.BALANCED;
        boolean capital, market, timing, bank;

        public Pricing riskProfile() {
            return risk;
        }

        public boolean manualCapital() {
            return capital;
        }

        public boolean manualMarket() {
            return market;
        }

        public boolean manualTiming() {
            return timing;
        }

        public boolean fundFromBank() {
            return bank;
        }

        public int staleMinutes() {
            return 42;
        }

        public int budget() {
            return 123456;
        }

        public int maxQuantity() {
            return 19;
        }
    }

    private static StandaloneFlipperMarket.Quote quote(int flow, int deviation) {
        return new StandaloneFlipperMarket.Quote(
                42,
                "Item",
                false,
                10000,
                100,
                150,
                flow,
                10,
                10,
                deviation,
                47,
                47,
                new MarketAnalysis(100, 150, 100, 150, 100, 150, flow, flow, -1, -1));
    }

    private static AdaptivePolicy snapshot(Settings c, Trade... trades) {
        return new AdaptivePolicy(c, SlotBook.EMPTY, 500000, new Ranking(List.of(trades)));
    }

    public static void main(String[] args) {
        Settings c = new Settings();
        Ranking empty = new Ranking(List.of());
        AdaptivePolicy b = snapshot(c);
        assert b.total == 500000 && b.reserve == 50000 && b.cap == 200000 && b.cash == 450000;
        StandaloneFlipperMarket.Quote fast = quote(8000, 0),
                thin = quote(200, 0),
                fallback = quote(8000, Integer.MAX_VALUE);
        AdaptivePolicy.Rules r = b.rules(fast);
        assert r.allocation == 150000 && r.quantity == 100 && r.pricing == Pricing.BALANCED;
        assert b.rules(thin).pricing == Pricing.CONSERVATIVE && b.rules(thin).roi > r.roi;
        assert b.rules(fallback).pricing == Pricing.CONSERVATIVE
                && b.observedDeviation(fallback) == 0;
        assert b.rules(fallback).deviation < r.deviation && b.rules(fallback).volume > r.volume;
        Trade t = new Trade(42, "Item", 100, 1000, 1200, 0);
        SlotBook pending = new SlotBook(List.of(t));
        assert new AdaptivePolicy(c, pending, 500000, empty).cash == 350000;
        t.phase = Trade.Phase.BUYING;
        AdaptivePolicy active = new AdaptivePolicy(c, new SlotBook(List.of(t)), 400000, empty);
        assert active.total == 500000 && active.cash == 350000;
        assert b.stale(t, fast) < b.stale(t, thin) && b.stale(t, null) == 15;
        assert new AdaptivePolicy(c, SlotBook.EMPTY, 1, empty).cash == 0;
        assert new AdaptivePolicy(c, SlotBook.EMPTY, Long.MAX_VALUE, empty).total
                == Integer.MAX_VALUE;
        c.risk = Pricing.CONSERVATIVE;
        AdaptivePolicy low = snapshot(c);
        assert low.reserve == 100000 && low.cap == 150000 && low.rules(fast).age < r.age;
        c.risk = Pricing.AGGRESSIVE;
        AdaptivePolicy high = snapshot(c);
        assert high.reserve == 25000
                && high.cap == 250000
                && high.rules(fast).pricing == Pricing.AGGRESSIVE;
        assert low.minTotal > b.minTotal && b.minTotal > high.minTotal;
        assert high.rules(fast).quantity > r.quantity && low.rules(fast).volume > r.volume;
        t.phase = Trade.Phase.COMPLETE;
        t.cost = 100000;
        t.proceeds = 99000;
        t.updated = 100;
        t.sold = t.purchased = 100;
        AdaptivePolicy loss = snapshot(c, t);
        assert loss.reserve == 50000 && loss.cap == 225000 && loss.rules(fast).allocation == 112500;
        assert loss.rules(fast).pricing == Pricing.CONSERVATIVE;
        Trade win = new Trade(43, "Other", 1, 100, 150, 1);
        win.phase = Trade.Phase.COMPLETE;
        win.cost = 100;
        win.proceeds = 150;
        win.updated = 200;
        assert !snapshot(c, win, t).defensive;
        c.capital = true;
        AdaptivePolicy manual = snapshot(c);
        assert manual.budget == 123456 && manual.rules(fast).quantity == 19 && manual.marketAuto;
        c.market = c.timing = true;
        manual = snapshot(c);
        assert manual.stale(t, fast) == 42 && manual.rules(fast).margin == c.minMargin();
        assert manual.observedDeviation(fallback) == Integer.MAX_VALUE;
        AdaptivePolicy legacy =
                snapshot(
                        new Settings() {
                            public boolean automatic() {
                                return false;
                            }
                        });
        assert legacy.budget == manual.budget && !legacy.marketAuto && !legacy.timingAuto;
        Settings invalid =
                new Settings() {
                    public int budget() {
                        return 0;
                    }

                    public int maxAge() {
                        return 0;
                    }
                };
        assert SessionPolicy.effectiveInvalid(invalid) == null;
        invalid.bank = true;
        assert SessionPolicy.effectiveInvalid(invalid) != null;
        invalid.bank = false;
        invalid.market = true;
        assert SessionPolicy.effectiveInvalid(invalid) != null;
        MarketScan.Top top = new MarketScan.Top();
        top.add(
                new MarketScan.Entry(
                        fast, fast.analysis.prices(100, 150, r.pricing), 20, 500, 900, 100));
        assert b.decisions(top.snapshot(1, 1, 1, ""), 0).size()
                > b.decisions(MarketScan.EMPTY, 0).size();
        System.out.println(
                "Automatic profiles, overrides, capital, timing, diagnostics and feedback passed");
    }
}
