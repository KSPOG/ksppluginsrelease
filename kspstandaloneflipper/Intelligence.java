package net.runelite.client.plugins.microbot.kspstandaloneflipper;

/** Snapshot once per decision so an individual scan uses one set of switches. */
final class Intelligence {
    final boolean paper, data, pricing, timing, risk;
    final int mask;

    Intelligence(StandaloneFlipperConfig config) {
        paper = config.automaticPaperTrading();
        data = config.useResearchData();
        pricing = config.adaptivePricing();
        timing = config.adaptiveOfferTiming();
        risk = config.adaptiveMarketRisk();
        mask = (paper ? 1 : 0) | (data ? 2 : 0) | (pricing ? 4 : 0)
                | (timing ? 8 : 0) | (risk ? 16 : 0);
    }

    PortfolioHistory portfolio(PortfolioHistory history) {
        return data ? history : PortfolioHistory.EMPTY;
    }

    String describe() {
        return "Paper " + paper + " • data " + data + " • pricing " + pricing
                + " • timing " + timing + " • risk " + risk;
    }
}
