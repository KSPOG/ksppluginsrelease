package net.runelite.client.plugins.microbot.kspsmartenchant;

import net.runelite.client.plugins.microbot.kspsupport.KspGePrices;

import net.runelite.client.plugins.microbot.util.magic.Runes;

import java.util.LinkedHashMap;
import java.util.Map;

final class EnchantPriceService {
    void refresh(KspSmartEnchantConfig config) { KspGePrices.available(config.priceSource()); }
    boolean available(KspSmartEnchantConfig config) { return KspGePrices.available(config.priceSource()); }

    private KspGePrices.Quote price(int id,KspSmartEnchantConfig c) {
        return KspGePrices.marketQuote(id,c.quoteMaxAge()*60L,c.priceSource());
    }

    int buy(int id, KspSmartEnchantConfig c) {
        KspGePrices.Quote p=price(id,c);
        return p==null?-1:KspGePrices.passiveBuy(p.sell,p.buy,c.buyMarkup(),0);
    }

    int sell(int id, KspSmartEnchantConfig c) {
        KspGePrices.Quote p=price(id,c);
        return p==null?-1:KspGePrices.passiveSell(p.sell,p.buy,c.sellDiscount(),0);
    }

    int crossingPrice(int id,KspSmartEnchantConfig c,boolean buying) {
        KspGePrices.Quote p=price(id,c);
        return p==null?-1:(buying?p.buy:p.sell);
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
