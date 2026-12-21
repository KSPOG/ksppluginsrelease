package net.runelite.client.plugins.microbot.kspbankseller;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.text.NumberFormat;
import java.util.Locale;
import javax.inject.Inject;
import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.components.LineComponent;
import net.runelite.client.ui.overlay.components.TitleComponent;

public final class BankSellerOverlay extends OverlayPanel {
    private final KspBankSellerPlugin plugin;
    private final BankSellerConfig config;
    @Inject BankSellerOverlay(KspBankSellerPlugin plugin, BankSellerConfig config) {
        super(plugin);
        this.plugin = plugin; this.config = config;
        setPosition(OverlayPosition.TOP_LEFT);
        panelComponent.setPreferredSize(new Dimension(275, 0));
    }
    @Override public Dimension render(Graphics2D graphics) {
        BankSellerEngine.Display d = plugin.display();
        if (d == null || !config.showOverlay()) return null;
        panelComponent.getChildren().add(TitleComponent.builder().text("KSP • Bank Seller").color(new Color(184, 247, 4)).build());
        if (!d.item.isEmpty()) {
            line("Item", d.item);
            line("Offer quantity", format(d.quantity));
            line("Price each", format(d.price) + " gp");
        }
        line("Queued stacks", format(d.queued));
        line("Tracked sell offers", format(d.active));
        line("Units sold (session)", format(d.sold));
        line("GP from closed offers", format(d.gp));
        panelComponent.getChildren().add(LineComponent.builder().left(d.status).leftColor(Color.ORANGE).build());
        return super.render(graphics);
    }
    private void line(String left, String right) {
        panelComponent.getChildren().add(LineComponent.builder().left(left).right(right).build());
    }
    private static String format(long n) { return NumberFormat.getIntegerInstance(Locale.US).format(n); }
}
