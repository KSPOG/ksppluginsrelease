package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.MarketTape.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperConfig.Pricing;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperStrategy.tax;

/** Small, fixed search space. No live account state or order actions. */
final class StrategyEvaluation {
    static final int BLOCK = 12, FOLDS = 3, SAMPLES = BLOCK * (FOLDS + 1);
    static final int BASE = 1;
    static int offset(int arm) { return 75 + 25 * arm; }

    static final class Trial {
        final long net, drawdown, downside;
        final int closed;

        Trial(long net, long drawdown, long downside, int closed) {
            if (closed < 0 || closed > BLOCK / 3 || drawdown < 0 || downside < 0
                    || Math.abs((double) net) > 1e17 || drawdown > 1e17 || downside > 1e17)
                throw new IllegalArgumentException("Invalid strategy observation");
            this.net = net;
            this.drawdown = drawdown;
            this.downside = downside;
            this.closed = closed;
        }

        long score() { return net - drawdown - downside; }

        boolean beats(Trial other) {
            return closed >= 2 && other.closed >= 2 && score() > 0
                    && score() - other.score() >= Math.max(5, Math.ceil(Math.abs(other.score()) * .05));
        }
    }

    static Trial replay(List<Point> points, Pricing pricing, int arm) {
        PaperStrategy wallet = new PaperStrategy(pricing, AutoResearch.CAPITAL);
        long peak = 0, drop = 0, downside = 0;
        for (Point point : points) {
            wallet.step(point, offset(arm));
            // Never award a gain on an unsold position. Charge its downside at the
            // latest observed low after tax, including at a window boundary.
            downside = Math.max(0L, wallet.bid - (long) point.low + tax(point.low)) * wallet.held;
            long value = wallet.realized - downside;
            peak = Math.max(peak, value);
            drop = Math.max(drop, peak - value);
        }
        return new Trial(wallet.realized, drop, downside, wallet.count);
    }

    static int winner(Trial[] training) {
        int best = BASE;
        for (int i = 0; i < training.length; i++) {
            if (i == BASE || !training[i].beats(training[BASE])) continue;
            if (best == BASE || training[i].score() > training[best].score()) best = i;
            else if (training[i].score() == training[best].score()) return BASE;
        }
        return best;
    }

    final Pricing profile;
    final int[] picks = new int[FOLDS];
    final long[] scores = new long[3];
    final int[] closes = new int[3];
    final int passed, selected;
    final String reason;

    StrategyEvaluation(Pricing profile, Trial[][] blocks) {
        this.profile = profile;
        int wins = 0;
        boolean consistent = true;
        for (int fold = 0; fold < FOLDS; fold++) {
            // The test block can train the NEXT decision only.
            int pick = winner(blocks[fold]);
            picks[fold] = pick;
            Trial[] test = blocks[fold + 1];
            if (pick != picks[0]) consistent = false;
            if (pick != BASE && test[pick].beats(test[BASE])) wins++;
            for (int arm = 0; arm < 3; arm++) {
                scores[arm] += test[arm].score();
                closes[arm] += test[arm].closed;
            }
        }
        passed = wins;
        selected = consistent && wins == FOLDS ? picks[0] : BASE;
        reason = selected != BASE ? "Validated " + offset(selected) + "% offsets"
                : !consistent ? "Training choices changed"
                : picks[0] == BASE ? "No clear training edge"
                : "Insufficient holdout advantage";
    }

    String describe() {
        return profile + " • " + reason + " • passed " + passed + "/" + FOLDS
                + " • training offsets " + offset(picks[0]) + "/" + offset(picks[1]) + "/" + offset(picks[2])
                + "% • held-out scores (75/100/125%) " + Arrays.toString(scores)
                + " • closed " + Arrays.toString(closes);
    }

    static Trial[][] compare(List<Point> points, Pricing profile) {
        if (points.size() != SAMPLES) throw new IllegalArgumentException("Need 48 consecutive samples");
        Trial[][] trials = new Trial[FOLDS + 1][3];
        for (int block = 0; block <= FOLDS; block++) {
            List<Point> period = points.subList(block * BLOCK, (block + 1) * BLOCK);
            for (int arm = 0; arm < 3; arm++) trials[block][arm] = replay(period, profile, arm);
        }
        return trials;
    }
}
