package net.runelite.client.plugins.microbot.kspbonestobananas;

import net.runelite.client.plugins.microbot.kspsupport.KspGePrices;

import net.runelite.api.gameval.ItemID;

final class BonesToBananasPriceService
{
    private static KspGePrices.Quote price(int itemId,KspGePrices.PriceSource source)
    {
        return KspGePrices.marketQuote(itemId,source);
    }

    BonesToBananasQuote quote(BananaBoneType bone, KspBonesToBananasConfig config,
                              boolean freeWater, boolean freeEarth, int batchSize)
    {
        return quote(bone,config,freeWater,freeEarth,batchSize,0);
    }

    BonesToBananasQuote quote(BananaBoneType bone, KspBonesToBananasConfig config, boolean freeWater, boolean freeEarth, int batchSize, int retry)
    {
        KspGePrices.Quote bonePrice = price(bone.getItemId(),config.priceSource());
        KspGePrices.Quote banana = price(ItemID.BANANA,config.priceSource());
        KspGePrices.Quote nature = price(ItemID.NATURERUNE,config.priceSource());
        KspGePrices.Quote water = freeWater ? null : price(ItemID.WATERRUNE,config.priceSource());
        KspGePrices.Quote earth = freeEarth ? null : price(ItemID.EARTHRUNE,config.priceSource());

        if (!usable(bonePrice)) return BonesToBananasQuote.invalid(bone, "No live GE price for " + bone.getItemName(), batchSize, freeWater, freeEarth);
        if (!usable(banana)) return BonesToBananasQuote.invalid(bone, "No live GE price for Banana", batchSize, freeWater, freeEarth);
        if (!usable(nature)) return BonesToBananasQuote.invalid(bone, "No live GE price for Nature rune", batchSize, freeWater, freeEarth);
        if (!freeWater && !usable(water)) return BonesToBananasQuote.invalid(bone, "No live GE price for Water rune", batchSize, false, freeEarth);
        if (!freeEarth && !usable(earth)) return BonesToBananasQuote.invalid(bone, "No live GE price for Earth rune", batchSize, freeWater, false);

        int boneBuy = KspGePrices.passiveBuy(bonePrice.sell,bonePrice.buy, config.buyMarkupPercent(), retry);
        int bananaSell = KspGePrices.passiveSell(banana.sell,banana.buy, config.sellDiscountPercent(), retry);
        int natureBuy = KspGePrices.passiveBuy(nature.sell,nature.buy, config.buyMarkupPercent(), retry);
        int waterBuy = freeWater ? 0 : KspGePrices.passiveBuy(water.sell,water.buy, config.buyMarkupPercent(), retry);
        int earthBuy = freeEarth ? 0 : KspGePrices.passiveBuy(earth.sell,earth.buy, config.buyMarkupPercent(), retry);
        if (boneBuy <= 0 || bananaSell <= 0 || natureBuy <= 0 || (!freeWater && waterBuy <= 0) || (!freeEarth && earthBuy <= 0))
            return BonesToBananasQuote.invalid(bone, "Incomplete live market quote", batchSize, freeWater, freeEarth);

        int tax = geTax(bananaSell);
        long runeCostLong = natureBuy + (freeWater ? 0L : 2L * waterBuy) + (freeEarth ? 0L : 2L * earthBuy);
        int runeCost = clamp(runeCostLong);
        int inputCost = clamp((long) boneBuy * batchSize + runeCost);
        int profit = clamp((long) (bananaSell - tax) * batchSize - (long) boneBuy * batchSize - runeCost);
        double roi = inputCost <= 0 ? 0D : profit * 100D / inputCost;
        double cycleSeconds = Math.max(1, config.bankOverheadSeconds()) + 0.6D;
        long gpHour = Math.round(profit * 3600D / cycleSeconds);

        return BonesToBananasQuote.valid(bone, batchSize, boneBuy, bananaSell, tax, natureBuy,
                waterBuy, earthBuy, runeCost, inputCost, profit, freeWater, freeEarth, roi, gpHour);
    }

    int buyOfferPrice(int itemId, int markupPercent, int retry, KspGePrices.PriceSource source)
    {
        KspGePrices.Quote p = price(itemId,source);
        return usable(p) ? KspGePrices.passiveBuy(p.sell,p.buy,markupPercent,retry) : -1;
    }

    int sellOfferPrice(int itemId, int discountPercent, int retry, KspGePrices.PriceSource source)
    {
        KspGePrices.Quote p = price(itemId,source);
        return usable(p) ? KspGePrices.passiveSell(p.sell,p.buy,discountPercent,retry) : -1;
    }

    private static boolean usable(KspGePrices.Quote p) { return p != null && p.sell > 0 && p.buy >= p.sell; }
    private static int geTax(int sellPrice)
    {
        if (sellPrice <= 0) return 0;
        return (int) Math.min(5_000_000L, (long) Math.floor(sellPrice * .02D));
    }
    private static int clamp(long value)
    {
        if (value > Integer.MAX_VALUE) return Integer.MAX_VALUE;
        if (value < Integer.MIN_VALUE) return Integer.MIN_VALUE;
        return (int) value;
    }
}
