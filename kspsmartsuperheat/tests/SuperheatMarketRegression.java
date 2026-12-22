package net.runelite.client.plugins.microbot.kspsmartsuperheat;

import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.microbot.kspsupport.KspGePrices;

import java.util.HashMap;
import java.util.Map;

public final class SuperheatMarketRegression
{
    private static int assertions;
    private static final long NOW = System.currentTimeMillis() / 1000;
    private static final KspSmartSuperheatConfig CONFIG = new KspSmartSuperheatConfig() {};
    private static final Map<Integer, KspGePrices.Quote> MARKET = new HashMap<>();

    public static void main(String[] args)
    {
        SuperheatPriceService prices = new SuperheatPriceService(MARKET::get);
        prices.warmUp(CONFIG.priceSource()); // No data is available yet; still returns.
        SuperheatQuote cold = prices.quote(SuperheatRecipe.IRON, CONFIG, true);
        check(!cold.isValid() && cold.getReason().contains("Iron ore"), "cold snapshot reports missing item");
        equal(-1, prices.buyOfferPrice(ItemID.IRON_ORE, 0, 0, CONFIG.priceSource()), "no buy without quote");
        equal(-1, prices.sellOfferPrice(ItemID.IRON_BAR, 0, 0, CONFIG.priceSource()), "no sale without quote");

        MARKET.put(ItemID.IRON_ORE, quote(120, 100, KspGePrices.Source.COPILOT));
        MARKET.put(ItemID.IRON_BAR, quote(300, 240, KspGePrices.Source.COPILOT));
        MARKET.put(ItemID.NATURERUNE, quote(95, 80, KspGePrices.Source.COPILOT));
        SuperheatQuote iron = prices.quote(SuperheatRecipe.IRON, CONFIG, true);
        check(iron.isValid() && iron.meets(CONFIG), "cold snapshot recovers into profitable route");
        equal(100, iron.getPrimaryBuyPrice(), "passive ore purchase");
        equal(80, iron.getNatureBuyPrice(), "passive rune purchase");
        equal(300, iron.getOutputSellPrice(), "passive bar sale");
        equal(180, iron.getInputCostPerBar(), "staff input cost");
        equal(6, iron.getTaxPerBar(), "GE tax");
        equal(114, iron.getProfitPerBar(), "net profit per bar");
        equal(27, iron.getBatchSize(), "one rune stack");
        check("CoPilot".equals(iron.getMarketSources()), "Copilot source");

        MARKET.put(ItemID.IRON_BAR, quote(300, 240, KspGePrices.Source.WIKI));
        check("CoPilot + Wiki".equals(prices.quote(SuperheatRecipe.IRON, CONFIG, true).getMarketSources()), "mixed source across items");
        KspSmartSuperheatConfig onlyCopilot = new KspSmartSuperheatConfig() {
            @Override public KspGePrices.PriceSource priceSource() { return KspGePrices.PriceSource.COPILOT_ONLY; }
        };
        KspSmartSuperheatConfig onlyWiki = new KspSmartSuperheatConfig() {
            @Override public KspGePrices.PriceSource priceSource() { return KspGePrices.PriceSource.OSRS_WIKI; }
        };
        check(!prices.quote(SuperheatRecipe.IRON, onlyCopilot, true).isValid(), "Copilot-only rejects Wiki output");
        check(!prices.quote(SuperheatRecipe.IRON, onlyWiki, true).isValid(), "Wiki-only rejects Copilot input");
        equal(102, prices.buyOfferPrice(ItemID.IRON_ORE, 0, 1, CONFIG.priceSource()), "buy retry moves toward high");
        equal(294, prices.sellOfferPrice(ItemID.IRON_BAR, 0, 1, CONFIG.priceSource()), "sell retry moves toward low");
        equal(120, prices.buyOfferPrice(ItemID.IRON_ORE, 20, 10, CONFIG.priceSource()), "buy retry bounded by high");
        equal(240, prices.sellOfferPrice(ItemID.IRON_BAR, 20, 10, CONFIG.priceSource()), "sell retry bounded by low");
        SuperheatQuote retry = prices.quote(SuperheatRecipe.IRON, CONFIG, true, 1);
        equal(184, retry.getInputCostPerBar(), "retry includes all input increases");
        equal(294, retry.getOutputSellPrice(), "retry includes output discount");

        check(!prices.quote(SuperheatRecipe.IRON, CONFIG, false).isValid(), "fire price required without staff");
        MARKET.put(ItemID.FIRERUNE, quote(6, 5, KspGePrices.Source.WIKI));
        SuperheatQuote fire = prices.quote(SuperheatRecipe.IRON, CONFIG, false);
        equal(200, fire.getInputCostPerBar(), "four fire runes per cast");
        equal(26, fire.getBatchSize(), "two rune stacks");

        MARKET.put(ItemID.COAL, quote(70, 60, KspGePrices.Source.WIKI));
        MARKET.put(ItemID.STEEL_BAR, quote(460, 420, KspGePrices.Source.WIKI));
        SuperheatQuote steel = prices.quote(SuperheatRecipe.STEEL, CONFIG, true);
        equal(300, steel.getInputCostPerBar(), "coal quantity priced for steel");
        equal(9, steel.getBatchSize(), "three ore slots per steel bar");

        MARKET.put(ItemID.COPPER_ORE, quote(50, 45, KspGePrices.Source.WIKI));
        MARKET.put(ItemID.BRONZE_BAR, quote(250, 230, KspGePrices.Source.WIKI));
        check(prices.quote(SuperheatRecipe.BRONZE, CONFIG, true).getReason().contains("Tin"), "missing secondary ore identified");
        MARKET.put(ItemID.TIN_ORE, quote(35, 30, KspGePrices.Source.WIKI));
        equal(155, prices.quote(SuperheatRecipe.BRONZE, CONFIG, true).getInputCostPerBar(), "secondary ore price included");

        MARKET.put(ItemID.IRON_ORE, quote(120, 100, KspGePrices.Source.WIKI));
        MARKET.put(ItemID.NATURERUNE, quote(95, 80, KspGePrices.Source.WIKI));
        check("Wiki".equals(prices.quote(SuperheatRecipe.IRON, CONFIG, true).getMarketSources()), "Wiki-only snapshot is valid");

        check(prices.quote(SuperheatRecipe.IRON, onlyWiki, true).isValid(), "Wiki-only accepts all Wiki inputs");
        MARKET.put(ItemID.IRON_ORE, new KspGePrices.Quote(120, 100, NOW - 3600, NOW, KspGePrices.Source.WIKI));
        check(!prices.quote(SuperheatRecipe.IRON, CONFIG, true).isValid(), "stale high side rejected");
        MARKET.put(ItemID.IRON_ORE, new KspGePrices.Quote(100, 120, NOW, NOW, KspGePrices.Source.WIKI));
        check(!prices.quote(SuperheatRecipe.IRON, CONFIG, true).isValid(), "inverted market rejected");
        MARKET.put(ItemID.IRON_ORE, new KspGePrices.Quote(120, 100, NOW, NOW + 3600, KspGePrices.Source.WIKI));
        check(!prices.quote(SuperheatRecipe.IRON, CONFIG, true).isValid(), "future side rejected");

        MARKET.put(ItemID.IRON_ORE, quote(200, 190, KspGePrices.Source.WIKI));
        MARKET.put(ItemID.IRON_BAR, quote(200, 180, KspGePrices.Source.WIKI));
        SuperheatQuote loss = prices.quote(SuperheatRecipe.IRON, CONFIG, true);
        check(loss.isValid() && !loss.meets(CONFIG), "real loss differs from missing data");
        equal(3_000, KspSmartSuperheatScript.marketScanDelayMillis(CONFIG, 2), "missing quotes prompt retry");
        equal(60_000, KspSmartSuperheatScript.marketScanDelayMillis(CONFIG, 0), "fully priced market honors configured delay");
        KspSmartSuperheatConfig customRefresh = new KspSmartSuperheatConfig() {
            @Override public int priceRefreshSeconds() { return 120; }
        };
        equal(120_000, KspSmartSuperheatScript.marketScanDelayMillis(customRefresh, 0), "custom refresh retained");
        equal(3_000, KspSmartSuperheatScript.marketScanDelayMillis(customRefresh, 1), "missing data overrides idle refresh only");

        for (KspGePrices.PriceSource ref : java.util.Arrays.asList(KspGePrices.PriceSource.GE_GUIDE,KspGePrices.PriceSource.RUNELITE)) {
            KspGePrices.Source kind=ref.usesGuide()?KspGePrices.Source.GE_GUIDE:KspGePrices.Source.RUNELITE;
            KspSmartSuperheatConfig reference=new KspSmartSuperheatConfig() {
                @Override public KspGePrices.PriceSource priceSource() { return ref; }
            };
            MARKET.put(ItemID.IRON_ORE,quote(100,100,kind));
            MARKET.put(ItemID.IRON_BAR,quote(300,300,kind));
            MARKET.put(ItemID.NATURERUNE,quote(80,80,kind));
            SuperheatQuote selected=prices.quote(SuperheatRecipe.IRON,reference,true);
            check(selected.isValid() && selected.meets(reference),"strict reference quote qualifies");
            equal(180,selected.getInputCostPerBar(),"reference cost");
            equal(114,selected.getProfitPerBar(),"reference tax-adjusted margin");
            equal(102,prices.buyOfferPrice(ItemID.IRON_ORE,0,1,ref),"reference buy retry");
            equal(294,prices.sellOfferPrice(ItemID.IRON_BAR,0,1,ref),"reference sell retry");
            check(!prices.quote(SuperheatRecipe.IRON,CONFIG,true).isValid(),"live auto must not accept reference quote");
            MARKET.put(ItemID.NATURERUNE,quote(80,80,KspGePrices.Source.WIKI));
            check(!prices.quote(SuperheatRecipe.IRON,reference,true).isValid(),"strict reference mode must not accept Wiki quote");
        }
        System.out.println("PASS: " + assertions + " Superheat market assertions");
    }

    private static KspGePrices.Quote quote(int high, int low, KspGePrices.Source source)
    {
        return new KspGePrices.Quote(high, low, NOW, NOW, source);
    }

    private static void equal(long expected, long actual, String label)
    {
        check(expected == actual, label + ": expected " + expected + ", got " + actual);
    }

    private static void check(boolean passed, String label)
    {
        if (!passed) throw new AssertionError(label);
        assertions++;
    }
}
