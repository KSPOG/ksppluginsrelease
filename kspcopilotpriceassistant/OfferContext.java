package net.runelite.client.plugins.microbot.kspcopilotpriceassistant;

import java.util.Objects;

/** Immutable authorization context captured from the actual offer screen. */
final class OfferContext {
    final int world, slot, rawId, itemId;
    final boolean sell, membersWorld, membersItem, pricePrompt;
    final String name;

    OfferContext(int world, int slot, int rawId, int itemId, boolean sell,
                 boolean membersWorld, boolean membersItem, boolean pricePrompt, String name) {
        this.world = world;
        this.slot = slot;
        this.rawId = rawId;
        this.itemId = itemId;
        this.sell = sell;
        this.membersWorld = membersWorld;
        this.membersItem = membersItem;
        this.pricePrompt = pricePrompt;
        this.name = name;
    }

    boolean eligible() { return itemId > 0 && (!membersItem || membersWorld); }

    boolean sameOffer(OfferContext other) {
        return other != null && world == other.world && slot == other.slot && rawId == other.rawId
                && itemId == other.itemId && sell == other.sell && membersWorld == other.membersWorld
                && membersItem == other.membersItem && Objects.equals(name, other.name);
    }

    boolean canFill(OfferContext live) {
        return eligible() && pricePrompt && sameOffer(live) && live.pricePrompt && live.eligible();
    }
}
