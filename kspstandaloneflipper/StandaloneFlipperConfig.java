package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import net.runelite.client.config.*;

@ConfigGroup("kspstandaloneflipper")
public interface StandaloneFlipperConfig extends Config {
    @ConfigSection(name = "General", description = "General settings", position = 0)
    String generalSection = "general";

    @ConfigSection(name = "Capital", description = "Capital settings", position = 1)
    String capitalSection = "capital";

    @ConfigSection(name = "Market", description = "Market settings", position = 2)
    String marketSection = "market";

    @ConfigSection(name = "Statistics", description = "Statistics settings", position = 3)
    String statisticsSection = "statistics";

    @ConfigItem(
            keyName = "budget",
            name = "Total trading budget GP",
            description = "Combined capital cap for all managed offers and stock",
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
            description = "Only enable on a members account and world",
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
            name = "Execute offers",
            description = "Off: scan and display recommendations only",
            position = 7,
            section = generalSection)
    default boolean execute() {
        return false;
    }

    @ConfigItem(
            keyName = "reserve",
            name = "GP reserve",
            description = "GP reserve",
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
            name = "Minimum ROI in basis points",
            description = "Minimum ROI in basis points",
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
            description = "Show session results",
            position = 12,
            section = statisticsSection)
    default boolean showSession() {
        return true;
    }

    @ConfigItem(
            keyName = "showLifetime",
            name = "Show lifetime results",
            description = "Show lifetime results",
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
            name = "Session",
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
            section = sessionSection)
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
            section = sessionSection)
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
