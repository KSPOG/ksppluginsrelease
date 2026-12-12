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
                    Ranking.class,
                    BuyLimits.class,
                    MarketAnalysis.class,
                    SessionPolicy.class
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
                        "execute",
                        "reserve",
                        "minTotal",
                        "minRoi",
                        "maxAge",
                        "showSession",
                        "showLifetime",
                        "showHistory",
                        "volatility",
                        "itemCap",
                        "fundFromBank",
                        "abortStale",
                        "staleMinutes",
                        "smartWaiting",
                        "waitMinutes",
                        "restMinutes"));
        assert keys.size() == 27
                && keys.containsAll(
                        Set.of(
                                "maxLossGp",
                                "maxReprices",
                                "repriceStale",
                                "pricingStrategy",
                                "crashPercent"));
        StandaloneFlipperConfig defaults = new StandaloneFlipperConfig() {};
        assert defaults.pricingStrategy() == StandaloneFlipperConfig.Pricing.BALANCED
                && defaults.crashPercent() == 10;
        assert !defaults.repriceStale() && defaults.maxLossGp() == 0 && defaults.maxReprices() == 2;
        assert !defaults.fundFromBank() && !defaults.abortStale() && !defaults.smartWaiting();
        assert StandaloneFlipperPlugin.class
                .getAnnotation(net.runelite.client.plugins.PluginDescriptor.class)
                .version()
                .equals(StandaloneFlipperPlugin.VERSION);
        assert net.runelite.client.plugins.microbot.util.bank.Rs2Bank.class
                        .getMethod("withdrawX", int.class, int.class)
                        .getReturnType()
                == boolean.class;
        net.runelite.client.plugins.microbot.util.security.LoginManager.class.getMethod(
                "login", int.class);
        net.runelite.client.plugins.microbot.util.player.Rs2Player.class.getMethod("logout");
        net.runelite.client.plugins.microbot.Script.class.getMethod("disposeForUnload");
        System.out.println(
                "Java 11 bytecode, original config keys, loader class and GE signatures passed");
    }
}
