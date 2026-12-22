package net.runelite.client.plugins.microbot.kspsmartsuperheat;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * Seed missing settings directly from the real interface defaults, without
 * relying on a dynamically loaded config proxy to invoke default methods.
 */
final class SuperheatDefaults
{
    static final String MIGRATION_KEY = "recommendedDefaultsV024";
    private static final KspSmartSuperheatConfig DEFAULTS = new KspSmartSuperheatConfig() {};

    private SuperheatDefaults() {}

    static final class Result
    {
        final int initialized;
        final boolean repaired;

        Result(int initialized, boolean repaired)
        {
            this.initialized = initialized;
            this.repaired = repaired;
        }
    }

    static Result initialize(Function<String, String> read, BiConsumer<String, String> write)
    {
        Map<String, String> core = coreDefaults();
        Map<String, String> shared = sharedDefaults();
        Map<String, String> minimumCore = minimumCore();
        Map<String, String> minimumMule = minimumMule();
        Map<String, String> minimumBreaks = minimumBreaks();
        boolean firstMigration = !"true".equals(read.apply(MIGRATION_KEY));
        // Repair only the entire known minimum/false profile. Individual
        // zeroes and low values can be deliberate and must remain untouched.
        boolean repair = firstMigration && matches(read, minimumCore)
                && (missing(read.apply("barSelection")) || "AUTOMATIC".equals(read.apply("barSelection")));
        boolean repairMule = repair && matches(read, minimumMule);
        boolean repairBreaks = repair && matches(read, minimumBreaks);
        int written = 0;
        for (Map.Entry<String, String> entry : core.entrySet())
        {
            if (missing(read.apply(entry.getKey())) || (repair && minimumCore.containsKey(entry.getKey())))
            {
                write.accept(entry.getKey(), entry.getValue());
                written++;
            }
        }
        for (Map.Entry<String, String> entry : shared.entrySet())
        {
            String key = entry.getKey();
            if (missing(read.apply(key)) || (repairMule && minimumMule.containsKey(key))
                    || (repairBreaks && minimumBreaks.containsKey(key)))
            {
                write.accept(key, entry.getValue());
                written++;
            }
        }
        if (firstMigration) write.accept(MIGRATION_KEY, "true");
        return new Result(written, repair);
    }

    private static boolean missing(String value)
    {
        return value == null || value.isBlank();
    }

    private static boolean matches(Function<String, String> read, Map<String, String> values)
    {
        for (Map.Entry<String, String> entry : values.entrySet())
            if (!Objects.equals(entry.getValue(), read.apply(entry.getKey()))) return false;
        return true;
    }

    private static Map<String, String> coreDefaults()
    {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("barSelection", DEFAULTS.barSelection().name());
        values.put("priceSource", DEFAULTS.priceSource().name());
        put(values, "minProfitPerBar", DEFAULTS.minProfitPerBar());
        put(values, "minRoiPercent", DEFAULTS.minRoiPercent());
        put(values, "minProjectedGpHour", DEFAULTS.minProjectedGpHour());
        put(values, "buyMarkupPercent", DEFAULTS.buyMarkupPercent());
        put(values, "sellDiscountPercent", DEFAULTS.sellDiscountPercent());
        put(values, "cashReserve", DEFAULTS.cashReserve());
        put(values, "maxSpendPercent", DEFAULTS.maxSpendPercent());
        put(values, "priceRefreshSeconds", DEFAULTS.priceRefreshSeconds());
        put(values, "geOfferTimeoutSeconds", DEFAULTS.geOfferTimeoutSeconds());
        put(values, "bankOverheadSeconds", DEFAULTS.bankOverheadSeconds());
        put(values, "castDelayMinMs", DEFAULTS.castDelayMinMs());
        put(values, "castDelayMaxMs", DEFAULTS.castDelayMaxMs());
        put(values, "autoSellOutput", DEFAULTS.autoSellOutput());
        put(values, "bankWholeInventory", DEFAULTS.bankWholeInventory());
        return values;
    }

    private static Map<String, String> sharedDefaults()
    {
        Map<String, String> values = new LinkedHashMap<>();
        put(values, "muleEnabled", DEFAULTS.muleEnabled());
        put(values, "muleTransferAt", DEFAULTS.muleTransferAt());
        put(values, "muleKeepInBank", DEFAULTS.muleKeepInBank());
        put(values, "muleKeepTradingCapital", DEFAULTS.muleKeepTradingCapital());
        put(values, "muleReceiverPort", DEFAULTS.muleReceiverPort());
        put(values, "muleTimeoutSeconds", DEFAULTS.muleTimeoutSeconds());
        put(values, "doBreaks", DEFAULTS.doBreaks());
        put(values, "breakAfterMinMinutes", DEFAULTS.breakAfterMinMinutes());
        put(values, "breakAfterMaxMinutes", DEFAULTS.breakAfterMaxMinutes());
        put(values, "breakDurationMinMinutes", DEFAULTS.breakDurationMinMinutes());
        put(values, "breakDurationMaxMinutes", DEFAULTS.breakDurationMaxMinutes());
        return values;
    }

    private static Map<String, String> minimumCore()
    {
        Map<String, String> values = new LinkedHashMap<>();
        for (String key : new String[]{"minProfitPerBar", "minRoiPercent", "minProjectedGpHour",
                "buyMarkupPercent", "sellDiscountPercent", "cashReserve"}) put(values, key, 0);
        put(values, "maxSpendPercent", 1);
        put(values, "priceRefreshSeconds", 15);
        put(values, "geOfferTimeoutSeconds", 10);
        put(values, "bankOverheadSeconds", 1);
        put(values, "castDelayMinMs", 50);
        put(values, "castDelayMaxMs", 100);
        put(values, "autoSellOutput", false);
        put(values, "bankWholeInventory", false);
        return values;
    }

    private static Map<String, String> minimumMule()
    {
        Map<String, String> values = new LinkedHashMap<>();
        put(values, "muleEnabled", false);
        put(values, "muleTransferAt", 1000);
        put(values, "muleKeepInBank", 0);
        put(values, "muleKeepTradingCapital", 0);
        put(values, "muleReceiverPort", 1024);
        put(values, "muleTimeoutSeconds", 30);
        return values;
    }

    private static Map<String, String> minimumBreaks()
    {
        Map<String, String> values = new LinkedHashMap<>();
        put(values, "doBreaks", false);
        put(values, "breakAfterMinMinutes", 5);
        put(values, "breakAfterMaxMinutes", 5);
        put(values, "breakDurationMinMinutes", 1);
        put(values, "breakDurationMaxMinutes", 1);
        return values;
    }

    private static void put(Map<String, String> values, String key, Object value)
    {
        values.put(key, String.valueOf(value));
    }
}
