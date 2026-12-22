package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import net.runelite.client.config.*;

@ConfigGroup("kspstandaloneflipper")
public interface StandaloneFlipperConfig extends Config {
    @ConfigSection(name = "Research & Intelligence",
            description = "Collect public data separately from live trading decisions", position = 3)
    String intelligenceSection = "intelligence";

    @ConfigSection(name = "Paper Trading", description = "Virtual experiments only; separate from actual accounting.", closedByDefault = true, position = 6)
    String paperSection = "paper";

    @ConfigSection(name = "Risk Management", description = "Loss and exposure safeguards.", closedByDefault = true, position = 7)
    String riskSection = "risk";

    @ConfigItem(keyName = "automaticPaperTrading", name = "Automatic Paper Trading",
            description = "Run automatic virtual wallets while collecting market observations. Manual experiments are separate.",
            position = 0, section = paperSection)
    default boolean automaticPaperTrading() {
        return true;
    }

    @ConfigItem(keyName = "useResearchData", name = "Use Research Data",
            description = "Use public research for ranking, position sizing and portfolio correlations.",
            position = 1, section = intelligenceSection)
    default boolean useResearchData() {
        return false;
    }

    @ConfigItem(keyName = "adaptivePricing", name = "Adaptive Pricing",
            description = "Use historical offsets and validated strategy adjustments for automatic prices.",
            position = 2, section = intelligenceSection)
    default boolean adaptivePricing() {
        return false;
    }

    @ConfigItem(keyName = "adaptiveOfferTiming", name = "Adaptive Offer Timing",
            description = "Apply research duration estimates and verified execution feedback to automatic timing.",
            position = 3, section = intelligenceSection)
    default boolean adaptiveOfferTiming() {
        return false;
    }

    @ConfigItem(keyName = "adaptiveMarketRisk", name = "Adaptive Market Risk",
            description = "Apply historical market and item risk ceilings to automatic capital. Hard limits always apply.",
            position = 4, section = intelligenceSection)
    default boolean adaptiveMarketRisk() {
        return false;
    }

    @ConfigSection(name = "General and Trading Mode", description = "Primary execution and configuration controls", position = 0)
    String generalSection = "general";

    @ConfigSection(
            name = "Capital Management",
            description = "Manual limits and bank funding target",
            closedByDefault = true,
            position = 1)
    String capitalSection = "capital";

    @ConfigSection(
            name = "Trading & Market Filters",
            description = "Manual quote filters and pricing",
            closedByDefault = true,
            position = 2)
    String marketSection = "market";

    @ConfigSection(name = "Session Statistics & Display", description = "Controls visible statistics and dashboard presentation only. Session statistics reset automatically on client restart; lifetime and historical records are retained.", position = 5)
    String statisticsSection = "statistics";

    @ConfigItem(
            keyName = "automatic",
            name = "Automatic configuration",
            description =
                    "Calculate limits from inventory GP, managed positions and market data. Disable"
                        + " to use every manual setting.",
            position = 0,
            section = generalSection)
    default boolean automatic() {
        return true;
    }

    @ConfigItem(
            keyName = "riskProfile",
            name = "Risk profile",
            description =
                    "Sets automatic reserve, exposure, filters, pricing and stale timing. Never"
                        + " raises your loss limit.",
            position = 1,
            section = generalSection)
    default Pricing riskProfile() {
        return Pricing.BALANCED;
    }

    @ConfigItem(
            keyName = "manualCapital",
            name = "Use manual capital settings",
            description = "Override automatic budget, reserve, item cap and maximum quantity.",
            position = 0,
            section = capitalSection)
    default boolean manualCapital() {
        return false;
    }

    enum PriceSource {
        OSRS_WIKI("OSRS Wiki"),
        FLIPPING_COPILOT("Flipping Copilot");

        private final String label;
        PriceSource(String label) { this.label = label; }
        @Override public String toString() { return label; }
    }

    @ConfigItem(keyName = "priceSource", name = "Price Source",
            description = "Choose live prices from OSRS Wiki or the public Flipping Copilot feed (no account required). Wiki provides item metadata and historical volumes; if Copilot is unavailable, the entire validated market snapshot falls back to Wiki; missing individual Copilot rows are not mixed.",
            position = -1, section = marketSection)
    default PriceSource priceSource() {
        return PriceSource.FLIPPING_COPILOT;
    }

    @ConfigItem(
            keyName = "manualMarket",
            name = "Use manual market settings",
            description = "Override automatic thresholds, pricing, freshness and crash protection.",
            position = 0,
            section = marketSection)
    default boolean manualMarket() {
        return false;
    }

    @ConfigItem(
            keyName = "manualTiming",
            name = "Use manual timing",
            description =
                    "Override automatic stale, online and offline minutes. Action switches and loss"
                        + " limits always apply.",
            position = 16,
            section = sessionSection)
    default boolean manualTiming() {
        return false;
    }

    @ConfigItem(
            keyName = "budget",
            name = "Total trading budget GP",
            description =
                    "Manual trading cap. Also bounds optional bank funding in automatic mode.",
            position = 1,
            section = capitalSection)
    default int budget() {
        return 1000000;
    }

    @ConfigItem(
            keyName = "minMargin",
            name = "Minimum net GP per item",
            description = "Estimated margin after tax",
            position = 2,
            section = marketSection)
    default int minMargin() {
        return 10;
    }

    @ConfigItem(
            keyName = "minVolume",
            name = "Minimum hourly volume per side",
            description = "Liquidity threshold",
            position = 3,
            section = marketSection)
    default int minVolume() {
        return 100;
    }

    @ConfigItem(
            keyName = "maxQuantity",
            name = "Maximum quantity",
            description = "Maximum units per order",
            position = 4,
            section = capitalSection)
    default int maxQuantity() {
        return 1000;
    }

    @ConfigItem(
            keyName = "allowMembers",
            name = "Allow members items",
            description = "Prefer eligible members items on members worlds, with F2P fallback",
            position = 5,
            section = generalSection)
    default boolean allowMembers() {
        return false;
    }

    @ConfigItem(
            keyName = "excludedIds",
            name = "Excluded item IDs",
            description = "Comma-separated item IDs",
            position = 6,
            section = generalSection)
    default String excludedIds() {
        return "";
    }

    @ConfigItem(
            keyName = "execute",
            name = "Enable automatic execution",
            description = "Off: scan and display recommendations only",
            position = -1,
            section = generalSection)
    default boolean execute() {
        return false;
    }

    @ConfigItem(
            keyName = "reserve",
            name = "Cash reserve (GP)",
            description = "Manual reserve. Also used for the optional bank funding target.",
            position = 8,
            section = capitalSection)
    default int reserve() {
        return 0;
    }

    @ConfigItem(
            keyName = "minTotal",
            name = "Minimum batch profit GP",
            description = "Minimum batch profit GP",
            position = 9,
            section = marketSection)
    default int minTotal() {
        return 0;
    }

    @ConfigItem(
            keyName = "minRoi",
            name = "Minimum ROI (basis points)",
            description = "Minimum estimated return after fees; 100 basis points equals 1 percent.",
            position = 10,
            section = marketSection)
    default int minRoi() {
        return 0;
    }

    @ConfigItem(
            keyName = "maxAge",
            name = "Maximum quote age in seconds",
            description = "Maximum quote age in seconds",
            position = 11,
            section = marketSection)
    default int maxAge() {
        return 900;
    }

    @ConfigItem(
            keyName = "showSession",
            name = "Show session results",
            description = "Display current client-session results without changing stored statistics.",
            position = 12,
            section = statisticsSection)
    default boolean showSession() {
        return true;
    }

    @ConfigItem(
            keyName = "showLifetime",
            name = "Show lifetime results",
            description = "Display lifetime realized results without changing historical records.",
            position = 13,
            section = statisticsSection)
    default boolean showLifetime() {
        return true;
    }

    @ConfigItem(
            keyName = "showHistory",
            name = "Open dashboard and history",
            description = "Show performance, opportunities, transactions and CSV export",
            position = 14,
            section = statisticsSection)
    default boolean showHistory() {
        return false;
    }

    @ConfigItem(
            keyName = "volatility",
            name = "Maximum price deviation percent (0 disables)",
            description = "Maximum price deviation percent (0 disables)",
            position = 15,
            section = marketSection)
    default int volatility() {
        return 0;
    }

    @ConfigItem(
            keyName = "itemCap",
            name = "Per-item capital cap GP (0 uses budget)",
            description = "Per-item capital cap GP (0 uses budget)",
            position = 16,
            section = capitalSection)
    default int itemCap() {
        return 0;
    }

    @ConfigSection(
            name = "Session & Offer Management",
            description = "Optional automatic session actions",
            position = 4)
    String sessionSection = "session";

    @ConfigItem(
            keyName = "fundFromBank",
            name = "Fund from bank",
            description =
                    "Once per start, withdraw only the missing GP up to the configured cap plus"
                            + " reserve.",
            position = 17,
            section = capitalSection)
    default boolean fundFromBank() {
        return false;
    }

    @ConfigItem(
            keyName = "abortStale",
            name = "Cancel stale offers",
            description =
                    "Abort only the verified managed slot. Repricing is configured separately.",
            position = 18,
            section = sessionSection)
    default boolean abortStale() {
        return false;
    }

    @ConfigItem(
            keyName = "staleMinutes",
            name = "Stale after minutes",
            description = "Time without a fill before a warning or cancellation.",
            position = 19,
            section = sessionSection)
    default int staleMinutes() {
        return 15;
    }

    @ConfigItem(
            keyName = "smartWaiting",
            name = "Smart logout",
            description =
                    "Log out during unchanged offers and return once using the same active"
                            + " profile.",
            position = 20,
            section = sessionSection)
    default boolean smartWaiting() {
        return false;
    }

    @ConfigItem(
            keyName = "waitMinutes",
            name = "Online wait minutes",
            description = "Minimum online time without a fill before logging out.",
            position = 21,
            section = sessionSection)
    default int waitMinutes() {
        return 5;
    }

    @ConfigItem(
            keyName = "restMinutes",
            name = "Maximum offline minutes",
            description = "Market activity and stale checks can shorten the wait.",
            position = 22,
            section = sessionSection)
    default int restMinutes() {
        return 5;
    }

    @ConfigItem(
            keyName = "repriceStale",
            name = "Reprice stale offers",
            description =
                    "Rebid fully refunded zero-fill buys or resell verified stock after automatic"
                            + " cancellation.",
            position = 23,
            section = sessionSection)
    default boolean repriceStale() {
        return false;
    }

    @ConfigItem(
            keyName = "maxReprices",
            name = "Maximum reprices per side",
            description = "Maximum replacement offers per side (0 to 10).",
            position = 24,
            section = sessionSection)
    default int maxReprices() {
        return 2;
    }

    @ConfigItem(
            keyName = "maxLossGp",
            name = "Maximum loss per trade (GP)",
            description =
                    "Projected net loss allowed across all sale attempts after estimated tax. Zero"
                            + " requires break-even or better.",
            position = 25,
            section = riskSection)
    default int maxLossGp() {
        return 0;
    }

    enum Pricing {
        CONSERVATIVE,
        BALANCED,
        AGGRESSIVE
    }

    @ConfigItem(
            keyName = "pricingStrategy",
            name = "Pricing strategy",
            description =
                    "Conservative preserves spread. Balanced and aggressive compete for faster"
                            + " fills.",
            position = 26,
            section = marketSection)
    default Pricing pricingStrategy() {
        return Pricing.BALANCED;
    }

    @ConfigItem(
            keyName = "crashPercent",
            name = "Block price drops (%)",
            description =
                    "Skip new buys if either price side falls by this percentage between hourly,"
                            + " five-minute or latest prices.",
            position = 27,
            section = marketSection)
    @Range(min = 1, max = 100)
    default int crashPercent() {
        return 10;
    }
}
