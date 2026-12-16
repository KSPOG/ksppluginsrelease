package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import com.google.gson.Gson;

import java.util.Properties;
import java.util.UUID;

/** One cumulative snapshot per transition. Estimates never enter settlement. */
final class Trade {
    enum Phase {
        BUY_INTENT,
        BUYING,
        COLLECT_BUY,
        HELD,
        SELL_INTENT,
        SELLING,
        COLLECT_SELL,
        COMPLETE,
        CANCELLED,
        ARCHIVED,
        REVIEW
    }

    static final class Offer {
        int item, slot, quantity, filled;
        long price, value;
        String state;

        Offer(int item, int slot, int quantity, int filled, long price, long value, String state) {
            this.item = item;
            this.slot = slot;
            this.quantity = quantity;
            this.filled = filled;
            this.price = price;
            this.value = value;
            this.state = state;
        }
    }

    private static final Gson JSON = new Gson();
    String id = UUID.randomUUID().toString();
    String name, reason = "", terminal = "";
    Phase phase = Phase.BUY_INTENT;
    long created = System.currentTimeMillis(), updated = created, cost, saleValue, proceeds;
    long coinsBefore, tax = -1, boughtAt, openingCapital;
    int item, requested, buy, sell, slot, purchased, sold;
    boolean partial;
    // Stock from an explicit bank sale has no recorded purchase or known cost basis.
    int bankUnits;
    boolean recovered, membersItem, membershipKnown;
    long buySettledAt, firstSaleAt;
    long submissionCoins;
    ExecutionModel.Forecast buyForecast, sellForecast;
    long estimatedNet, estimatedMinutes, legStarted;
    int buyReprices;
    String priorBuyId, entryProfile;
    boolean orphanRecovered;
    Phase receiptPhase, reviewSide;
    int offerWorld;
    Long bankStockBefore, bankCoinsBefore;
    boolean bankedStock, bankReceipt;
    boolean missingStockQuarantined;
    boolean detachedBatchReceipt; // Disputed batch GP must not be inferred from later balances.
    int receiptWorld;
    long receiptStarted;
    String collectBatch;
    long batchBase, batchCredit;
    // Cash already received during this sale leg via global collection.
    long earlySaleCredit, earlySaleBatchCredit;
    String earlySaleBatch;
    String missingReceiptBatch;
    long missingReceiptCredit;
    int missingReceiptStock;
    int batchSize, batchStock;

    boolean cancelledSaleReview() {
        return phase == Phase.REVIEW && bankUnits == 0 && purchased > 0 && cost > 0
                && outstanding() > 0 && "CANCELLED_SELL".equals(terminal)
                && sold >= soldBefore && saleValue >= valueBefore
                && (receiptPhase == Phase.COLLECT_SELL
                        || "Cancelled sale with returned stock".equals(reason));
    }

    boolean stockReview() {
        return phase == Phase.REVIEW
                && cost > 0
                && outstanding() > 0
                && ("Cancelled sale with returned stock".equals(reason)
                        || "No sale price within loss limit".equals(reason)
                        || "Repricing disabled or exhausted".equals(reason));
    }

    boolean expectsCredit() {
        Phase side = collecting() ? phase : receiptPhase;
        return side == Phase.COLLECT_BUY ? (long) buy * requested > cost : sold > soldBefore;
    }

    boolean awaitingReceipt() {
        if (phase != Phase.REVIEW || receiptStarted <= 0 || receiptWorld <= 0 || !dispatched)
            return false;
        boolean buy = receiptPhase == Phase.COLLECT_BUY;
        if (!buy && receiptPhase != Phase.COLLECT_SELL) return false;
        if (coinsBefore < 0 || coinsBefore > Integer.MAX_VALUE
                || cost > (long) this.buy * purchased || (purchased > 0) != (cost > 0)
                || (buy && (sold != 0 || proceeds != 0 || saleValue != 0))
                || (!buy && (units() == 0 || soldBefore >= units() || proceeds > valueBefore
                        || (soldBefore == 0) != (proceeds == 0)))
                || ("BOUGHT".equals(terminal) && purchased != requested)
                || ("SOLD".equals(terminal) && sold != units())) return false;
        if (!(buy
                ? "BOUGHT".equals(terminal) || "CANCELLED_BUY".equals(terminal)
                : "SOLD".equals(terminal) || "CANCELLED_SELL".equals(terminal))) return false;
        return cancelledSaleReview() || "Collection unconfirmed".equals(reason)
                || "Slot changed during collection".equals(reason)
                || "Ambiguous matching offers".equals(reason)
                || (buy ? "Purchase inventory or refund mismatch" : "Sale inventory or GP mismatch")
                        .equals(reason);
    }

    String diagnostic() {
        if (recoveryHold()) return "Hold & Recover • " + outstanding() + " units • minimum "
                + HoldRecovery.floor(this) + " GP • slot released"
                + (bankedStock ? " • verify withdrawal in Bank stock" : " • inventory");
        if (bankUnits > 0) return bankedStock ? "Bank sale - verify withdrawal of " + bankUnits
                : "Bank sale - proceeds only, purchase cost unknown";
        if (bankedStock) return "Verified bank stock • withdraw " + outstanding() + " then reopen bank";
        if (stockReview()) return "Stock review - require " + outstanding() + " in inventory";
        if (awaitingReceipt()) return "Receipt from " + coinsBefore + " GP — review selected purchase";
        if (phase == Phase.REVIEW && purchased > 0 && OrphanRecovery.MISSING.equals(reason))
            return "Missing offer after fill — review selected purchase";
        if (phase == Phase.REVIEW) return "Review blocks new buys";
        if (collecting()) return "Settling from " + coinsBefore + " GP";
        if (phase == Phase.HELD) return "Sale slot reserved";
        if (abortAt > 0) return "Cancellation pending";
        return "Tracking offer";
    }

    long sessionStarted, elapsedSeconds;
    String settlementSessionId;

    boolean refundedBuy(long inventoryGP, int limit) {
        return refundedBuy(inventoryGP, limit, false);
    }

    boolean refundedBuy(long inventoryGP, int limit, boolean trackedDebit) {
        return phase == Phase.CANCELLED
                && "CANCELLED_BUY".equals(terminal)
                && dispatched
                && abortSent
                && abortAt > 0
                && purchased == 0
                && cost == 0
                && sold == 0
                && proceeds == 0
                && saleValue == 0
                && submissionCoins > 0
                && (trackedDebit || inventoryGP == submissionCoins)
                && inventoryGP - coinsBefore == (long) buy * requested
                && buyReprices < limit;
    }

    boolean canRebid(StandaloneFlipperMarket.Quote quote, int bid, long gp, int limit, long now) {
        return refundedBuy(gp, limit) && matchesRebid(quote, bid, now);
    }

    boolean matchesRebid(StandaloneFlipperMarket.Quote quote, int bid, long now) {
        return quote.id == item
                && !quote.history.weak() && quote.confidence >= 40
                && bid > buy
                && now >= updated
                && now - updated < 30000
                && quote.lowTime > created / 1000
                && (quote.analysis.trend == MarketAnalysis.Trend.FLAT
                        || quote.analysis.trend == MarketAnalysis.Trend.RISING);
    }

    boolean sameCollection(Offer o) {
        if ((!collecting() && !awaitingReceipt())
                || o == null
                || o.item != item
                || o.slot != slot
                || terminal.isEmpty()
                || !terminal.equals(o.state)) return false;
        boolean b = (collecting() ? phase : receiptPhase) == Phase.COLLECT_BUY;
        return o.price == (b ? buy : sell)
                && o.quantity == (b ? requested : units() - soldBefore)
                && o.filled == (b ? purchased : sold - soldBefore)
                && o.value == (b ? cost : saleValue - valueBefore);
    }

    boolean resumable(long now) {
        return !finished()
                && sessionStarted > 0
                && sessionStarted <= created
                && updated <= now
                && updated >= created
                && elapsedSeconds >= 0
                && elapsedSeconds <= (now - sessionStarted) / 1000 + 1;
    }

    long abortAt;
    boolean recoveryRelisted;
    long holdAt; // Zero on legacy rows and ordinary reprices.

    boolean recoveryHold() {
        return holdAt > 0 && abortSent && abortAt == holdAt && bankUnits == 0
                && cost > 0 && outstanding() > 0 && "CANCELLED_SELL".equals(terminal)
                && (phase == Phase.HELD || (phase == Phase.REVIEW && bankedStock));
    }

    boolean dispatched, abortSent;
    int soldBefore, reprices;
    long valueBefore;

    boolean uncertainIntent() {
        return !dispatched && (phase == Phase.BUY_INTENT || phase == Phase.SELL_INTENT);
    }

    boolean parkExhausted(int limit, boolean capacity, int held, boolean matchingOffer) {
        if (!capacity || recoveryHold() || !retrySale() || reprices < limit
                || !abortSent || abortAt <= 0 || bankUnits != 0 || bankedStock
                || receiptPhase != null || cost <= 0 || outstanding() <= 0
                || held != outstanding() || matchingOffer) return false;
        holdAt = abortAt;
        reason = "Verified returned stock parked after repricing limit";
        return true;
    }

    boolean retrySale() {
        return phase == Phase.HELD && "CANCELLED_SELL".equals(terminal);
    }

    boolean permits(int price, int maxLoss) {
        return price > 0 && (bankUnits == 0 || price >= sell)
                && outstanding() > 0
                && (price - StandaloneFlipperStrategy.tax(price)) * outstanding()
                        >= cost - proceeds - Math.max(0, maxLoss);
    }

    int replacement(int high, int maxLoss) {
        if (!retrySale() || high <= 0 || sell <= 1) return 0;
        int target = Math.min(high, sell - 1);
        if (!permits(sell - 1, maxLoss)) return 0;
        int upper = sell - 1;
        while (target < upper) {
            int mid = target + (upper - target) / 2;
            if (permits(mid, maxLoss)) upper = mid;
            else target = mid + 1;
        }
        return target;
    }

    // Only the pre-dispatch branch can supply this checkpoint. Never infer it on restart.
    Trade restoreUnsentSale(Trade held) {
        if (phase != Phase.SELL_INTENT
                || dispatched
                || held.phase != Phase.HELD
                || !id.equals(held.id)
                || held.item != item
                || held.outstanding() != outstanding()
                || held.cost != cost
                || held.proceeds != proceeds)
            throw new IllegalStateException("Invalid unsent sale checkpoint");
        return read(held.snapshot());
    }

    void beginSale(int nextSlot, int price) {
        if (phase != Phase.HELD || outstanding() <= 0 || price <= 0 || (bankUnits > 0 && price < sell))
            throw new IllegalStateException("Invalid sale");
        beginSale(nextSlot, price, false);
    }

    void beginSale(int nextSlot, int price, boolean finalRecoveryListing) {
        if (phase != Phase.HELD || outstanding() <= 0 || price <= 0 || (bankUnits > 0 && price < sell))
            throw new IllegalStateException("Invalid sale");
        if (finalRecoveryListing && (!recoveryHold() || recoveryRelisted || price < sell
                || !HoldRecovery.profitable(this, price)))
            throw new IllegalStateException("Invalid final recovery listing");
        if (recoveryHold()) recoveryRelisted = true;
        if (retrySale() && !finalRecoveryListing) reprices++;
        holdAt = 0;
        slot = nextSlot;
        sell = price;
        soldBefore = sold;
        valueBefore = saleValue;
        earlySaleCredit = 0;
        earlySaleBatchCredit = 0;
        earlySaleBatch = null;
        abortAt = 0;
        abortSent = dispatched = false;
        terminal = "";
        offerWorld = 0;
        receiptPhase = reviewSide = null;
        bankStockBefore = bankCoinsBefore = null;
        bankReceipt = false;
        phase = Phase.SELL_INTENT;
    }

    Trade(int item, String name, int requested, int buy, int sell, int slot) {
        this.item = item;
        this.name = name;
        this.requested = requested;
        this.buy = buy;
        this.sell = sell;
        this.slot = slot;
    }

    long cooldownUntil(int minutes) {
        return (phase == Phase.CANCELLED || (phase == Phase.ARCHIVED && orphanRecovered))
                        && purchased == 0
                ? updated + SessionPolicy.minutes(minutes)
                : 0;
    }

    boolean finished() {
        return phase == Phase.COMPLETE || phase == Phase.CANCELLED || phase == Phase.ARCHIVED;
    }

    boolean archive(
            String selectedId, boolean automatic, boolean offered, int inventory, long bank) {
        if (phase != Phase.REVIEW
                || !id.equals(selectedId)
                || automatic
                || offered
                || inventory != 0
                || bank != 0) return false;
        phase = Phase.ARCHIVED;
        reason = "Manually resolved, excluded from profit. " + reason;
        return true;
    }

    boolean buying() {
        return phase == Phase.BUY_INTENT || phase == Phase.BUYING;
    }

    boolean collecting() {
        return phase == Phase.COLLECT_BUY || phase == Phase.COLLECT_SELL;
    }

    int units() {
        return bankUnits > 0 ? bankUnits : purchased;
    }

    int outstanding() {
        return units() - sold;
    }

    long net() {
        return proceeds - cost;
    }

    long invested() {
        return costOf(outstanding());
    }

    long costOf(int units) {
        return purchased == 0 ? 0 : cost / purchased * units + (cost % purchased) * units / purchased;
    }

    void discardUnsentBuy() {
        if (phase != Phase.BUY_INTENT || purchased != 0 || cost != 0)
            throw new IllegalStateException("Cannot discard an observed order");
        phase = Phase.ARCHIVED;
        reason = "Buy cancelled before dispatch";
    }

    void review(String why) {
        if (phase == Phase.BUYING || phase == Phase.SELLING) reviewSide = phase;
        if (collecting()) receiptPhase = phase;
        phase = Phase.REVIEW;
        reason = why;
    }

    void observe(Offer o) {
        boolean b = buying();
        if (!b && phase != Phase.SELL_INTENT && phase != Phase.SELLING) {
            review("Unexpected offer transition");
            return;
        }
        int count = b ? requested : units() - soldBefore;
        int previous = b ? purchased : sold - soldBefore;
        long value = b ? cost : saleValue - valueBefore;
        boolean cancelled = (b ? "CANCELLED_BUY" : "CANCELLED_SELL").equals(o.state);
        boolean done = (b ? "BOUGHT" : "SOLD").equals(o.state);
        if (o.item != item
                || slot != o.slot
                || o.price != (b ? buy : sell)
                || o.quantity != count
                || o.filled < previous
                || o.filled > count
                || o.value < value
                || (o.filled == previous && o.value != value)
                || (o.filled > previous && o.value <= value)
                || (b && o.value - value > (long) buy * (o.filled - previous))
                || (!b
                        && o.value - value
                                < (sell - StandaloneFlipperStrategy.tax(sell))
                                        * (o.filled - previous))
                || (done && o.filled != count)
                || !(done || cancelled || (b ? "BUYING" : "SELLING").equals(o.state))) {
            review("Offer identity or cumulative fill mismatch");
            return;
        }
        if (b) {
            purchased = o.filled;
            cost = o.value;
            if (purchased > 0 && boughtAt == 0) boughtAt = System.currentTimeMillis();
        } else {
            sold = soldBefore + o.filled;
            saleValue = Math.addExact(valueBefore, o.value);
        }
        phase = b ? Phase.BUYING : Phase.SELLING;
        if (done || cancelled) {
            terminal = o.state;
            partial |= cancelled;
        }
    }

    void beginCollection(long coins) {
        if (terminal.isEmpty() || (phase != Phase.BUYING && phase != Phase.SELLING)) {
            review("No terminal evidence");
            return;
        }
        coinsBefore = coins;
        phase = buying() ? Phase.COLLECT_BUY : Phase.COLLECT_SELL;
    }

    void settle(int held, long coins) {
        settle(held, coins, 0);
    }

    void settle(int held, long coins, int retryLimit) {
        if (phase == Phase.COLLECT_BUY) {
            if (held != purchased || coins - coinsBefore != (long) buy * requested - cost) {
                review("Purchase inventory or refund mismatch");
                return;
            }
            phase = purchased == 0 ? Phase.CANCELLED : Phase.HELD;
        } else if (phase == Phase.COLLECT_SELL) {
            long newlyReceived = coins - coinsBefore;
            long received = newlyReceived + earlySaleCredit;
            long gross = saleValue - valueBefore;
            int units = sold - soldBefore;
            long maxFee = Math.min(5_000_000L * units, gross / 50);
            if (held != outstanding()
                    || newlyReceived < 0 || earlySaleCredit < 0
                    || received < gross - maxFee
                    || received < (sell - StandaloneFlipperStrategy.tax(sell)) * units
                    || received > gross
                    || (units > 0 && received <= 0)) {
                review("Sale inventory or GP mismatch");
                return;
            }
            proceeds = Math.addExact(proceeds, received);
            earlySaleCredit = 0;
        earlySaleBatchCredit = 0;
            earlySaleBatch = null;
            if (units > 0)
                tax = received < gross && (soldBefore == 0 || tax >= 0) ? saleValue - proceeds : -1;
            if (bankUnits > 0 && "CANCELLED_SELL".equals(terminal)) {
                phase = Phase.ARCHIVED;
                reason = "Cancelled bank sale - " + held + " returned, cost unknown";
                return;
            }
            if (outstanding() > 0) {
                if ("CANCELLED_SELL".equals(terminal)
                        && abortSent && abortAt > 0
                        && (reprices < retryLimit || (holdAt > 0 && holdAt == abortAt)
                                || sold == soldBefore)) {
                    phase = Phase.HELD;
                    receiptPhase = null;
                    reason = "Verified cancelled sale stock; relisting requires fresh evidence";
                } else review("Cancelled sale with returned stock");
                return;
            }
            if (bankUnits > 0 && sold == bankUnits && proceeds > 0 && "SOLD".equals(terminal)) {
                phase = Phase.ARCHIVED;
                reason = "Bank sale collected - cost unknown";
                return;
            }
            // A cancelled buy can leave a smaller, fully verified position.
            if (purchased <= 0 || cost <= 0 || proceeds <= 0 || !"SOLD".equals(terminal)) {
                review("Missing final sale evidence");
                return;
            }
            partial = purchased < requested;
            phase = Phase.COMPLETE;
        } else {
            review("Collection was never requested");
        }
    }

    Properties snapshot() {
        Properties p = new Properties();
        p.setProperty("transactionId", id);
        p.setProperty("state", phase.name());
        p.setProperty("itemId", Integer.toString(item));
        p.setProperty("trade", JSON.toJson(this));
        return p;
    }

    static Trade read(Properties p) {
        Trade t = JSON.fromJson(p.getProperty("trade"), Trade.class);
        if (t == null
                || !t.id.equals(p.getProperty("transactionId"))
                || !t.phase.name().equals(p.getProperty("state"))
                || !Integer.toString(t.item).equals(p.getProperty("itemId"))
                || t.item <= 0
                || t.slot < 0
                || t.slot >= 8
                || t.name == null
                || t.name.isBlank()
                || t.bankUnits < 0
                || (t.bankUnits == 0 ? t.buy <= 0
                        : t.buy != 0 || t.purchased != 0 || t.cost != 0 || t.bankUnits != t.requested
                                || t.buying() || t.phase == Phase.COLLECT_BUY
                                || t.phase == Phase.COMPLETE || t.receiptPhase == Phase.COLLECT_BUY)
                || t.sell <= 0
                || t.requested <= 0
                || t.purchased < 0
                || t.purchased > t.requested
                || t.sold < 0
                || t.sold > t.units()
                || t.soldBefore < 0
                || t.soldBefore > t.sold
                || t.valueBefore < 0
                || t.valueBefore > t.saleValue
                || t.buyReprices < 0
                || t.buyReprices > 10
                || t.holdAt < 0 || (t.holdAt > 0 && t.holdAt != t.abortAt)
                || t.reprices < 0
                || t.reprices > 10
                || t.cost < 0
                || t.missingReceiptCredit < 0 || t.missingReceiptStock < 0
                || t.earlySaleBatchCredit < 0 || t.earlySaleBatchCredit > t.earlySaleCredit
                || t.earlySaleCredit < 0 || t.earlySaleCredit > t.saleValue - t.valueBefore
                || t.proceeds < 0
                || t.saleValue < 0
                || (t.phase == Phase.COMPLETE
                        && (t.sold != t.purchased
                                || t.purchased == 0
                                || t.cost == 0
                                || t.proceeds == 0
                                || t.proceeds > t.saleValue
                                || t.cost > (long) t.purchased * t.buy
                                || (t.purchased < t.requested
                                        && (!t.partial || !"SOLD".equals(t.terminal))))))
            throw new IllegalArgumentException("Invalid trade");
        UUID.fromString(t.id);
        return t;
    }
}
