package net.runelite.client.plugins.microbot.kspcopilotpriceassistant;

public final class PriceAssistantTest {
    private static int cases;
    private static void check(boolean value, String message) {
        cases++;
        if (!value) throw new AssertionError(message);
    }

    private static OfferContext offer(int world, int slot, int rawId, int id, boolean sell,
                                      boolean membersWorld, boolean membersItem, boolean prompt) {
        return new OfferContext(world, slot, rawId, id, sell, membersWorld, membersItem, prompt, "Test item");
    }

    public static void main(String[] args) {
        long now = 1_800_000_000L;
        var source = new CopilotMarketProtocol.Price(100, 150, now - 60, now - 10);
        PriceQuote passive = PriceQuote.from(source, now, 30, false);
        check(passive != null && passive.buy == 100 && passive.sell == 150, "Passive direction");
        check(passive.forSide(false) == 100 && passive.forSide(true) == 150, "Offer side selection");
        check(passive.ageSeconds == 60, "Oldest side");
        PriceQuote aggressive = PriceQuote.from(source, now, 30, true);
        check(aggressive != null && aggressive.buy == 150 && aggressive.sell == 100, "Aggressive direction");
        check(PriceQuote.from(null, now, 30, false) == null, "Missing price");
        check(PriceQuote.from(source, now + 1, 1, false) == null, "Stale price");
        check(PriceQuote.from(source, now, 1, false) != null, "Freshness boundary");
        check(PriceQuote.from(new CopilotMarketProtocol.Price(0, 100, now, now), now, 30, false) == null, "Zero");
        check(PriceQuote.from(new CopilotMarketProtocol.Price(200, 100, now, now), now, 30, false) == null, "Crossed price");
        check(PriceQuote.from(new CopilotMarketProtocol.Price(100, 100, now + 1, now), now, 30, false) == null, "Future timestamp");
        check(PriceQuote.from(new CopilotMarketProtocol.Price(1, 1, now, now), now, 30, false) != null, "Equal price");
        check(PriceQuote.from(new CopilotMarketProtocol.Price(4_000_000_000L, 5_000_000_000L, now, now), now, 30, false).sell == 5_000_000_000L, "64-bit market price");
        check(GeOfferReader.supportsPrice(7, Integer.MAX_VALUE), "Int prompt boundary");
        check(!GeOfferReader.supportsPrice(7, 4_000_000_000L), "Int prompt overflow");
        check(GeOfferReader.supportsPrice(30, 4_000_000_000L), "Long prompt");
        check(!GeOfferReader.supportsPrice(30, 0), "Non-positive price");
        check(!GeOfferReader.supportsPrice(0, 100), "Wrong input mode");

        OfferContext f2p = offer(301, 1, 100, 100, true, false, false, true);
        check(f2p.eligible() && f2p.canFill(f2p), "F2P sell");
        OfferContext p2p = offer(302, 8, 201, 200, false, true, true, true);
        check(p2p.eligible() && p2p.canFill(p2p), "P2P buy / canonical noted item");
        check(offer(302, 1, 100, 100, true, true, false, true).eligible(), "Free item in P2P");
        check(!offer(301, 1, 200, 200, true, false, true, true).eligible(), "Members item in F2P");
        check(!f2p.canFill(null), "Closed exchange");
        check(!f2p.canFill(offer(301, 1, 100, 100, true, false, false, false)), "Wrong prompt");
        check(!f2p.canFill(offer(301, 1, 100, 100, false, false, false, true)), "Offer side changed");
        check(!f2p.canFill(offer(301, 2, 100, 100, true, false, false, true)), "Slot changed");
        check(!f2p.canFill(offer(301, 1, 101, 100, true, false, false, true)), "Raw ID changed");
        check(!f2p.canFill(offer(301, 1, 100, 101, true, false, false, true)), "Canonical ID changed");
        check(!f2p.canFill(offer(302, 1, 100, 100, true, false, false, true)), "World changed");
        check(!f2p.canFill(offer(301, 1, 100, 100, true, true, false, true)), "Membership changed");
        check(!f2p.canFill(new OfferContext(301, 1, 100, 100, true, false, false, true, "Other item")), "Name changed");
        System.out.println("Price assistant regression checks passed: " + cases);
    }
}
