package net.runelite.client.plugins.microbot.kspcopilotpriceassistant;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.text.NumberFormat;
import java.util.Locale;
import javax.inject.Inject;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.components.LineComponent;
import net.runelite.client.ui.overlay.components.TitleComponent;

public final class CopilotPriceOverlay extends OverlayPanel {
    private final CopilotPricePlugin plugin;
    private final CopilotPriceConfig config;

    @Inject
    CopilotPriceOverlay(CopilotPricePlugin plugin, CopilotPriceConfig config) {
        super(plugin);
        this.plugin = plugin;
        this.config = config;
        setPosition(OverlayPosition.TOP_LEFT);
        panelComponent.setPreferredSize(new Dimension(275, 0));
    }

    @Override public Dimension render(Graphics2D graphics) {
        CopilotPricePlugin.Display d = plugin.display();
        if (!config.showOverlay() || !d.geOpen) return null;
        panelComponent.getChildren().add(TitleComponent.builder()
                .text("KSP • Price Suggestor").color(new Color(184, 247, 4)).build());
        if (d.context != null) {
            line(d.context.name, "#" + d.context.itemId, Color.WHITE);
            line(d.context.sell ? "Sell offer" : "Buy offer",
                    (d.context.membersWorld ? "P2P world" : "F2P world") + " • "
                            + (d.context.membersItem ? "P2P item" : "F2P item"), Color.WHITE);
        }
        if (d.quote != null) {
            line("Suggested buy", gp(d.quote.buy), d.context.sell ? Color.WHITE : Color.GREEN);
            line("Suggested sell", gp(d.quote.sell), d.context.sell ? Color.GREEN : Color.WHITE);
            if (d.quote.ageSeconds < 0) line("Quote type", "Reference estimate", Color.LIGHT_GRAY);
            else line("Oldest price / mode", (d.quote.ageSeconds / 60) + "m • " + config.pricingMode(), Color.LIGHT_GRAY);
            line("Shortcut", d.context.pricePrompt ? (d.priceFitsPrompt ? String.valueOf(config.fillPriceHotkey()) : "Unavailable") : "Open Enter price", Color.WHITE);
            if (d.canFill()) line("Review then confirm manually", "", Color.LIGHT_GRAY);
        }
        line(d.status, "", d.quote != null && d.priceFitsPrompt ? Color.GREEN : Color.ORANGE);
        return super.render(graphics);
    }

    private void line(String left, String right, Color color) {
        panelComponent.getChildren().add(LineComponent.builder()
                .left(left).right(right).rightColor(color).leftColor(right.isEmpty() ? color : Color.WHITE).build());
    }

    private static String gp(long price) {
        return NumberFormat.getIntegerInstance(Locale.US).format(price) + " gp";
    }
}
