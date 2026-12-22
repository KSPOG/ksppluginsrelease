package net.runelite.client.plugins.microbot.kspsmartenchant;

import net.runelite.api.GrandExchangeOffer;
import net.runelite.api.GrandExchangeOfferState;
import net.runelite.client.plugins.microbot.util.grandexchange.GrandExchangeSlots;

import java.util.EnumSet;
import java.util.Set;

/** A single offer can only be claimed in a slot that was empty before submission. */
final class EnchantGeOrder {
    final boolean buy;
    final int id, quantity;
    final EnchantRecipe saleRecipe;
    int price, abortAttempts;
    final Set<GrandExchangeSlots> emptyBefore = EnumSet.noneOf(GrandExchangeSlots.class);
    GrandExchangeSlots slot;
    long submittedAt, lastAbortAt;
    boolean collectionStarted;
    Snapshot terminal;

    EnchantGeOrder(boolean buy, int id, int quantity, int price, EnchantRecipe saleRecipe) {
        this.buy=buy; this.id=id; this.quantity=quantity; this.price=price; this.saleRecipe=saleRecipe;
    }

    boolean matches(Snapshot s) {
        if (s==null || s.id!=id || s.quantity!=quantity || s.price!=price) return false;
        return buy ? s.state==GrandExchangeOfferState.BUYING || s.state==GrandExchangeOfferState.BOUGHT
            || s.state==GrandExchangeOfferState.CANCELLED_BUY
            : s.state==GrandExchangeOfferState.SELLING || s.state==GrandExchangeOfferState.SOLD
            || s.state==GrandExchangeOfferState.CANCELLED_SELL;
    }

    boolean active(Snapshot s) {
        return buy ? s.state==GrandExchangeOfferState.BUYING : s.state==GrandExchangeOfferState.SELLING;
    }

    static final class Snapshot {
        final int id,quantity,filled;
        final long price,spent;
        final GrandExchangeOfferState state;
        Snapshot(GrandExchangeOffer offer) {
            id=offer==null?0:offer.getItemId();
            quantity=offer==null?0:offer.getTotalQuantity();
            filled=offer==null?0:offer.getQuantitySold();
            price=offer==null?0:offer.getPrice();
            spent=offer==null?0:offer.getSpent();
            state=offer==null?GrandExchangeOfferState.EMPTY:offer.getState();
        }
        boolean empty() { return state==GrandExchangeOfferState.EMPTY; }
    }
}
