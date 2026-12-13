package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperConfig.Pricing;

/** Effective settings for one decision. Never writes to the user's config or trade history. */
final class AdaptivePolicy {
    final boolean capitalAuto, marketAuto, timingAuto, defensive;
    final Pricing profile;
    final Intelligence intelligence;
    final RiskModel observedRisk;
    final CapitalRisk protection;
    final long pauseSeconds;
    final int exposurePercent, realizedLimit;
    final int total, budget, reserve, cap, cash, minTotal, baseStale, waitMinutes, restMinutes;
    private final int manualQty,
            manualMargin,
            manualVolume,
            manualAge,
            manualDeviation,
            manualCrash,
            manualRoi;
    private final Pricing manualPricing;
    private final int risk;
    private final long inventory, exposure;
    private final Ranking ranking;

    AdaptivePolicy(StandaloneFlipperConfig c, SlotBook positions, long inventory, Ranking ranking) {
        this(c, positions, inventory, ranking, System.currentTimeMillis());
    }

    AdaptivePolicy(StandaloneFlipperConfig c, SlotBook positions, long inventory, Ranking ranking,
            long now) {
        this(c, positions, inventory, ranking, now, RiskModel.EMPTY);
    }

    AdaptivePolicy(StandaloneFlipperConfig c, SlotBook positions, long inventory, Ranking ranking,
            long now, RiskModel model) {
        intelligence = new Intelligence(c);
        observedRisk = model;
        if (!intelligence.risk) model = RiskModel.EMPTY;
        this.ranking = ranking;
        this.inventory = inventory;
        exposure = positions.riskExposure;
        boolean auto = c.automatic();
        capitalAuto = auto && !c.manualCapital();
        marketAuto = auto && !c.manualMarket();
        timingAuto = auto && !c.manualTiming();
        profile = c.riskProfile() == null ? Pricing.BALANCED : c.riskProfile();
        risk = profile == Pricing.CONSERVATIVE ? 0 : profile == Pricing.BALANCED ? 1 : 2;
        defensive = ranking.defensive();
        total =
                (int)
                        Math.min(
                                Integer.MAX_VALUE,
                                Math.min(Integer.MAX_VALUE, Math.max(0, inventory))
                                        + positions.managedExposure);
        int reservePct = (risk == 0 ? 20 : risk == 1 ? 10 : 5) + (defensive ? 5 : 0);
        reserve = capitalAuto ? (int) ((total * (long) reservePct + 99) / 100) : c.reserve();
        pauseSeconds = capitalAuto ? ranking.pauseSeconds(now) : 0;
        int trigger = 2 + 2 * risk;
        double drop = ranking.drawdownPct();
        protection = new CapitalRisk(model, positions, total, risk);
        realizedLimit = !capitalAuto ? 100 : pauseSeconds > 0 ? 0
                : drop >= 2 * trigger ? 50 : drop >= trigger ? 75 : 100;
        exposurePercent = capitalAuto ? Math.min(realizedLimit, model.market.percent) : 100;
        int baseBudget = capitalAuto ? total - reserve : c.budget();
        budget = capitalAuto ? Math.min(protection.ceiling, (int) ((long) baseBudget * exposurePercent / 100))
                : baseBudget;
        cap =
                capitalAuto
                        ? (int) (total * (30L + 10 * risk - (defensive ? 5 : 0))
                                * exposurePercent / 10000)
                        : c.itemCap();
        cash = positions.available(inventory, budget, reserve);
        minTotal =
                marketAuto
                        ? Math.max(
                                1,
                                Math.min(5000, baseBudget / (risk == 0 ? 400 : risk == 1 ? 800 : 1600)))
                        : c.minTotal();
        baseStale = timingAuto ? 20 - 5 * risk : c.staleMinutes();
        // Leave a usable offline window before the earliest adaptive stale check.
        waitMinutes = timingAuto ? 3 - risk : c.waitMinutes();
        restMinutes = timingAuto ? Math.max(2, baseStale / 3) : c.restMinutes();
        manualQty = c.maxQuantity();
        manualMargin = c.minMargin();
        manualVolume = c.minVolume();
        manualAge = c.maxAge();
        manualDeviation = c.volatility();
        manualCrash = c.crashPercent();
        manualRoi = c.minRoi();
        manualPricing = c.pricingStrategy();
    }

    int stale(Trade t, StandaloneFlipperMarket.Quote q) {
        return stale(t, q, System.currentTimeMillis(), false);
    }

    int stale(Trade t, StandaloneFlipperMarket.Quote q, long now, boolean betterAlternative) {
        return timingAuto ? OfferTiming.threshold(t, q, baseStale, now, betterAlternative) : baseStale;
    }

    static final class Rules {
        final int margin, volume, age, deviation, crash, roi, quantity, allocation;
        final Pricing pricing;

        Rules(
                int margin,
                int volume,
                int age,
                int deviation,
                int crash,
                int roi,
                int quantity,
                int allocation,
                Pricing pricing) {
            this.margin = margin;
            this.volume = volume;
            this.age = age;
            this.deviation = deviation;
            this.crash = crash;
            this.roi = roi;
            this.quantity = quantity;
            this.allocation = allocation;
            this.pricing = pricing;
        }
    }

    int observedDeviation(StandaloneFlipperMarket.Quote q) {
        return marketAuto && q.deviation == Integer.MAX_VALUE
                ? q.analysis.hourlyDeviation
                : q.deviation;
    }

    boolean crashBlocked(StandaloneFlipperMarket.Quote q, int threshold, long now) {
        if (q.analysis.blocked(threshold)) return true;
        // A fresh individual crash remains actionable even with market breadth disabled.
        RiskModel.Item item = observedRisk.items.get(q.id);
        return capitalAuto && item != null && "Crash".equals(item.reason)
                && StandaloneFlipperStrategy.fresh(item.gate.stamp, now / 1000, 300);
    }

    private int baseAge() {
        return risk == 0 ? 180 : risk == 1 ? 300 : 450;
    }

    private int baseVolume() {
        return risk == 0 ? 1000 : risk == 1 ? 500 : 250;
    }

    // Only completed, consecutive two-sided observations can support smaller orders.
    int retryFloor(StandaloneFlipperMarket.Quote q, long now) {
        boolean stable = q.history.recentRun(now / 1000)
                && q.analysis.trend == MarketAnalysis.Trend.FLAT && q.history.stability >= 75
                && q.history.trend == MarketAnalysis.Trend.FLAT && q.history.typicalFlow * 12L >= baseVolume() / 2
                && q.fastMargin > 0 && q.hourMargin > 0 && q.deviation <= 5
                && q.analysis.materialDropBps == 0 && q.confidence >= 60
                && protection.model.percent(q.id) == 100;
        if (!stable) return baseVolume();
        // Small F2P lots still need enough GP turnover on both sides. The
        // secondary quantity cap remains one percent, rounded down.
        int floor = baseVolume() / 2;
        if (!q.members && q.low >= 2500 && q.history.recentRun(now / 1000, 6)
                && q.history.stability >= 90 && q.analysis.liquidity * (long) q.low >= 500000)
            floor = Math.max(100, floor * 3 / 4);
        return floor;
    }

    // Never relax manual limits, degraded quotes, weak history or loss restrictions.
    String retryBlock(StandaloneFlipperMarket.Quote q, int floor) {
        if (!marketAuto) return "manual";
        if (defensive) return "defensive";
        if (q.analysis.fiveMinuteOnly) return "degraded";
        if (q.history.weak()) return "weak history";
        if (q.analysis.trend == MarketAnalysis.Trend.FALLING) return "falling";
        if (ranking.performance(q.id) < 75) return "performance";
        return q.analysis.liquidity < floor ? "below floor" : null;
    }

    int retryQuantity(StandaloneFlipperMarket.Quote q, int quantity) {
        int flow = q.analysis.liquidity;
        return flow < baseVolume() ? Math.min(quantity, flow / 100) : quantity;
    }

    boolean fundingRiskBlocked(boolean fundFromBank) {
        return capitalAuto && (protection.model.market.percent == 0
                || (fundFromBank && (observedRisk == RiskModel.EMPTY || observedRisk == RiskModel.PENDING)));
    }

    String ceilingSource() {
        String observed = observedRisk == RiskModel.PENDING ? "pending" : observedRisk.market.percent + "%";
        return "adaptiveRisk=" + intelligence.risk + " observed=" + observed
                + " applied=" + (capitalAuto && intelligence.risk ? protection.model.market.percent + "%" : "off")
                + " realizedLimit=" + realizedLimit + "% effective=" + exposurePercent + "%";
    }

    private int baseRoi() {
        return risk == 0 ? 200 : risk == 1 ? 100 : 50;
    }

    Rules rules(StandaloneFlipperMarket.Quote q) {
        Rules normal = baseRules(q);
        if (!q.analysis.fiveMinuteOnly) return normal;
        // Tighten even manual settings, without relaxing a stricter user threshold.
        return new Rules(
                Math.max(2, normal.margin),
                (int) Math.min(Integer.MAX_VALUE, Math.max(1000L, 2L * normal.volume)),
                Math.min(StandaloneFlipperMarket.FALLBACK_PRICE_AGE, normal.age),
                normal.deviation > 0 ? Math.min(5, normal.deviation) : 5,
                Math.min(5, normal.crash),
                (int) Math.min(Integer.MAX_VALUE, Math.max(200L, normal.roi + 50L)),
                Math.min(normal.quantity, Math.max(1, q.analysis.liquidity / 200)),
                normal.allocation / 2,
                Pricing.CONSERVATIVE);
    }

    private boolean reduceForMarket(StandaloneFlipperMarket.Quote q) {
        return capitalAuto && (q.history.weak() || q.confidence < 50);
    }

    int freeMarketRoom() {
        int percent = protection.model.freeGate.percent;
        if (!capitalAuto || percent >= exposurePercent) return cash;
        long room = (long) (total - reserve) * percent / 100 - exposure;
        return (int) Math.min(cash, Math.max(0, room));
    }

    MarketAnalysis.Prices entryPrices(StandaloneFlipperMarket.Quote q, Pricing style) {
        MarketAnalysis.Prices base = q.analysis.prices(q.low, q.high, style);
        if (!marketAuto || style == Pricing.CONSERVATIVE || defensive || q.analysis.fiveMinuteOnly
                || q.analysis.trend != MarketAnalysis.Trend.FLAT || q.history.weak()
                || q.deviation > 5 || q.fastMargin <= 0 || q.hourMargin <= 0) return base;
        return q.analysis.balanceTicks(base, q.low, q.high);
    }

    private Rules baseRules(StandaloneFlipperMarket.Quote q) {
        int flow = q.analysis.liquidity;
        int performance = ranking.performance(q.id);
        int exposure = cap > 0 || capitalAuto ? Math.min(cap, cash) : cash;
        int allocation = ranking.allocation(q.id, exposure);
        if (reduceForMarket(q)) allocation = (int) (allocation * 3L / 4);
        if (capitalAuto) {
            allocation = protection.allocation(q, allocation);
            // Members worlds may fall back to F2P. Respect that market's own aggregate ceiling too.
            if (!q.members) allocation = Math.min(allocation, freeMarketRoom());
        }
        int quantity = capitalAuto ? Math.max(1, flow / (100 - 20 * risk)) : manualQty;
        if (!marketAuto)
            return new Rules(
                    manualMargin,
                    manualVolume,
                    manualAge,
                    manualDeviation,
                    manualCrash,
                    manualRoi,
                    quantity,
                    allocation,
                    manualPricing);
        boolean thin = flow < 500;
        boolean fast = flow >= 5000;
        boolean cautious =
                q.deviation == Integer.MAX_VALUE
                        || q.history.weak()
                        || performance < 75
                        || q.analysis.trend == MarketAnalysis.Trend.FALLING
                        || defensive;
        int age = baseAge();
        if (fast || cautious) age = age * 2 / 3;
        int deviation = Math.max(3, 10 + 5 * risk - (thin ? 3 : 0) - (cautious ? 3 : 0));
        int crash = Math.max(3, 5 + 5 * risk - (cautious ? 2 : 0));
        int volume = baseVolume();
        if (q.low >= 10000) volume /= 2;
        if (cautious) volume += volume / 2;
        if (!q.analysis.fiveMinuteOnly) volume = q.history.flowFloor(volume);
        int roi = baseRoi() + (cautious ? 50 : 0) + (thin ? 25 : 0);
        int margin = Math.max(1, q.low / (fast ? 2000 : 1000));
        Pricing pricing =
                cautious || thin || q.analysis.trend == MarketAnalysis.Trend.UNKNOWN
                        ? Pricing.CONSERVATIVE
                        : profile;
        if (pricing == Pricing.AGGRESSIVE && !fast && performance < 100) pricing = Pricing.BALANCED;
        return new Rules(margin, volume, age, deviation, crash, roi, quantity, allocation, pricing);
    }

    String capitalReason() {
        if (pauseSeconds > 0) return "Loss pause " + pauseSeconds + "s";
        if (capitalAuto && protection.model == RiskModel.PENDING)
            return "Awaiting verified market risk evidence";
        if (capitalAuto && protection.model.market.percent == 0)
            return "Market pause • " + protection.model.status + " • recovery "
                    + protection.model.market.clean + "/3";
        if (cash == 0 && inventory <= reserve) return "Inventory at or below reserve " + reserve + " GP";
        if (cash == 0 && capitalAuto && protection.remainingHundredths < 20)
            return "Stress allowance exhausted";
        if (cash == 0) return "Exposure " + exposure + " GP meets budget " + budget + " GP";
        return capitalAuto ? "Automatic ceiling " + exposurePercent + "%" : "Manual budget";
    }

    java.util.List<Object[]> decisions(MarketScan scan, long reserved) {
        java.util.List<Object[]> rows = new java.util.ArrayList<>();
        String capital = capitalAuto ? profile.name() : "Manual";
        String market = marketAuto ? profile.name() : "Manual";
        rows.add(
                new Object[] {
                    "Capital",
                    total + " GP",
                    capital + " / inventory plus managed exposure excluding unconfirmed bids"
                });
        rows.add(
                new Object[] {
                    "Reserve / item cap",
                    reserve + " / " + cap + " GP",
                    capitalAuto && defensive ? "Increased reserve after a realized loss" : capital
                });
        rows.add(
                new Object[] {
                    "Budget / committed",
                    budget + " / " + reserved + " GP",
                    "Spendable now: " + cash + " GP • " + capitalReason()
                });
        rows.add(new Object[] {"Realized drawdown", ranking.drawdownLabel(),
                ranking.peakCapital() == 0 ? "Waiting for a funded settlement"
                        : "Peak " + ranking.peakCapital() + " GP / worst drop "
                                + ranking.maximumDrawdown() + " GP"});
        rows.add(new Object[] {"Exposure limit", exposurePercent + "% of budget",
                !capitalAuto ? "Manual capital settings"
                        : pauseSeconds > 0 ? "Three losses / new buys paused for " + pauseSeconds + " s"
                        : exposurePercent < 100 ? "Market or drawdown restriction"
                        : "Full profile limits"});
        rows.add(new Object[] {"Portfolio stress", protection.severe + " / " + protection.allowance + " GP",
                (intelligence.risk ? protection.model.status : "Market model off") + (capitalAuto ? " • see Research → Risk" : " • manual capital")});
        rows.add(new Object[] {"Minimum net", minTotal + " GP", market + " / after estimated fees"});
        rows.add(
                new Object[] {
                    "Stale / online / rest",
                    baseStale + " / " + waitMinutes + " / " + restMinutes + " min",
                    timingAuto
                            ? profile + " / stale time varies by remaining quantity and flow"
                            : "Manual"
                });
        rows.add(
                new Object[] {
                    "Base ROI / volume / age",
                    marketAuto
                            ? baseRoi() + " bps / " + baseVolume() + " / " + baseAge() + " s"
                            : manualRoi + " bps / " + manualVolume + " / " + manualAge + " s",
                    marketAuto
                            ? "Adjusted by item price, liquidity, data availability and results"
                            : "Manual market settings"
                });
        rows.add(
                new Object[] {
                    "Last scan", scan.eligible + " of " + scan.scanned + " eligible", scan.filters
                });
        rows.add(new Object[] {"Capital ceiling", exposurePercent + "%", ceilingSource()});
        for (String line : scan.diagnostics)
            rows.add(new Object[] {"Scanner", "First rejection per pass", line});
        MarketScan.Entry e = scan.best();
        if (e != null) {
            StandaloneFlipperMarket.Quote q = e.quote;
            Rules r = rules(q);
            rows.add(new Object[] {"Portfolio weights", q.name, e.factors.explain()});
            if (e.completion < 1)
                rows.add(new Object[] {"Verified execution", q.name, String.format(java.util.Locale.ROOT,
                        "Ranking ×%.3f • at least eight matching receipts", e.completion)});
            rows.add(new Object[] {"Historical research", q.name, e.signal.explain()});
            rows.add(new Object[] {"Estimated fills", "Buy " + e.fillSeconds(true) + " s / sell "
                    + e.fillSeconds(false) + " s", "Flow estimate for " + e.quantity
                    + " units per side. Cycle also includes overhead and settled timing."});
            rows.add(
                    new Object[] {
                        "Last top candidate",
                        q.name,
                        e.quantity
                                + " units at "
                                + e.prices.buy
                                + " GP / expected net "
                                + e.profit
                                + " GP"
                    });
            rows.add(
                    new Object[] {
                        "Market evidence",
                        q.confidence + "/100 confidence",
                        q.history.samples + " intervals / " + q.history.trend
                                + (q.history.stability < 0 ? " / stability pending"
                                        : " / stability " + q.history.stability + "%")
                                + " / estimated cycle " + e.minutes() + " min"
                    });
            rows.add(
                    new Object[] {
                        "Current pricing",
                        r.pricing.name(),
                        market
                                + " / "
                                + q.analysis.trend
                                + (q.analysis.fiveMinuteOnly ? " / verified 5m count " : " / flow ")
                                + q.analysis.liquidity
                                + (q.deviation == Integer.MAX_VALUE
                                        ? " / missing 5m or hourly comparison"
                                        : "")
                                + (defensive ? " / last result negative" : "")
                    });
            rows.add(
                    new Object[] {
                        "Allocation / unit limit",
                        e.signal.allocation(r.allocation) + " GP / " + r.quantity,
                        capital
                                + " / score " + ranking.itemScore(q.id) + "/100"
                                + (reduceForMarket(q)
                                        ? " / market cut 25%" : "")
                                + " / performance weight "
                                + ranking.performance(q.id)
                                + "% / buy limit left "
                                + e.remaining
                    });
            rows.add(
                    new Object[] {
                        "Net per unit / ROI",
                        r.margin + " GP / " + r.roi + " bps",
                        market + (q.analysis.fiveMinuteOnly ? " / minimum 5m count " : " / minimum hourly volume ")
                                + (q.analysis.liquidity < r.volume ? retryFloor(q, scan.time) + " (secondary)" : r.volume)
                    });
            rows.add(
                    new Object[] {
                        "Age / deviation / drop",
                        r.age + " s / " + r.deviation + "% / " + r.crash + "%",
                        market
                                + " / observed deviation "
                                + (observedDeviation(q) == Integer.MAX_VALUE
                                        ? "unknown"
                                        : observedDeviation(q) + "%")
                    });
        }
        return rows;
    }
}
