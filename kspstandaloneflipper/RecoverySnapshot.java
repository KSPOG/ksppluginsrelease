package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;

/** Read-only valuation of parked recovery positions. Estimates never enter settlement. */
final class RecoverySnapshot {
    static final RecoverySnapshot UNAVAILABLE = new RecoverySnapshot(false, List.of(), 0, null, null);
    final boolean verified;
    final List<Position> positions;
    final long cost;
    final Long estimatedNetValue, unrealized;

    private RecoverySnapshot(boolean verified, List<Position> positions, long cost,
            Long estimatedNetValue, Long unrealized) {
        this.verified = verified;
        this.positions = List.copyOf(positions);
        this.cost = cost;
        this.estimatedNetValue = estimatedNetValue;
        this.unrealized = unrealized;
    }

    static final class Position {
        final String name, recordedLocation;
        final int item, quantity, target;
        final long cost, collectedProceeds, ageSeconds;
        final Long estimatedNetValue, unrealized;

        Position(Trade trade, StandaloneFlipperMarket.Quote quote, long now, int maxAge) {
            name = trade.name;
            item = trade.item;
            quantity = trade.outstanding();
            recordedLocation = trade.bankedStock ? "Bank (recorded)" : "Inventory (recorded)";
            target = HoldRecovery.floor(trade);
            cost = trade.invested();
            collectedProceeds = trade.proceeds;
            ageSeconds = Math.max(0, now - trade.holdAt) / 1000;
            // Value against the recent low-side price, not an optimistic sale target.
            boolean fresh = quote != null && quote.id == item && quote.low > 0
                    && quote.high >= quote.low && !quote.analysis.fiveMinuteOnly
                    && StandaloneFlipperStrategy.fresh(quote.lowTime, now / 1000, maxAge)
                    && StandaloneFlipperStrategy.fresh(quote.highTime, now / 1000, maxAge);
            estimatedNetValue = fresh ? (quote.low - StandaloneFlipperStrategy.tax(quote.low)) * quantity : null;
            unrealized = estimatedNetValue == null ? null : estimatedNetValue - cost;
        }
    }

    static RecoverySnapshot capture(SlotBook book, IntFunction<StandaloneFlipperMarket.Quote> quotes,
            long now, int maxAge) {
        List<Position> positions = new ArrayList<>();
        long value = 0;
        boolean complete = true;
        for (Trade trade : book.open) {
            if (!trade.recoveryHold()) continue;
            Position position = new Position(trade, quotes.apply(trade.item), now, maxAge);
            positions.add(position);
            if (position.estimatedNetValue == null) complete = false;
            else value = Math.addExact(value, position.estimatedNetValue);
        }
        return new RecoverySnapshot(true, positions, book.heldCost,
                complete ? value : null, complete ? Math.subtractExact(value, book.heldCost) : null);
    }
}
