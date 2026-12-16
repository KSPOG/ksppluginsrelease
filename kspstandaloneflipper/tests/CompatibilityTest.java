package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import net.runelite.api.GrandExchangeOffer;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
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
                    SlotBook.class,
                    AdaptivePolicy.class,
                    SmartLogoutTitle.class,
                    RebidLedger.class,
                    ReceiptRecovery.class,
                    ReviewEvidence.class,
                    AutomaticReview.class,
                    ExchangeReturn.class,
                    History.class,
                    ProfitDashboard.class,
                    Ranking.class,
                    BuyLimits.class,
                    MarketAnalysis.class,
                    PriceHistory.class,
                    OfferTiming.class,
                    MarketScan.class,
                    OrphanRecovery.class,
                    BankSale.class, ExchangeAccess.class,
                    OfferRecovery.class, BankReceipts.class, FundingWindow.class,
                    RefundGroup.class,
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
        for (String action : new String[] {"walkToGrandExchange", "openExchange", "isOfferScreenOpen"})
            assert Rs2GrandExchange.class.getMethod(action).getReturnType() == boolean.class;
        Class<?> bank = net.runelite.client.plugins.microbot.util.bank.Rs2Bank.class;
        assert bank.getMethod("getBankLiveEpoch").getReturnType() == int.class;
        for (String action : new String[] {"hasWithdrawAsNote", "isBankPinWidgetVisible", "openBank"})
            assert bank.getMethod(action).getReturnType() == boolean.class;
        assert net.runelite.client.plugins.microbot.util.bank.enums.BankLocation.class
                .getMethod("getWorldPoint").getReturnType() == net.runelite.api.coords.WorldPoint.class;
        assert Rs2GrandExchange.class
                        .getMethod("collectOffer", GrandExchangeSlots.class, boolean.class)
                        .getReturnType()
                == boolean.class;
        assert GrandExchangeSlots.values().length >= 8;
        for (int i = 0; i < 8; i++)
            assert Rs2GrandExchange.getSlotFromIndex(i) == GrandExchangeSlots.values()[i];
        assert Rs2GrandExchange.getSlotFromIndex(-1) == null;
        assert Rs2GrandExchange.getSlotFromIndex(GrandExchangeSlots.values().length) == null;
        assert Rs2GrandExchange.class
                        .getMethod(
                                "processOffer",
                                net.runelite.client.plugins.microbot.util.grandexchange
                                        .GrandExchangeRequest.class)
                        .getReturnType()
                == boolean.class;
        assert net.runelite.client.plugins.microbot.util.security.LoginManager.class
                        .getMethod(
                                "login", net.runelite.client.config.ConfigProfile.class, int.class)
                        .getReturnType()
                == boolean.class;
        assert net.runelite.client.plugins.microbot.util.bank.Rs2Bank.class
                        .getMethod("verifyBankMirrorAfterOpen", boolean.class, int.class)
                        .getReturnType()
                == boolean.class;
        assert net.runelite.api.Client.class.getMethod("getGrandExchangeOffers").getReturnType()
                == GrandExchangeOffer[].class;
        assert net.runelite.api.gameval.ItemID.class.getField("COINS").getInt(null) == 995;
        for (String state :
                new String[] {
                    "BUYING",
                    "SELLING",
                    "BOUGHT",
                    "SOLD",
                    "CANCELLED_BUY",
                    "CANCELLED_SELL",
                    "EMPTY"
                }) net.runelite.api.GrandExchangeOfferState.valueOf(state);
        for (String field : new String[] {"status", "marketState", "transactionState"}) {
            java.lang.reflect.Field f = StandaloneFlipperScript.class.getDeclaredField(field);
            assert f.getType() == String.class
                    && java.lang.reflect.Modifier.isVolatile(f.getModifiers());
        }
        assert StandaloneFlipperConfig.class.getField("paperSection").getAnnotation(ConfigSection.class).name().equals("Paper Trading");
        assert StandaloneFlipperConfig.class.getField("riskSection").getAnnotation(ConfigSection.class).name().equals("Risk Management");
        assert StandaloneFlipperConfig.class.getMethod("automaticPaperTrading").getAnnotation(ConfigItem.class).section().equals("paper");
        assert StandaloneFlipperConfig.class.getMethod("maxLossGp").getAnnotation(ConfigItem.class).section().equals("risk");
        assert StandaloneFlipperConfig.class.getMethod("fundFromBank").getAnnotation(ConfigItem.class).section().equals("capital");
        StandaloneFlipperConfig layoutDefaults = new StandaloneFlipperConfig() {};
        assert layoutDefaults.automaticPaperTrading();
        assert layoutDefaults.maxLossGp() == 0;
        assert !layoutDefaults.fundFromBank();
        assert !layoutDefaults.execute();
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
        assert keys.size() == 38 && keys.contains("priceSource")
                && keys.containsAll(Set.of("automaticPaperTrading", "useResearchData",
                        "adaptivePricing", "adaptiveOfferTiming", "adaptiveMarketRisk"))
                && keys.containsAll(
                        Set.of(
                                "automatic",
                                "riskProfile",
                                "manualCapital",
                                "manualMarket",
                                "manualTiming"))
                && keys.containsAll(
                        Set.of(
                                "maxLossGp",
                                "maxReprices",
                                "repriceStale",
                                "pricingStrategy",
                                "crashPercent"));
        StandaloneFlipperConfig defaults = new StandaloneFlipperConfig() {};
        assert defaults.priceSource() == StandaloneFlipperConfig.PriceSource.OSRS_WIKI;
        assert StandaloneFlipperConfig.PriceSource.FLIPPING_COPILOT.toString().equals("Flipping Copilot");
        assert defaults.automatic()
                && defaults.riskProfile() == StandaloneFlipperConfig.Pricing.BALANCED;
        assert !defaults.manualCapital() && !defaults.manualMarket() && !defaults.manualTiming();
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
