package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import net.runelite.api.GrandExchangeOffer;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.plugins.microbot.util.grandexchange.GrandExchangeSlots;
import net.runelite.client.plugins.microbot.util.grandexchange.Rs2GrandExchange;

import java.io.DataInputStream;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

public final class CompatibilityTest {
    public static void main(String[] args) throws Exception {
        ClassLoader loader = CompatibilityTest.class.getClassLoader();
        Class.forName(
                "net.runelite.client.plugins.microbot.loader.KspSourceLoaderPlugin", false, loader);
        for (Class<?> type :
                new Class<?>[] {
                    StandaloneFlipperPlugin.class,
                    StandaloneFlipperScript.class,
                    StandaloneFlipperOverlay.class,
                    StandaloneFlipperConfig.class,
                    Trade.class,
                    History.class,
                    Ranking.class
                }) {
            type.getDeclaredMethods();
            try (DataInputStream bytes =
                    new DataInputStream(
                            type.getResourceAsStream(type.getSimpleName() + ".class"))) {
                assert bytes.readInt() == 0xcafebabe;
                bytes.readUnsignedShort();
                assert bytes.readUnsignedShort() == 55;
            }
        }
        Method hook = StandaloneFlipperPlugin.class.getMethod("prepareHotUnload");
        assert hook.getReturnType() == void.class;
        assert GrandExchangeOffer.class.getMethod("getSpent").getReturnType() == long.class;
        assert GrandExchangeOffer.class.getMethod("getPrice").getReturnType() == long.class;
        assert Rs2GrandExchange.class
                        .getMethod("collectOffer", GrandExchangeSlots.class, boolean.class)
                        .getReturnType()
                == boolean.class;
        Set<String> keys =
                Arrays.stream(StandaloneFlipperConfig.class.getDeclaredMethods())
                        .map(m -> m.getAnnotation(ConfigItem.class).keyName())
                        .collect(Collectors.toSet());
        assert keys.containsAll(
                Set.of(
                        "budget",
                        "minMargin",
                        "minVolume",
                        "maxQuantity",
                        "allowMembers",
                        "excludedIds",
                        "execute"));
        System.out.println(
                "Java 11 bytecode, original config keys, loader class and GE signatures passed");
    }
}
