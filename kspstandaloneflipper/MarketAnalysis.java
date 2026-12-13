package net.runelite.client.plugins.microbot.kspstandaloneflipper;

/** Immutable evidence from the same validated buckets as the displayed quote. */
final class MarketAnalysis {
    enum Trend {
        UNKNOWN,
        FALLING,
        FLAT,
        RISING
    }

    final Trend trend;
    final boolean fiveMinuteOnly;
    final long flowStamp;

    // Actual five-minute counts are a conservative lower bound, never a projected hourly total.
    static MarketAnalysis fiveMinuteOnly(int low, int high, int fastLow, int fastHigh,
            int lowCount, int highCount) {
        return new MarketAnalysis(low, high, fastLow, fastHigh, lowCount, highCount);
    }

    private MarketAnalysis(int low, int high, int fastLow, int fastHigh,
            int lowCount, int highCount) {
        fiveMinuteOnly = true;
        flowStamp = 0;
        lowFlow = lowCount;
        highFlow = highCount;
        liquidity = Math.min(lowCount, highCount);
        trend = Trend.UNKNOWN;
        hourlyDeviation = Integer.MAX_VALUE;
        materialDropBps = 0;
        drawdownBps = Math.max(decline(low, fastLow), decline(high, fastHigh));
    }

    final int drawdownBps, liquidity, hourlyDeviation, materialDropBps;
    private final int lowFlow, highFlow;

    MarketAnalysis(
            int low,
            int high,
            int hourLow,
            int hourHigh,
            int fastLow,
            int fastHigh,
            int lowVolume,
            int highVolume,
            int fastLowVolume,
            int fastHighVolume) {
        this(low, high, hourLow, hourHigh, fastLow, fastHigh, lowVolume, highVolume,
                fastLowVolume, fastHighVolume, 0, 0);
    }

    MarketAnalysis(int low, int high, int hourLow, int hourHigh, int fastLow, int fastHigh,
            int lowVolume, int highVolume, int fastLowVolume, int fastHighVolume,
            long hourStamp, long fastStamp) {
        fiveMinuteOnly = false;
        lowFlow = flow(lowVolume, fastLowVolume);
        highFlow = flow(highVolume, fastHighVolume);
        liquidity = Math.min(lowFlow, highFlow);
        flowStamp = liquidity < Math.min(lowVolume, highVolume) ? fastStamp : hourStamp;
        hourlyDeviation =
                Math.max(
                        StandaloneFlipperStrategy.deviation(low, hourLow),
                        StandaloneFlipperStrategy.deviation(high, hourHigh));
        drawdownBps = Math.max(drop(low, hourLow, fastLow), drop(high, hourHigh, fastHigh));
        materialDropBps = Math.max(material(low, hourLow, fastLow), material(high, hourHigh, fastHigh));
        if (hourLow <= 0 || hourHigh <= 0) {
            trend = Trend.UNKNOWN;
            return;
        }
        // Blend the latest midpoint with the five-minute midpoint when both sides exist.
        long current = (long) low + high;
        long recent = fastLow > 0 && fastHigh > 0 ? (long) fastLow + fastHigh : current;
        long baseline = 2L * ((long) hourLow + hourHigh);
        long change = (current + recent - baseline) * 10000 / baseline;
        trend = change <= -100 ? Trend.FALLING : change >= 100 ? Trend.RISING : Trend.FLAT;
    }

    private static int flow(int hourly, int recent) {
        return recent < 0 ? hourly : (int) Math.min(hourly, 12L * recent);
    }

    private static int decline(int value, int reference) {
        return value <= 0 || value >= reference
                ? 0
                : (int) ((reference - value) * 10000L / reference);
    }

    // A one-GP move can exceed 10% at low prices. Keep raw drawdown for entry safeguards.
    static int materialDecline(int value, int reference) {
        return reference - (long) value > 1 ? decline(value, reference) : 0;
    }

    private static int material(int latest, int hour, int recent) {
        return Math.max(materialDecline(latest, hour),
                Math.max(materialDecline(latest, recent), materialDecline(recent, hour)));
    }

    private static int drop(int latest, int hour, int recent) {
        return Math.max(
                decline(latest, hour), Math.max(decline(latest, recent), decline(recent, hour)));
    }

    boolean blocked(int percent) {
        return drawdownBps >= Math.max(1, Math.min(100, percent)) * 100;
    }

    // Assume 5% participation on each sequential leg and at least one minute of overhead.
    long fillMillis(boolean buy, int quantity) {
        int flow = buy ? lowFlow : highFlow;
        return flow <= 0 || quantity <= 0 ? 0 : 72000000L * quantity / flow;
    }

    double cycleHours(int quantity) {
        if (quantity <= 0 || liquidity <= 0) return Double.POSITIVE_INFINITY;
        return 1.0 / 60 + 20.0 * quantity / lowFlow + 20.0 * quantity / highFlow;
    }

    static final class Prices {
        final int buy, sell;

        Prices(int buy, int sell) {
            this.buy = buy;
            this.sell = sell;
        }
    }

    // Shift one existing tick of improvement toward the slower leg, never
    // widening the quoted range or paying more in net spread for the shift.
    Prices balanceTicks(Prices base, int low, int high) {
        if (liquidity <= 0) return base;
        int buy = base.buy, sell = base.sell;
        if (lowFlow * 2L <= highFlow && sell < high) {
            buy++;
            sell++;
        } else if (highFlow * 2L <= lowFlow && buy > low) {
            buy--;
            sell--;
        }
        long margin = StandaloneFlipperStrategy.margin(base.buy, base.sell);
        if (margin <= 0 || StandaloneFlipperStrategy.margin(buy, sell) < margin) return base;
        // A tax boundary can permit a lower ask for exactly the same proceeds.
        if (sell - buy > 1 && StandaloneFlipperStrategy.margin(buy, sell - 1)
                == StandaloneFlipperStrategy.margin(buy, sell)) sell--;
        return new Prices(buy, sell);
    }

    Prices prices(int low, int high, StandaloneFlipperConfig.Pricing strategy) {
        long room = Math.max(0, StandaloneFlipperStrategy.margin(low, high) - 1);
        int pct =
                strategy == StandaloneFlipperConfig.Pricing.CONSERVATIVE
                        ? 0
                        : strategy == StandaloneFlipperConfig.Pricing.AGGRESSIVE ? 20 : 10;
        int bid =
                trend == Trend.FALLING || trend == Trend.UNKNOWN
                        ? 0
                        : trend == Trend.RISING ? pct + pct / 2 : pct;
        int ask = trend == Trend.FALLING ? pct + 10 : trend == Trend.RISING ? pct / 2 : pct;
        return new Prices(low + (int) (room * bid / 100), high - (int) (room * ask / 100));
    }
}
