package net.runelite.client.plugins.microbot.kspbankseller;

import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.runelite.api.GrandExchangeOfferState;

/** Pure, fail-closed eligibility, sizing and offer ownership rules. */
final class SalePolicy {
    static final class Stock {
        final int id, rawId, count;
        final String name;
        final boolean tradeable, geTradeable, normal, members, stackable, noted;
        Stock(int id, int rawId, int count, String name, boolean tradeable, boolean geTradeable,
              boolean normal, boolean members, boolean stackable, boolean noted) {
            this.id = id; this.rawId = rawId; this.count = count; this.name = name;
            this.tradeable = tradeable; this.geTradeable = geTradeable; this.normal = normal;
            this.members = members; this.stackable = stackable; this.noted = noted;
        }
    }

    static final class Offer {
        final int id, quantity, sold;
        final long price, spent;
        final GrandExchangeOfferState state;
        Offer(int id, int quantity, int sold, long price, long spent, GrandExchangeOfferState state) {
            this.id = id; this.quantity = quantity; this.sold = sold; this.price = price;
            this.spent = spent; this.state = state;
        }
        boolean empty() { return state == GrandExchangeOfferState.EMPTY; }
        boolean terminal() { return state == GrandExchangeOfferState.SOLD || state == GrandExchangeOfferState.CANCELLED_SELL; }
        boolean collectableTerminal() {
            return terminal() || state == GrandExchangeOfferState.BOUGHT || state == GrandExchangeOfferState.CANCELLED_BUY;
        }
        boolean owns(SaleJournal.Entry e) {
            return e != null && id == e.id && quantity == e.quantity && price == e.price
                    && (state == GrandExchangeOfferState.SELLING || terminal())
                    && sold >= 0 && sold <= quantity && spent >= 0
                    && spent <= (long) sold * Integer.MAX_VALUE;
        }
    }

    static final class Plan {
        final Stock stock;
        final int quantity;
        final long price;
        Plan(Stock stock, int quantity, long price) { this.stock = stock; this.quantity = quantity; this.price = price; }
        long value() { return quantity * price; }
    }

    static Set<String> exclusions(String text) {
        Set<String> result = new HashSet<>();
        if (text != null) for (String token : text.split(",")) {
            String normalized = token.trim().toLowerCase(Locale.ROOT);
            if (!normalized.isEmpty()) result.add(normalized);
        }
        return result;
    }

    static boolean eligible(Stock s, boolean membersWorld, Set<String> exclusions) {
        return s != null && s.id > 0 && s.rawId > 0 && s.id != 995 && s.id != 13204
                && s.count > 0 && s.tradeable && s.geTradeable && s.normal
                && (s.noted ? s.rawId != s.id : s.stackable && s.rawId == s.id)
                && (!s.members || membersWorld) && s.name != null && !s.name.trim().isEmpty()
                && !"null".equalsIgnoreCase(s.name)
                && !exclusions.contains(Integer.toString(s.id))
                && !exclusions.contains(Integer.toString(s.rawId))
                && !exclusions.contains(s.name.trim().toLowerCase(Locale.ROOT));
    }

    static long price(CopilotMarketProtocol.Snapshot snapshot, int id, long now, int maxAge, boolean quick, int min) {
        if (snapshot == null || !snapshot.fresh(now)) return 0;
        PriceQuote q = PriceQuote.from(snapshot.prices.get(id), now, maxAge, quick);
        return q != null && q.sell >= Math.max(1, min) && q.sell <= Integer.MAX_VALUE ? q.sell : 0;
    }

    static Plan plan(Stock s, boolean members, Set<String> excluded, Set<Integer> occupied,
                     Map<Integer, Integer> inventory, int free, int keep, int max, long price) {
        if (!eligible(s, members, excluded) || (occupied.contains(s.id) || occupied.contains(s.rawId)) || price <= 0
                || price > Integer.MAX_VALUE || inventory.containsKey(s.id)
                || inventory.containsKey(s.rawId) || free <= 0) return null;
        // Withdraw-All cannot honor a partial reserve or split an oversized stack.
        // Leave the entire item in the bank rather than silently bypassing safeguards.
        if (keep > 0 || s.count > Math.max(1, max) || (long) s.count * price > Integer.MAX_VALUE) return null;
        return new Plan(s, s.count, price);
    }
}
