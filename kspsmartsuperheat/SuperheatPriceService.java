package net.runelite.client.plugins.microbot.kspsmartsuperheat;

import net.runelite.client.plugins.microbot.kspsupport.KspGePrices;

import net.runelite.api.gameval.ItemID;

import java.util.EnumSet;
import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.IntFunction;

/** Non-blocking, timestamp-validated quotes from the shared GE market service. */
public final class SuperheatPriceService
{
    private static final SuperheatMarketAdapter ADAPTER = new SuperheatMarketAdapter();
    private final BiFunction<Integer,KspGePrices.PriceSource,KspGePrices.Quote> market;

    public SuperheatPriceService()
    {
        this((id,source) -> ADAPTER.quote(id, source));
    }

    // Package-private seam for deterministic market and fallback regression tests.
    SuperheatPriceService(IntFunction<KspGePrices.Quote> market)
    {
        this((id,source) -> market.apply(id));
    }

    SuperheatPriceService(BiFunction<Integer,KspGePrices.PriceSource,KspGePrices.Quote> market)
    {
        this.market = Objects.requireNonNull(market);
    }

    /** Starts the shared Copilot/Wiki worker before the bank is opened. */
    void warmUp(KspGePrices.PriceSource source)
    {
        get(ItemID.NATURERUNE, source);
    }

    public SuperheatQuote quote(
        SuperheatRecipe recipe,
        KspSmartSuperheatConfig config,
        boolean freeFireRunes)
    {
        return quote(recipe, config, freeFireRunes, 0);
    }

    SuperheatQuote quote(SuperheatRecipe recipe, KspSmartSuperheatConfig config, boolean freeFireRunes, int retry)
    {
        KspGePrices.Quote primary = get(recipe.getPrimaryOreId(), config.priceSource());
        KspGePrices.Quote output = get(recipe.getOutputId(), config.priceSource());
        KspGePrices.Quote nature = get(ItemID.NATURERUNE, config.priceSource());
        KspGePrices.Quote secondary = recipe.hasSecondaryOre() ? get(recipe.getSecondaryOreId(), config.priceSource()) : null;
        KspGePrices.Quote coal = recipe.getCoalPerBar() > 0 ? get(ItemID.COAL, config.priceSource()) : null;
        KspGePrices.Quote fire = freeFireRunes ? null : get(ItemID.FIRERUNE, config.priceSource());

        if (primary == null) return SuperheatQuote.invalid(recipe, "No market price for " + recipe.getPrimaryOreName(), freeFireRunes);
        if (output == null) return SuperheatQuote.invalid(recipe, "No market price for " + recipe.getOutputName(), freeFireRunes);
        if (nature == null) return SuperheatQuote.invalid(recipe, "No market price for Nature rune", freeFireRunes);
        if (recipe.hasSecondaryOre() && secondary == null)
            return SuperheatQuote.invalid(recipe, "No market price for " + recipe.getSecondaryOreName(), freeFireRunes);
        if (recipe.getCoalPerBar() > 0 && coal == null)
            return SuperheatQuote.invalid(recipe, "No market price for Coal", freeFireRunes);
        if (!freeFireRunes && fire == null)
            return SuperheatQuote.invalid(recipe, "No market price for Fire rune", false);

        int primaryBuy = KspGePrices.passiveBuy(primary, config.buyMarkupPercent(), retry);
        int secondaryBuy = secondary == null ? 0 : KspGePrices.passiveBuy(secondary, config.buyMarkupPercent(), retry);
        int coalBuy = coal == null ? 0 : KspGePrices.passiveBuy(coal, config.buyMarkupPercent(), retry);
        int natureBuy = KspGePrices.passiveBuy(nature, config.buyMarkupPercent(), retry);
        int fireBuy = fire == null ? 0 : KspGePrices.passiveBuy(fire, config.buyMarkupPercent(), retry);
        int outputSell = KspGePrices.passiveSell(output, config.sellDiscountPercent(), retry);

        long inputCostLong = (long) primaryBuy * recipe.getPrimaryOrePerBar();
        inputCostLong += (long) secondaryBuy * recipe.getSecondaryOrePerBar();
        inputCostLong += (long) coalBuy * recipe.getCoalPerBar();
        inputCostLong += natureBuy;
        if (!freeFireRunes)
        {
            inputCostLong += (long) fireBuy * 4L;
        }

        int inputCost = clampInt(inputCostLong);
        int tax = calculateGeTax(outputSell);
        int profit = clampInt((long) outputSell - tax - inputCost);
        double roi = inputCost <= 0 ? 0.0 : profit * 100.0 / inputCost;

        int batchSize = calculateBatchSize(recipe, freeFireRunes);
        double cycleSeconds = batchSize * 1.8 + Math.max(1, config.bankOverheadSeconds());
        long projectedGpHour = batchSize <= 0
            ? 0L
            : Math.round((profit * (double) batchSize) * 3600.0 / cycleSeconds);

        return SuperheatQuote.valid(
            recipe,
            freeFireRunes,
            primaryBuy,
            secondaryBuy,
            coalBuy,
            natureBuy,
            fireBuy,
            outputSell,
            inputCost,
            tax,
            profit,
            roi,
            batchSize,
            projectedGpHour,
            sources(primary, output, nature, secondary, coal, fire)
        );
    }

    private static int calculateBatchSize(SuperheatRecipe recipe, boolean freeFireRunes)
    {
        int stackSlots = freeFireRunes ? 1 : 2; // Nature + optional Fire rune stack
        int freeMaterialSlots = Math.max(0, 28 - stackSlots);
        return Math.max(1, freeMaterialSlots / recipe.getMaterialSlotsPerBar());
    }

    private static int calculateGeTax(int sellPrice)
    {
        if (sellPrice <= 0) return 0;
        long tax = (long) Math.floor(sellPrice * 0.02d);
        return (int) Math.min(5_000_000L, tax);
    }

    public int buyOfferPrice(int itemId, int markupPercent, int retry, KspGePrices.PriceSource source)
    {
        KspGePrices.Quote p = get(itemId, source);
        return p == null ? -1 : KspGePrices.passiveBuy(p, markupPercent, retry);
    }

    public int sellOfferPrice(int itemId, int discountPercent, int retry, KspGePrices.PriceSource source)
    {
        KspGePrices.Quote p = get(itemId, source);
        return p == null ? -1 : KspGePrices.passiveSell(p, discountPercent, retry);
    }

    private KspGePrices.Quote get(int itemId, KspGePrices.PriceSource source)
    {
        KspGePrices.PriceSource choice=KspGePrices.selected(source);
        KspGePrices.Quote quote = market.apply(itemId, choice);
        return quote != null && choice.accepts(quote.source)
                && quote.fresh(System.currentTimeMillis() / 1000, KspGePrices.DEFAULT_MAX_AGE_SECONDS)
                ? quote : null;
    }

    private static String sources(KspGePrices.Quote... quotes)
    {
        EnumSet<KspGePrices.Source> sources = EnumSet.noneOf(KspGePrices.Source.class);
        for (KspGePrices.Quote quote : quotes)
            if (quote != null) sources.add(quote.source);
        if (sources.contains(KspGePrices.Source.GE_GUIDE)) return "GE Guide (estimate)";
        if (sources.contains(KspGePrices.Source.RUNELITE)) return "RuneLite (estimate)";
        if (sources.size() > 1) return "CoPilot + Wiki";
        return sources.contains(KspGePrices.Source.COPILOT) ? "CoPilot" : "Wiki";
    }

    private static int clampInt(long value)
    {
        if (value > Integer.MAX_VALUE) return Integer.MAX_VALUE;
        if (value < Integer.MIN_VALUE) return Integer.MIN_VALUE;
        return (int) value;
    }
}
