package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.*;

/** One observation per reconciled bid, not per journal row or unit. */
final class FillEvidence {
    int bids, any, full;
    private final PriorityQueue<Trade> recent = new PriorityQueue<>(
            Comparator.comparingLong((Trade t) -> t.boughtAt).thenComparing(t -> t.id));

    void add(Trade t) {
        if (t.bankUnits != 0 || !t.dispatched || t.requested <= 0 || t.created <= 0) return;
        if (t.phase == Trade.Phase.CANCELLED && "CANCELLED_BUY".equals(t.terminal)
                && t.cost == 0 && t.purchased == 0) {
            bids++;
            return;
        }
        if (t.purchased <= 0 || t.cost <= 0 || t.phase == Trade.Phase.REVIEW
                || t.phase == Trade.Phase.ARCHIVED || t.phase == Trade.Phase.CANCELLED
                || (t.phase != Trade.Phase.COMPLETE && t.buySettledAt <= t.created)) return;
        bids++;
        any++;
        if (t.purchased == t.requested) full++;
        if (!t.recovered && t.boughtAt >= t.created && t.boughtAt <= t.buySettledAt
                && t.buySettledAt <= t.updated) {
            recent.add(t);
            if (recent.size() > 128) recent.remove();
        }
    }

    String describe() {
        String sample = "Reconciled bids " + bids + "   any fill " + any + "   full " + full;
        if (bids < 5) return sample + "   insufficient evidence";
        double p = any / (double) bids, z = 1.96, z2 = z*z;
        double center = (p + z2 / (2*bids)) / (1 + z2/bids);
        double radius = z * Math.sqrt((p*(1-p) + z2/(4*bids))/bids) / (1 + z2/bids);
        List<Long> seconds = new ArrayList<>(recent.size());
        for (Trade t : recent) seconds.add((t.boughtAt - t.created + 999) / 1000);
        Collections.sort(seconds);
        return sample + String.format(Locale.ROOT,
                "   observed %.1f%% (95%% Wilson %.1f–%.1f%%)   full %.1f%%",
                100*p, 100*(center-radius), 100*(center+radius), 100.0*full/bids)
                + (seconds.size() < 3 ? "   first fill timing unavailable"
                : "   first fill median " + ((seconds.get((seconds.size()-1)/2) + seconds.get(seconds.size()/2)) / 2.0)
                        + " s / p90 " + seconds.get((9*seconds.size()-1)/10) + " s (n=" + seconds.size() + ")");
    }
}
