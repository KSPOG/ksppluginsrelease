package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperMarket.Quote;

/** One first rejection per quote per pass. The second pass never downloads data. */
final class ScanAudit {
    enum Reason {
        MANAGED, INVENTORY, OCCUPIED, MEMBERS, EXCLUDED, ITEM_RISK, FLOW, DEVIATION,
        STALE_LOW, STALE_HIGH, CRASH, BUY_LIMIT, PERFORMANCE, REBID, COOLDOWN,
        MARGIN, CASH, ALLOCATION, CONCENTRATION, MIN_NET, ROI
    }

    private static final int LIMIT = 64;
    private static final Comparator<Quote> ORDER = Comparator.comparing((Quote q) -> !q.members)
            .thenComparing(Comparator.comparingInt((Quote q) -> q.analysis.liquidity).reversed())
            .thenComparingInt(q -> q.id);
    private final PriorityQueue<Quote> retry = new PriorityQueue<>(ORDER.reversed());
    private final int[][] counts = new int[2][Reason.values().length];
    private final int[][] examples = new int[2][Reason.values().length];
    private final int[] checked = new int[2];
    private int pass;
    int capped;

    void visit() { checked[pass]++; }

    void reject(Reason reason, Quote q) {
        int i = reason.ordinal();
        if (counts[pass][i]++ == 0) examples[pass][i] = q.id;
    }

    void consider(Quote q) {
        retry.add(q);
        if (retry.size() > LIMIT) retry.remove();
    }

    List<Quote> secondary() {
        if (pass != 0 || retry.isEmpty()) return List.of();
        pass = 1;
        List<Quote> quotes = new ArrayList<>(retry);
        quotes.sort(ORDER);
        return quotes;
    }


    int scanned() { return checked[0]; }

    List<String> details() {
        List<String> rows = new ArrayList<>();
        for (int p = 0; p <= pass; p++) {
            int rejected = Arrays.stream(counts[p]).sum();
            String label = p == 0 ? "Primary" : "Secondary";
            rows.add(label + " checked=" + checked[p] + " rejected=" + rejected
                    + " eligible=" + (checked[p] - rejected));
            for (Reason reason : Reason.values()) {
                int i = reason.ordinal();
                if (counts[p][i] > 0) rows.add(label + " " + reason + "=" + counts[p][i]
                        + " (example #" + examples[p][i] + ")");
            }
        }
        if (capped > 0) rows.add("Concentration reduced quantity=" + capped);
        return List.copyOf(rows);
    }
}
