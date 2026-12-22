package net.runelite.client.plugins.microbot.kspsmartenchant;

import net.runelite.client.plugins.microbot.kspsupport.KspGePrices;

import net.runelite.client.plugins.microbot.util.magic.Runes;

import java.util.LinkedHashMap;
import java.util.Map;

final class EnchantPriceService {
    @FunctionalInterface interface QuoteLookup { KspGePrices.Quote get(int id,long maxAge,KspGePrices.PriceSource source); }
    private final QuoteLookup lookup;
    EnchantPriceService() { this(KspGePrices::marketQuote); }
    EnchantPriceService(QuoteLookup lookup) { this.lookup=java.util.Objects.requireNonNull(lookup); }
    void refresh(KspSmartEnchantConfig config) { KspGePrices.available(config.priceSource()); }
    boolean available(KspSmartEnchantConfig config) { return KspGePrices.available(config.priceSource()); }

    private KspGePrices.Quote price(int id,KspSmartEnchantConfig c) {
        KspGePrices.PriceSource selected=KspGePrices.selected(c.priceSource());
        long age=c.quoteMaxAge()*60L;
        KspGePrices.Quote q=lookup.get(id,age,selected);
        return q!=null && selected.accepts(q.source) && q.fresh(System.currentTimeMillis()/1000,age)?q:null;
    }

    int buy(int id, KspSmartEnchantConfig c) {
        KspGePrices.Quote p=price(id,c);
        return p==null?-1:KspGePrices.passiveBuy(p, c.buyMarkup(),0);
    }

    int sell(int id, KspSmartEnchantConfig c) {
        KspGePrices.Quote p=price(id,c);
        return p==null?-1:KspGePrices.passiveSell(p, c.sellDiscount(),0);
    }

    int crossingPrice(int id,KspSmartEnchantConfig c,boolean buying) {
        KspGePrices.Quote p=price(id,c);
        if (p==null) return -1;
        // Guide mode has no crossing side. The existing five-retry policy and
        // complete-recipe buy profit/budget checks still bound modifications.
        if (p.isReference()) return buying ? KspGePrices.passiveBuy(p,c.buyMarkup(),5)
            : KspGePrices.passiveSell(p,c.sellDiscount(),5);
        return buying?p.buy:p.sell;
    }

    EnchantQuote quote(EnchantRecipe r, int staffId, KspSmartEnchantConfig c) {
        Map<Integer,Integer> needed = new LinkedHashMap<>();
        needed.put(r.inputId, 1);
        for (Map.Entry<Runes,Integer> rune : r.tier.paidRunes(staffId).entrySet())
            needed.put(rune.getKey().getItemId(), rune.getValue());
        Map<Integer,Integer> buys = new LinkedHashMap<>();
        for (int id : needed.keySet()) {
            int price = buy(id,c);
            if (price <= 0) return null;
            buys.put(id,price);
        }
        int sellPrice = sell(r.outputId,c);
        return sellPrice > 0 ? new EnchantQuote(r,staffId,needed,buys,sellPrice,c.bankOverhead(),c.activeCasting()) : null;
    }

}
