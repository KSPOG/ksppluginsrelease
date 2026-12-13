package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperMarket.Quote;

/** Scenario losses are hypothetical. Never update cost basis or realized profit. */
final class CapitalRisk {
    final RiskModel model;
    final long moderate, severe, allowance, remaining;
    final int ceiling;
    final long remainingHundredths;

    CapitalRisk(RiskModel model, SlotBook book, int total, int profile) {
        this.model = model;
        long mild = 0, shock = 0;
        for (Trade t : book.open) {
            long cost = Math.max(SlotBook.exposure(t), t.invested());
            int extra = penalty(model.percent(t.item));
            mild += cost * (10 + extra);
            shock += cost * (20 + extra);
        }
        // Preserve fractional GP through portfolio aggregation. Round only for display and final bids.
        long limit = total * (profile == 0 ? 14L : profile == 1 ? 18L : 20L);
        moderate = (mild + 99) / 100;
        severe = (shock + 99) / 100;
        allowance = limit / 100;
        remainingHundredths = Math.max(0, limit - shock);
        remaining = remainingHundredths / 100;
        ceiling = (int) Math.min(Integer.MAX_VALUE, book.riskExposure + remainingHundredths / 20);
    }

    private static int penalty(int percent) {
        return (100 - percent) / 5;
    }

    int shockRate(int item) {
        return 20 + penalty(model.percent(item));
    }

    int allocation(Quote quote, int normal) {
        int percent = model.percent(quote.id);
        return (int) Math.min(normal * (long) percent / 100, remainingHundredths / (20 + penalty(percent)));
    }

    String report(AdaptivePolicy p, SlotBook book) {
        RiskModel observed = p.observedRisk;
        StringBuilder s = new StringBuilder("Market risk • ")
                .append(p.intelligence.risk && p.capitalAuto ? "active" : "monitor only")
                .append(" • ").append(observed.status).append('\n');
        s.append("Observed ceiling ").append(observed.market.percent).append("% • recovery ")
                .append(observed.market.clean).append("/3 • ").append(observed.items.size()).append(" tracked\n");
        s.append(p.capitalAuto ? "Automatic capital" : "Manual capital • scenarios only")
                .append(" • budget ").append(p.budget).append(" GP • free ").append(p.cash).append(" GP\n")
                .append("Exposure ").append(book.riskExposure).append(" GP including ")
                .append(book.unresolved).append(" GP under review\n")
                .append("Estimated losses • 10% shock ").append(moderate)
                .append(" GP • 20% shock ").append(severe).append(" GP (including risk premiums)\n")
                .append("Severe loss allowance ").append(allowance).append(" GP • remaining ")
                .append(remaining).append(" GP\n\n");
        for (Trade t : book.open)
            s.append(t.name).append(" #").append(t.item).append(" • ")
                    .append(Math.max(SlotBook.exposure(t), t.invested())).append(" GP exposed • ")
                    .append(model.percent(t.item)).append("% item ceiling\n");
        s.append("\n").append(observed.details);
        s.append("\nRestricted items • ID / ceiling / clean samples / reason\n");
        observed.items.entrySet().stream().filter(e -> e.getValue().gate.percent < 100)
                .sorted(Comparator.<Map.Entry<Integer, RiskModel.Item>>comparingInt(e -> e.getValue().gate.percent)
                        .thenComparingInt(Map.Entry::getKey))
                .limit(100).forEach(e -> s.append('#').append(e.getKey()).append("   ")
                        .append(e.getValue().gate.percent).append("%   ")
                        .append(e.getValue().gate.clean).append("/3   ").append(e.getValue().reason).append('\n'));
        return s.toString();
    }
}
