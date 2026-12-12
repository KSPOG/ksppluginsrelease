package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.lang.reflect.*;
import java.util.*;

public class DebugProbe {
    public static void main(String[] args) throws Exception {
        Class<?> type =
                Class.forName(
                        "net.runelite.client.plugins.microbot.kspsupport.KspRuntimeDebugMonitor");
        Constructor<?> constructor = type.getDeclaredConstructors()[0];
        constructor.setAccessible(true);
        Object debug = constructor.newInstance(null, null);
        Method read =
                type.getDeclaredMethod(
                        "collectOperationalFields", Object.class, String.class, Map.class);
        read.setAccessible(true);
        Map<String, String> values = new LinkedHashMap<>();
        StandaloneFlipperScript script =
                new StandaloneFlipperScript(null, new StandaloneFlipperConfig() {});
        try {
            read.invoke(debug, script, "Flipper", values);
            for (String field : List.of("status", "transactionState", "marketState"))
                assert values.containsKey("Flipper." + field) : values;
            Method compact = type.getDeclaredMethod("compactState", Map.class);
            compact.setAccessible(true);
            System.out.println("KSP Debug integration passed: " + compact.invoke(null, values));
        } finally {
            script.disposeForUnload();
        }
    }
}
