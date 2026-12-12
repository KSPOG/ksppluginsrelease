package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.Locale;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperStrategy.*;

/** A bounded adjustment to a live candidate. Neither virtual cash nor virtual fills are inputs. */
final class ResearchSignal {
    static final ResearchSignal NONE = new ResearchSignal(0, 0, 1, 1, 1);
    final long samples;
    final double quality, duration, sizing, pricing;

    private ResearchSignal(long samples, double quality, double duration, double sizing, double pricing) {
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
                || p.samples < 12 || p.first <= 0 || p.wallet.last < p.first
                || p.wallet.last - p.first < 11 * 60000L
                || (p.wallet.last - p.first) / (p.samples - 1) > 1800000L
                || now < p.wallet.last || now - p.wallet.last >= 900000L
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
        double trust = Math.min(1, p.samples / 48.0) * (1 - (now - p.wallet.last) / 900000.0);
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
                samples, quality * 20, duration, sizing, pricing);
    }
}
