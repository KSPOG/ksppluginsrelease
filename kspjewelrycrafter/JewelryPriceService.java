package net.runelite.client.plugins.microbot.kspjewelrycrafter;

import net.runelite.client.plugins.microbot.kspsupport.KspGePrices;

import net.runelite.client.plugins.microbot.Microbot;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Live-price service using the configured public market provider.
 * Inputs use passive low-side offers; outputs use passive high-side offers.
 */
public final class JewelryPriceService
{
    private static final long MAX_SIDE_TRADE_AGE_SECONDS = 15 * 60L;
    private final Map<String, Integer> itemIds = new ConcurrentHashMap<>();

    public JewelryQuote quote(JewelryRecipe recipe, KspJewelryCrafterConfig config)
    {
        return quote(recipe,config,0);
    }

    JewelryQuote quote(JewelryRecipe recipe, KspJewelryCrafterConfig config, int retry)
    {
        int barId = getItemId(recipe.getBarName());
        int outputId = getItemId(recipe.getOutputName());
        if (barId <= 0 || outputId <= 0)
            return JewelryQuote.invalid(recipe, "Could not resolve bar/output item id");

        int bar = passiveBuy(barId, config.buyMarkupPercent(), retry, config.priceSource());
        if (bar <= 0) return JewelryQuote.invalid(recipe, "No live buy price for " + recipe.getBarName());

        int gem = 0;
        if (recipe.usesGem())
        {
            int gemId = getItemId(recipe.getGemName());
            if (gemId <= 0) return JewelryQuote.invalid(recipe, "Could not resolve " + recipe.getGemName());
            gem = passiveBuy(gemId, config.buyMarkupPercent(), retry, config.priceSource());
            if (gem <= 0) return JewelryQuote.invalid(recipe, "No live buy price for " + recipe.getGemName());
        }

        int sell = passiveSell(outputId, config.sellDiscountPercent(), retry, config.priceSource());
        if (sell <= 0) return JewelryQuote.invalid(recipe, "No live sell price for " + recipe.getOutputName());

        if ((long)bar+gem>Integer.MAX_VALUE) return JewelryQuote.invalid(recipe,"Input cost overflow");
        int inputCost = bar + gem;
        int tax = estimatedGeTax(sell);
        int profit = sell - tax - inputCost;
        double roi = inputCost <= 0 ? 0.0 : profit * 100.0 / inputCost;
        return JewelryQuote.valid(recipe, bar, gem, sell, inputCost, tax, profit, roi);
    }

    public int getItemId(String itemName)
    {
        if (itemName == null || itemName.isBlank()) return -1;
        String normalized = itemName.trim();
        String key = normalized.toLowerCase(Locale.ROOT);
        Integer cached = itemIds.get(key);
        if (cached != null) return cached;

        // Resolve one canonical item ID by exact name, cache it, then let the
        // crafting runtime operate exclusively on IDs. Never use fuzzy results.
        int id = Microbot.getClientThread().runOnClientThreadOptional(() ->
        {
            try
            {
                return Microbot.getItemManager().search(normalized).stream()
                    .filter(item -> item != null && item.getName() != null
                        && item.getName().equalsIgnoreCase(normalized))
                    .mapToInt(item -> item.getId())
                    .findFirst()
                    .orElse(-1);
            }
            catch (Exception ignored)
            {
                return -1;
            }
        }).orElse(-1);

        if (id > 0) itemIds.put(key, id);
        return id;
    }

    public int buyOfferPrice(String itemName, int baseMarkupPercent, int retry, KspGePrices.PriceSource source)
    {
        int id = getItemId(itemName);
        return id <= 0 ? -1 : passiveBuy(id, baseMarkupPercent, retry, source);
    }

    public int sellOfferPrice(String itemName, int baseDiscountPercent, int retry, KspGePrices.PriceSource source)
    {
        int id = getItemId(itemName);
        return id <= 0 ? -1 : passiveSell(id, baseDiscountPercent, retry, source);
    }

    private int passiveBuy(int itemId,int markup,int retry,KspGePrices.PriceSource source)
    {
        KspGePrices.Quote p=KspGePrices.marketQuote(itemId,MAX_SIDE_TRADE_AGE_SECONDS,source);
        return p==null ? -1
                : KspGePrices.passiveBuy(p.sell,p.buy,markup,retry);
    }

    private int passiveSell(int itemId,int discount,int retry,KspGePrices.PriceSource source)
    {
        KspGePrices.Quote p=KspGePrices.marketQuote(itemId,MAX_SIDE_TRADE_AGE_SECONDS,source);
        return p==null ? -1
                : KspGePrices.passiveSell(p.sell,p.buy,discount,retry);
    }

    private static int estimatedGeTax(int salePrice)
    {
        // Current OSRS GE tax: 2%, rounded down, capped at 5,000,000 gp per item.
        if (salePrice <= 0) return 0;
        return Math.min(5_000_000, (int) Math.floor(salePrice * 0.02));
    }

}
