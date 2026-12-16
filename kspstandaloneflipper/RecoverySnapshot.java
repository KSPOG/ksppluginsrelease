package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.IntFunction;

/** Read-only valuation of parked recovery positions. Estimates never enter settlement. */
final class RecoverySnapshot {
    static final RecoverySnapshot UNAVAILABLE = new RecoverySnapshot(false, List.of(), 0, null, null);
    final boolean verified;
    final List<Position> positions;
    final long cost, valuedCost, oldestAgeSeconds;
    final int valuedPositions;
    final Long estimatedNetValue, unrealized;

    private RecoverySnapshot(boolean verified, List<Position> positions, long cost,
            Long estimatedNetValue, Long unrealized) {
        this.verified = verified;
        this.positions = List.copyOf(positions);
        this.cost = cost;
        this.estimatedNetValue = estimatedNetValue;
        this.unrealized = unrealized;
        long coveredCost = 0, oldest = 0;
        int covered = 0;
        for (Position position : this.positions) {
            oldest = Math.max(oldest, position.ageSeconds);
            if (position.estimatedNetValue != null) {
                covered++;
                coveredCost = Math.addExact(coveredCost, position.cost);
            }
        }
        valuedPositions = verified ? covered : -1;
        valuedCost = verified ? coveredCost : -1;
        oldestAgeSeconds = verified ? oldest : -1;
    }

    static String gp(Long amount) {
        return amount == null ? PresentationSnapshot.UNAVAILABLE : String.format(Locale.US, "%,d GP", amount);
    }

    static String duration(long seconds) {
        return seconds < 0 ? PresentationSnapshot.UNAVAILABLE : String.format(Locale.ROOT,
                "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60);
    }

    String coverage() {
        return verified ? valuedPositions + " / " + positions.size() : PresentationSnapshot.UNAVAILABLE;
    }

    static final class Position {
        final String name, transactionId, recordedLocation, status, reason, valuationStatus;
        final int item, quantity, target, purchased, sold;
        final long cost, originalCost, collectedProceeds, ageSeconds, quoteAgeSeconds;
        final Double averageAcquisitionPrice;
        final Long estimatedNetValue, unrealized;

        Position(Trade trade, StandaloneFlipperMarket.Quote quote, long now, int maxAge) {
            name = trade.name;
            transactionId = trade.id;
            item = trade.item;
            quantity = trade.outstanding();
            purchased = trade.purchased;
            sold = trade.sold;
            originalCost = trade.cost;
            averageAcquisitionPrice = purchased > 0 && originalCost > 0 ? (double) originalCost / purchased : null;
            recordedLocation = trade.bankedStock ? "Bank (recorded)" : "Inventory (recorded)";
            status = trade.phase.name();
            reason = trade.reason == null ? "" : trade.reason;
            target = HoldRecovery.floor(trade);
            cost = trade.invested();
            collectedProceeds = trade.proceeds;
            ageSeconds = Math.max(0, now - trade.holdAt) / 1000;
            long nowSeconds = now / 1000;
            boolean timestampsValid = quote != null && quote.id == item && quote.lowTime > 0
                    && quote.highTime > 0 && quote.lowTime <= nowSeconds && quote.highTime <= nowSeconds;
            quoteAgeSeconds = timestampsValid ? nowSeconds - Math.min(quote.lowTime, quote.highTime) : -1;
            if (quote == null) valuationStatus = "No usable quote";
            else if (quote.id != item) valuationStatus = "Item mismatch";
            else if (quote.low <= 0 || quote.high < quote.low) valuationStatus = "Invalid price";
            else if (quote.analysis == null || quote.analysis.fiveMinuteOnly) valuationStatus = "Insufficient market coverage";
            else if (!timestampsValid) valuationStatus = "Invalid quote timestamp";
            else if (!StandaloneFlipperStrategy.fresh(quote.lowTime, nowSeconds, maxAge)
                    || !StandaloneFlipperStrategy.fresh(quote.highTime, nowSeconds, maxAge)) valuationStatus = "Stale quote";
            else valuationStatus = "Fresh";
            // Value against the recent low-side price, not an optimistic sale target.
            estimatedNetValue = "Fresh".equals(valuationStatus)
                    ? (quote.low - StandaloneFlipperStrategy.tax(quote.low)) * quantity : null;
            unrealized = estimatedNetValue == null ? null : estimatedNetValue - cost;
        }
    }

    static RecoverySnapshot capture(SlotBook book, IntFunction<StandaloneFlipperMarket.Quote> quotes,
            long now, int maxAge) {
        List<Position> positions = new ArrayList<>();
        long value = 0;
        boolean complete = true;
        for (Trade trade : book.open) {
            // Unresolved ownership/receipt reviews are not confirmed parked
            // positions. They remain visible in Transactions and exposure.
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
