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
    long coinsBefore, tax = -1, boughtAt;
    int item, requested, buy, sell, slot, purchased, sold;
    boolean partial;
    long abortAt;

    Trade(int item, String name, int requested, int buy, int sell, int slot) {
        this.item = item;
        this.name = name;
        this.requested = requested;
        this.buy = buy;
        this.sell = sell;
        this.slot = slot;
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

    int outstanding() {
        return purchased - sold;
    }

    long net() {
        return proceeds - cost;
    }

    long invested() {
        return purchased == 0
                ? 0
                : cost / purchased * outstanding() + (cost % purchased) * outstanding() / purchased;
    }

    void discardUnsentBuy() {
        if (phase != Phase.BUY_INTENT || purchased != 0 || cost != 0)
            throw new IllegalStateException("Cannot discard an observed order");
        phase = Phase.ARCHIVED;
        reason = "Buy cancelled before dispatch";
    }

    void review(String why) {
        phase = Phase.REVIEW;
        reason = why;
    }

    void observe(Offer o) {
        boolean b = buying();
        if (!b && phase != Phase.SELL_INTENT && phase != Phase.SELLING) {
            review("Unexpected offer transition");
            return;
        }
        int count = b ? requested : purchased;
        int previous = b ? purchased : sold;
        long value = b ? cost : saleValue;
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
                || (b && o.value > (long) buy * o.filled)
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
            sold = o.filled;
            saleValue = o.value;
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
        if (phase == Phase.COLLECT_BUY) {
            if (held != purchased || coins - coinsBefore != (long) buy * requested - cost) {
                review("Purchase inventory or refund mismatch");
                return;
            }
            phase = purchased == 0 ? Phase.CANCELLED : Phase.HELD;
        } else if (phase == Phase.COLLECT_SELL) {
            long received = coins - coinsBefore;
            long maxFee = Math.min(5_000_000L * sold, saleValue / 50);
            if (held != outstanding()
                    || received < saleValue - maxFee
                    || received > saleValue
                    || (sold > 0 && received <= 0)) {
                review("Sale inventory or GP mismatch");
                return;
            }
            proceeds = received;
            if (received < saleValue) tax = saleValue - received;
            phase = partial ? Phase.CANCELLED : Phase.COMPLETE;
            if (outstanding() > 0) review("Cancelled sale with returned stock");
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
                || t.buy <= 0
                || t.sell <= 0
                || t.requested <= 0
                || t.purchased < 0
                || t.purchased > t.requested
                || t.sold < 0
                || t.sold > t.purchased
                || t.cost < 0
                || t.proceeds < 0
                || t.saleValue < 0
                || (t.phase == Phase.COMPLETE
                        && (t.partial || t.sold != t.requested || t.cost == 0 || t.proceeds == 0)))
            throw new IllegalArgumentException("Invalid trade");
        UUID.fromString(t.id);
        return t;
    }
}
