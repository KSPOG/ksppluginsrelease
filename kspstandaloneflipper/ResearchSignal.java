package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.Locale;
import net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperConfig.Pricing;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperStrategy.*;

/** Public evidence adjusts existing candidates. No strategy result can create an order. */
final class ResearchSignal {
    static final ResearchSignal NONE = new ResearchSignal(0, 0, 1, 1, 1);
    final long samples;
    final double quality, duration, sizing, pricing;

    final int validatedOffset;
    final ResearchSignal original;

    private ResearchSignal(long samples, double quality, double duration, double sizing, double pricing) {
        this(samples, quality, duration, sizing, pricing, 100, null);
    }

    private ResearchSignal(long samples, double quality, double duration, double sizing, double pricing,
            int validatedOffset, ResearchSignal original) {
        this.original = original;
        this.validatedOffset = validatedOffset;
        this.samples = samples;
        this.quality = quality;
        this.duration = duration;
        this.sizing = sizing;
        this.pricing = pricing;
    }

    static ResearchSignal evaluate(AutoResearch.Profile p, StandaloneFlipperMarket.Quote q,
            long now, AdaptivePolicy policy) {
        if (p == null || (!policy.marketAuto && !policy.capitalAuto && !policy.timingAuto)
                || p.id != q.id || !q.name.equals(p.name) || q.members != p.members
                || q.analysis.fiveMinuteOnly || q.analysis.liquidity <= 0
                || p.samples < 12 || p.first <= 0 || p.lastObservation() < p.first
                || p.lastObservation() - p.first < 11 * 60000L
                || (p.lastObservation() - p.first) / (p.samples - 1) > 1800000L
                || now < p.lastObservation() || now - p.lastObservation() >= 900000L
                || p.lowTime > q.lowTime || p.highTime > q.highTime
                || !fresh(p.lowTime, now / 1000, 900) || !fresh(p.highTime, now / 1000, 900)
                || !fresh(q.lowTime, now / 1000, 300) || !fresh(q.highTime, now / 1000, 300)
                || p.meanFlow < 1 || p.positive < 0 || p.positive > p.samples)
            return NONE;
        long room = margin(q.low, q.high);
        if (room <= 0) return NONE;
        double volatility = p.volatility();
        double support = Math.max(0, Math.min(1, p.meanMargin / room));
        double stability = 1 - Math.min(1, volatility / 3);
        double flow = Math.min(1, p.meanFlow / q.analysis.liquidity);
        double strength = .30 * p.positive / p.samples + .25 * support + .25 * stability + .20 * flow;
        double trust = Math.min(1, p.samples / 48.0) * (1 - (now - p.lastObservation()) / 900000.0);
        double quality = (2 * strength - 1) * trust;
        if (!Double.isFinite(quality) || !Double.isFinite(p.meanFlow)) return NONE;
        // Never turn weak or falling live evidence into a faster or more aggressive bid.
        boolean cautious = policy.defensive || q.history.weak() || q.confidence < 50
                || q.analysis.trend == MarketAnalysis.Trend.FALLING;
        if (cautious || p.meanMargin <= 0 || volatility >= 3) quality = Math.min(0, quality);
        double relativeTime = Math.max(.85, Math.min(1.30, q.analysis.liquidity / p.meanFlow));
        if (cautious || quality <= 0) relativeTime = Math.max(1, relativeTime);
        return new ResearchSignal(p.samples, policy.marketAuto ? quality : 0,
                policy.timingAuto ? 1 + trust * (relativeTime - 1) : 1,
                policy.capitalAuto ? 1 - .35 * trust * (1 - strength) : 1,
                policy.marketAuto ? 1 + .25 * quality : 1);
    }

    ResearchSignal live(Intelligence settings) {
        if (this == NONE || !(settings.data || settings.pricing || settings.timing)) return NONE;
        ResearchSignal prior = original == null ? null : original.live(settings);
        return new ResearchSignal(samples, settings.data ? quality : 0, settings.timing ? duration : 1,
                settings.data ? sizing : 1, settings.pricing ? pricing : 1,
                settings.pricing ? validatedOffset : 100, settings.pricing ? prior : null);
    }

    ResearchSignal forEntry(StrategyBook book, ExecutionModel execution, StandaloneFlipperMarket.Quote q,
            long now, AdaptivePolicy policy, Pricing profile, boolean rebid) {
        if (rebid) return this;
        ResearchSignal candidate = adapt(book, q, now, policy, profile);
        return candidate != this && execution.rollback(q, profile, candidate.validatedOffset, now)
                ? this : candidate;
    }

    ResearchSignal adapt(StrategyBook book, StandaloneFlipperMarket.Quote q, long now,
            AdaptivePolicy policy, Pricing profile) {
        if (samples < 12 || !policy.marketAuto || policy.defensive || quality <= 0
                || q.confidence < 60 || q.analysis.fiveMinuteOnly || q.history.weak()
                || q.analysis.trend != MarketAnalysis.Trend.FLAT || profile == Pricing.CONSERVATIVE)
            return this;
        StrategyBook.Item item = book.items.get(q.id);
        if (item == null || !q.name.equals(item.name) || q.members != item.members
                || now < item.last || now - item.last >= 2 * MarketTape.FIVE
                || Math.min(q.lowTime, q.highTime) < item.last / 1000) return this;
        StrategyEvaluation test = item.result(profile);
        if (test == null || test.selected == StrategyEvaluation.BASE) return this;
        int target = StrategyEvaluation.offset(test.selected);
        // Keep the existing 0.75–1.25 envelope. Move at most ten percentage points.
        double shift = Math.max(-.10, Math.min(.10, .4 * (target / 100.0 - pricing)));
        return new ResearchSignal(samples, quality, duration, sizing, pricing + shift, target, this);
    }

    MarketAnalysis.Prices prices(StandaloneFlipperMarket.Quote q, MarketAnalysis.Prices base) {
        if (pricing == 1) return base;
        // Scale only the offsets already permitted by the trend and risk profile.
        int buy = q.low + (int) Math.round((base.buy - q.low) * pricing);
        int sell = q.high - (int) Math.round((q.high - base.sell) * pricing);
        return buy < sell && margin(buy, sell) > 0 ? new MarketAnalysis.Prices(buy, sell) : base;
    }

    int allocation(int ceiling) {
        return (int) Math.floor(ceiling * sizing);
    }

    double rate(double hourly) {
        return hourly * (1 + .20 * quality) / duration;
    }

    String explain() {
        return samples == 0 ? "Research neutral" : String.format(Locale.ROOT,
                "Research n=%d • score %+.1f%% • time ×%.2f • capital ×%.2f • offsets ×%.2f",
                samples, quality * 20, duration, sizing, pricing)
                + (validatedOffset == 100 ? "" : " • validated target " + validatedOffset + "%");
    }
}
