package net.runelite.client.plugins.microbot.kspsmartsuperheat;

import java.util.HashMap;
import java.util.Map;

/** Run with the real config API and Java 11 target. */
public final class SuperheatDefaultsRegression
{
    private static int assertions;

    public static void main(String[] args)
    {
        Map<String, String> fresh = new HashMap<>();
        SuperheatDefaults.Result initialized = apply(fresh);
        check(initialized.initialized == 27 && !initialized.repaired, "fresh defaults");
        recommended(fresh);
        check(apply(fresh).initialized == 0, "idempotent");

        Map<String, String> broken = minima();
        SuperheatDefaults.Result repaired = apply(broken);
        check(repaired.repaired, "repair complete observed minimum profile");
        recommended(broken);
        check(apply(broken).initialized == 0, "repair only once");

        Map<String, String> custom = minima();
        custom.put("maxSpendPercent", "40");
        custom.put("barSelection", "IRON");
        custom.put("priceSource", "COPILOT_ONLY");
        check(!apply(custom).repaired, "custom settings not migrated");
        check("40".equals(custom.get("maxSpendPercent")), "preserve spend");
        check("IRON".equals(custom.get("barSelection")), "preserve fixed route");
        check("COPILOT_ONLY".equals(custom.get("priceSource")), "preserve explicit source");
        check("false".equals(custom.get("autoSellOutput")), "preserve explicit false");
        check("0".equals(custom.get("minProfitPerBar")), "preserve explicit zero");

        Map<String, String> mixed = minima();
        mixed.put("muleEnabled", "true");
        mixed.put("doBreaks", "true");
        check(apply(mixed).repaired, "repair core independently");
        check("true".equals(mixed.get("muleEnabled")), "do not change opted-in mule");
        check("1024".equals(mixed.get("muleReceiverPort")), "preserve configured port");
        check("true".equals(mixed.get("doBreaks")), "do not change opted-in breaks");
        check("5".equals(mixed.get("breakAfterMinMinutes")), "preserve configured break interval");

        Map<String, String> afterMigration = minima();
        afterMigration.put(SuperheatDefaults.MIGRATION_KEY, "true");
        check(!apply(afterMigration).repaired, "never reset saved values repeatedly");
        check("1".equals(afterMigration.get("maxSpendPercent")), "preserve later explicit value");

        Map<String, String> partial = new HashMap<>();
        partial.put("maxSpendPercent", "30");
        partial.put("autoSellOutput", "false");
        partial.put("cashReserve", "25000");
        partial.put("minProfitPerBar", "");
        check(!apply(partial).repaired, "partial settings not treated as corruption");
        check("30".equals(partial.get("maxSpendPercent")), "saved value preserved");
        check("false".equals(partial.get("autoSellOutput")), "saved boolean preserved");
        check("25000".equals(partial.get("cashReserve")), "saved reserve preserved");
        check("10".equals(partial.get("minProfitPerBar")), "empty value seeded");
        check("60".equals(partial.get("geOfferTimeoutSeconds")), "missing value seeded");

        System.out.println("PASS: " + assertions + " Superheat defaults assertions");
    }

    private static SuperheatDefaults.Result apply(Map<String, String> settings)
    {
        return SuperheatDefaults.initialize(settings::get, settings::put);
    }

    private static void recommended(Map<String, String> m)
    {
        String[][] expected = {
                {"barSelection","AUTOMATIC"}, {"priceSource","FLIPPING_COPILOT"}, {"minProfitPerBar","10"}, {"minRoiPercent","1"},
                {"minProjectedGpHour","0"}, {"buyMarkupPercent","0"}, {"sellDiscountPercent","0"},
                {"cashReserve","10000"}, {"maxSpendPercent","85"}, {"priceRefreshSeconds","60"},
                {"geOfferTimeoutSeconds","60"}, {"bankOverheadSeconds","5"}, {"castDelayMinMs","150"},
                {"castDelayMaxMs","300"}, {"autoSellOutput","true"}, {"bankWholeInventory","true"},
                {"muleEnabled","false"}, {"muleTransferAt","2000000"}, {"muleKeepInBank","0"},
                {"muleKeepTradingCapital","500000"}, {"muleReceiverPort","17841"}, {"muleTimeoutSeconds","180"},
                {"doBreaks","false"}, {"breakAfterMinMinutes","45"}, {"breakAfterMaxMinutes","90"},
                {"breakDurationMinMinutes","5"}, {"breakDurationMaxMinutes","15"}
        };
        for (String[] entry : expected)
            check(entry[1].equals(m.get(entry[0])), "recommended " + entry[0]);
    }

    private static Map<String, String> minima()
    {
        Map<String, String> m = new HashMap<>();
        String[][] values = {
                {"barSelection","AUTOMATIC"}, {"minProfitPerBar","0"}, {"minRoiPercent","0"},
                {"minProjectedGpHour","0"}, {"buyMarkupPercent","0"}, {"sellDiscountPercent","0"},
                {"cashReserve","0"}, {"maxSpendPercent","1"}, {"priceRefreshSeconds","15"},
                {"geOfferTimeoutSeconds","10"}, {"bankOverheadSeconds","1"}, {"castDelayMinMs","50"},
                {"castDelayMaxMs","100"}, {"autoSellOutput","false"}, {"bankWholeInventory","false"},
                {"muleEnabled","false"}, {"muleTransferAt","1000"}, {"muleKeepInBank","0"},
                {"muleKeepTradingCapital","0"}, {"muleReceiverPort","1024"}, {"muleTimeoutSeconds","30"},
                {"doBreaks","false"}, {"breakAfterMinMinutes","5"}, {"breakAfterMaxMinutes","5"},
                {"breakDurationMinMinutes","1"}, {"breakDurationMaxMinutes","1"}
        };
        for (String[] pair : values) m.put(pair[0], pair[1]);
        return m;
    }

    private static void check(boolean condition, String reason)
    {
        assertions++;
        if (!condition) throw new AssertionError(reason);
    }
}
