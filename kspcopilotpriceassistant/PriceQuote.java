package net.runelite.client.plugins.microbot.kspcopilotpriceassistant;

/** Conservative suggestion policy over observed public market prices, not Copilot's private recommendation model. */
final class PriceQuote {
    final long buy, sell;
    final long ageSeconds;

    private PriceQuote(long buy, long sell, long ageSeconds) {
        this.buy = buy;
        this.sell = sell;
        this.ageSeconds = ageSeconds;
    }

    static PriceQuote from(CopilotMarketProtocol.Price price, long now, int maxAgeMinutes, boolean quickTrade) {
        if (price == null || !price.valid(now)) return null;
        long age = now - Math.min(price.lowTime, price.highTime);
        if (age > 60L * Math.max(1, Math.min(120, maxAgeMinutes))) return null;
        return new PriceQuote(quickTrade ? price.high : price.low,
                quickTrade ? price.low : price.high, age);
    }

    static PriceQuote guide(long price) { return price>0 ? new PriceQuote(price,price,-1) : null; }

    long forSide(boolean sellOffer) { return sellOffer ? sell : buy; }
}
