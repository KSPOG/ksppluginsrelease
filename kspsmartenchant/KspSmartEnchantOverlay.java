package net.runelite.client.plugins.microbot.kspsmartenchant;

import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.components.LineComponent;
import net.runelite.client.ui.overlay.components.TitleComponent;
import javax.inject.Inject;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.util.Locale;

public class KspSmartEnchantOverlay extends OverlayPanel {
    private final KspSmartEnchantPlugin plugin;

    @Inject KspSmartEnchantOverlay(KspSmartEnchantPlugin plugin) {
        super(plugin); this.plugin=plugin; setPosition(OverlayPosition.TOP_LEFT); setNaughty();
    }

    @Override public Dimension render(Graphics2D g) {
        KspSmartEnchantScript s=plugin.getScript();
        EnchantQuote q=s.getQuote();
        panelComponent.setPreferredSize(new Dimension(315,330));
        panelComponent.setBackgroundColor(new Color(0,0,0,180));
        panelComponent.getChildren().add(TitleComponent.builder().text("KSP Smart Enchant v"+KspSmartEnchantPlugin.VERSION).color(Color.ORANGE).build());
        line("Runtime",duration(s.getRuntime()));
        line("State",s.getState().name().replace('_',' '));
        line("Status",s.getStatus());
        line("Magic level",Integer.toString(s.getMagicLevel()));
        line("Price source",s.getMarketSource());
        line("Quoted routes",s.getMarketCoverage());
        line("Recipe",q==null?"-":q.recipe.toString());
        if (q==null) {
            q=s.getMarketPreview();
            if (q!=null) line("Best evaluated",q.recipe.toString());
        }
        if (q!=null) {
            line("Profit / item",gp(q.profit));
            line("ROI",String.format(Locale.ROOT,"%.2f%%",q.roi));
            line("Projected GP/h",gp(q.gpHour));
            line("Projected Magic XP/h",number(Math.round(q.xpHour)));
            line("Input / output",number(q.inputCost)+" / "+number(q.sellPrice));
            line("GE tax / item",gp(q.tax));
        }
        line("Current batch",number(s.getBatch()));
        line("Craftable bank stock",number(s.getBankCraftable()));
        line("Enchanted / h",number(s.getEnchanted())+" / "+number(s.hourly(s.getEnchanted())));
        line("Est. profit / h",gp(s.getEstimatedProfit())+" / "+gp(s.hourly(s.getEstimatedProfit())));
        line("Magic XP / h",number(s.getActualXp())+" / "+number(s.hourly(s.getActualXp())));
        line("GE reported buys",gp(s.getBuySpent()));
        line("GE reported sales",gp(s.getSellReceived()));
        line("Cash (last bank scan)",gp(s.getCoins()));
        line("Spendable",gp(s.getSpendable()));
        return super.render(g);
    }

    private void line(String label,String value) { panelComponent.getChildren().add(LineComponent.builder().left(label+":").right(value).build()); }
    private static String number(long n) { return String.format(Locale.ROOT,"%,d",n); }
    private static String gp(long n) { return number(n)+" gp"; }
    private static String duration(long ms) { long t=ms/1000; return String.format(Locale.ROOT,"%02d:%02d:%02d",t/3600,t/60%60,t%60); }
}
