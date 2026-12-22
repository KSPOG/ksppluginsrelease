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
    static final int MAX_MODIFICATIONS = 5;
    int price, abortAttempts, modifyAttempts, modifyFailures, pendingPrice, lastFilled;
    long pendingAt, lastSpent;
    Snapshot beforeModify;
    boolean modificationConfirmIssued;
    final Set<GrandExchangeSlots> emptyBefore = EnumSet.noneOf(GrandExchangeSlots.class);
    GrandExchangeSlots slot;
    long submittedAt, lastAbortAt;
    boolean collectionStarted;
    Snapshot terminal;

    EnchantGeOrder(boolean buy, int id, int quantity, int price, EnchantRecipe saleRecipe) {
        this.buy=buy; this.id=id; this.quantity=quantity; this.price=price; this.saleRecipe=saleRecipe;
    }

    boolean matches(Snapshot s) {
        return matchesPrice(s, price);
    }

    boolean matchesPrice(Snapshot s, int expectedPrice) {
        if (s==null || s.id!=id || s.quantity!=quantity || s.price!=expectedPrice) return false;
        return buy ? s.state==GrandExchangeOfferState.BUYING || s.state==GrandExchangeOfferState.BOUGHT
            || s.state==GrandExchangeOfferState.CANCELLED_BUY
            : s.state==GrandExchangeOfferState.SELLING || s.state==GrandExchangeOfferState.SOLD
            || s.state==GrandExchangeOfferState.CANCELLED_SELL;
    }

    /** Always move toward faster execution, by up to 2 percentage points per attempt. */
    int candidatePrice(int livePrice) {
        if (livePrice<=0 || modifyAttempts>=MAX_MODIFICATIONS) return -1;
        double adjustment=(modifyAttempts+1)*0.02;
        long proposed=buy ? (long)Math.ceil(livePrice*(1+adjustment)) : (long)Math.floor(livePrice*(1-adjustment));
        proposed=Math.max(1,Math.min(Integer.MAX_VALUE,proposed));
        return (buy ? proposed>price : proposed<price) ? (int)proposed : -1;
    }

    /** Reserve cash for all remaining orders; a modification cannot exceed the plan. */
    int buyPriceCeiling(Iterable<EnchantGeOrder> remaining, long budget, long cash) {
        if (!buy || quantity<=0) return -1;
        long other=0;
        for (EnchantGeOrder item:remaining)
            if (item!=this) other+=(long)item.quantity*item.price;
        long budgetCeiling=Math.max(0,budget-other)/quantity;
        // Already committed funds stay in the offer. Require enough coins for the full incremental cost.
        long cashCeiling=price+Math.max(0,cash)/quantity;
        return (int)Math.min(Integer.MAX_VALUE,Math.min(budgetCeiling,cashCeiling));
    }

    void beginModification(int nextPrice, Snapshot before, long now) {
        pendingPrice=nextPrice; beforeModify=before; pendingAt=now;
        modificationConfirmIssued=false;
    }

    /** The edit UI may mark the original offer cancelled while preserving its identity. */
    boolean matchesEditingSnapshot(Snapshot observed) {
        return beforeModify!=null && matches(observed)
            && observed.filled==beforeModify.filled && observed.spent==beforeModify.spent
            && (active(observed) || observed.state==(buy ? GrandExchangeOfferState.CANCELLED_BUY
                : GrandExchangeOfferState.CANCELLED_SELL));
    }

    boolean confirmsModification(Snapshot observed) {
        return modificationConfirmIssued && pendingPrice>0 && beforeModify!=null && matchesPrice(observed,pendingPrice)
            && observed.filled>=beforeModify.filled && observed.spent>=beforeModify.spent;
    }

    void clearModification() { pendingPrice=0; pendingAt=0; beforeModify=null; modificationConfirmIssued=false; }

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
