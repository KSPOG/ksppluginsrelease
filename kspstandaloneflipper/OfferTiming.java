package net.runelite.client.plugins.microbot.kspstandaloneflipper;

/** Timing affects opt-in cancellation checks only. It never authorizes a GE action. */
final class OfferTiming {
    private OfferTiming() {}

    static long exposure(Trade t, long now) {
        return t.created <= 0 || now < t.created ? 0 : (now - t.created) / 60000;
    }

    static int threshold(Trade t, StandaloneFlipperMarket.Quote q, int base, long now,
            boolean betterAlternative) {
        int left = t.buying() ? t.requested - t.purchased : t.outstanding();
        long fill = q == null ? 0 : q.analysis.fillMillis(t.buying(), left);
        long minutes = fill <= 0 ? base : 3 + (fill + 59999) / 60000;
        minutes = Math.min(2L * base, minutes);
        int filled = t.buying() ? t.purchased : t.sold - t.soldBefore;
        if (filled > 0 && left > 0) {
            // Preserve a progress window on either side, especially near completion.
            minutes += filled >= left ? 3 : 1;
            // Measure this leg through the last progress update only. Bound
            // the influence of delayed observations and ignore recovered legs.
            long elapsed = t.updated - t.legStarted;
            if (t.dispatched && !t.recovered && t.bankUnits == 0 && t.abortAt == 0
                    && t.terminal.isEmpty() && t.legStarted >= t.created && t.updated <= now
                    && elapsed >= 60000 && elapsed <= base * 60000L && filled >= 2
                    && fill > 0 && q.id == t.item
                    && StandaloneFlipperStrategy.fresh(q.lowTime, now / 1000, 300)
                    && StandaloneFlipperStrategy.fresh(q.highTime, now / 1000, 300)) {
                long pace = (long) Math.ceil(elapsed / 60000.0 * left / filled);
                long expected = (fill + 59999) / 60000;
                minutes += Math.max(-1, Math.min(2, (pace - expected) / 2));
            }
        } else if (t.buying() && betterAlternative) {
            minutes = minutes * 3 / 4;
        }
        if (q != null && q.history.weak()) minutes = Math.min(base, minutes);
        // Long-running positions receive an earlier check, never an immediate forced exit.
        if (exposure(t, now) >= 3L * base) minutes = Math.min(minutes, Math.max(3, base / 2));
        return (int) Math.max(3, Math.min(2L * base, minutes));
    }

    static boolean comparable(Trade t, long now) {
        return t.phase == Trade.Phase.BUYING && t.dispatched && t.purchased == 0
                && t.abortAt == 0 && t.terminal.isEmpty() && now - t.updated >= 180000;
    }

    static boolean saleEvidence(Trade t, StandaloneFlipperMarket.Quote q) {
        return q != null && q.id == t.item && q.confidence >= 40
                && q.highTime > Math.max(t.created, t.legStarted) / 1000
                && (q.history.stability < 0 || q.history.stability >= 25);
    }

    static boolean canLower(Trade t, int target, int maxLoss) {
        return target > 0 && target < t.sell && t.permits(t.sell - 1, maxLoss);
    }

    static final class Comparison {
        final long time, updated;
        final StandaloneFlipperMarket.Quote original;
        final MarketScan.Entry alternative;
        final double currentRate;

        Comparison(long time, Trade t, StandaloneFlipperMarket.Quote original,
                MarketScan.Entry alternative, Ranking ranking) {
            this(time, t, original, alternative, ranking, ResearchSignal.NONE);
        }

        Comparison(long time, Trade t, StandaloneFlipperMarket.Quote original,
                MarketScan.Entry alternative, Ranking ranking, ResearchSignal signal) {
            this.time = time;
            this.updated = t.updated;
            this.original = original;
            this.alternative = alternative;
            long margin = StandaloneFlipperStrategy.margin(t.buy, Math.min(t.sell, original.high));
            currentRate = signal.rate(ranking.hourly(original, margin, t.requested));
        }

        boolean better() {
            return alternative != null && alternative.quote.confidence >= 60
                    && (!original.members || alternative.quote.members)
                    && alternative.hourly > 1.5 * currentRate;
        }

        String explain() {
            return Math.round(currentRate) + " GP/h vs "
                    + (alternative == null ? "no eligible alternative"
                            : alternative.quote.name + " " + Math.round(alternative.hourly) + " GP/h");
        }
    }
}
