package net.runelite.client.plugins.microbot.geflipper;

import net.runelite.client.plugins.microbot.kspsupport.KspGePrices;

public final class FlipperPriceSourceRegression {
    public static void main(String[] args) {
        long now = System.currentTimeMillis() / 1000;
        var quote = new KspGePrices.Quote(120, 100, now, now, KspGePrices.Source.WIKI);
        assert new FlipperConfig() {}.priceSource() == FlipperConfig.PriceSource.RECOMMENDATION;
        assert FlipperScript.safeAlternatePrice(quote, false, 105) == 100;
        assert FlipperScript.safeAlternatePrice(quote, false, 99) == 0;
        assert FlipperScript.safeAlternatePrice(quote, true, 115) == 120;
        assert FlipperScript.safeAlternatePrice(quote, true, 121) == 0;
        assert FlipperScript.safeAlternatePrice(null, false, 100) == 0;
        assert FlipperScript.safeAlternatePrice(quote, true, 0) == 0;
        System.out.println("Recommendation default and alternate offer price boundaries passed");
    }
}
