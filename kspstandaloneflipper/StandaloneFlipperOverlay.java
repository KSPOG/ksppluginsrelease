package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import com.google.inject.Inject;

import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.components.LineComponent;
import net.runelite.client.ui.overlay.components.TitleComponent;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.util.Locale;

public final class StandaloneFlipperOverlay extends OverlayPanel {
    private static final Color ACCENT = new Color(184, 247, 4);
    private final StandaloneFlipperPlugin plugin;

    @Inject
    StandaloneFlipperOverlay(StandaloneFlipperPlugin plugin) {
        super(plugin);
        this.plugin = plugin;
        setPosition(OverlayPosition.TOP_LEFT);
    }

    @Override
    public Dimension render(Graphics2D graphics) {
        StandaloneFlipperScript script = plugin.getScript();
        if (script == null) return null;
        panelComponent.getChildren().clear();
        panelComponent.setPreferredSize(new Dimension(275, 0));
        title("KSP Standalone GE Flipper", ACCENT);
        title("v" + StandaloneFlipperPlugin.VERSION, Color.LIGHT_GRAY);
        long seconds = script.runtimeSeconds();
        line(
                "Time running",
                String.format(
                        Locale.ROOT,
                        "%02d:%02d:%02d",
                        seconds / 3600,
                        seconds / 60 % 60,
                        seconds % 60),
                Color.WHITE);
        line(
                "Mode",
                script.executionEnabled() ? "Automatic" : "Scan only",
                script.executionEnabled() ? ACCENT : Color.ORANGE);
        title("ACTIVITY", Color.LIGHT_GRAY);
        line("Session", script.sessionLine(), Color.LIGHT_GRAY);
        line(
                "Free spaces / GE stacks",
                script.freeInventory + " / " + script.tradeableStacks,
                Color.WHITE);
        wrapped(script.status(), Color.WHITE);
        line("Occupied / free", script.occupiedSlots() + " / " + script.freeSlots(), Color.WHITE);
        line("Owned offers", script.ownedSlots() + " / 1", Color.WHITE);
        line(
                "Inventory coins",
                script.availableCoins() < 0 ? "Waiting for inventory" : gp(script.availableCoins()),
                Color.WHITE);
        title("TRANSACTION AUDIT", Color.LIGHT_GRAY);
        wrapped(script.recoveryStatus(), Color.WHITE);
        line("Available GP", gp(script.capital()), Color.WHITE);
        line(
                "Bank coins",
                script.bankCoins < 0 ? "Unavailable" : gp(script.bankCoins),
                Color.WHITE);
        Trade trade = script.display;
        if (trade != null) {
            wrapped(
                    trade.name + " " + trade.phase,
                    trade.phase == Trade.Phase.REVIEW ? Color.ORANGE : ACCENT);
            line(
                    "Slot / unchanged",
                    (trade.slot + 1)
                            + " / "
                            + Math.max(0, (System.currentTimeMillis() - trade.updated) / 1000)
                            + "s",
                    Color.WHITE);
            line(
                    "Requested / bought / sold",
                    trade.requested + " / " + trade.purchased + " / " + trade.sold,
                    Color.WHITE);
            line(
                    "Cost / sale field",
                    number(trade.cost) + " / " + number(trade.saleValue),
                    Color.WHITE);
            line(
                    "Stock / invested GP",
                    trade.outstanding() + " / " + number(trade.invested()),
                    Color.WHITE);
            line(
                    "Estimated stock net",
                    gp(
                            (trade.sell - StandaloneFlipperStrategy.tax(trade.sell))
                                            * trade.outstanding()
                                    - trade.invested()),
                    Color.LIGHT_GRAY);
        }
        if (script.showSession()) {
            line("Session net", gp(script.session.net), ACCENT);
            line("GP per hour", number(script.session.perHour(seconds)), Color.WHITE);
        }
        if (script.showLifetime()) {
            line("Capital growth", script.growth, Color.WHITE);
            line("Lifetime net", gp(script.lifetime.net), ACCENT);
            line(
                    "Flips / mean ROI",
                    script.lifetime.count
                            + String.format(Locale.ROOT, " / %.2f%%", script.lifetime.roi),
                    Color.WHITE);
        }
        title("MARKET", Color.LIGHT_GRAY);
        wrapped(script.marketStatus(), Color.WHITE);
        long age = script.marketAgeSeconds();
        line(
                "Quote snapshot age",
                age < 0 ? "-" : age + "s",
                age > 180 ? Color.ORANGE : Color.WHITE);
        line("Candidates scanned", number(script.scanCount()), Color.WHITE);
        line("Eligible candidates", number(script.eligibleCount()), ACCENT);
        title("RECOMMENDED FLIP", Color.LIGHT_GRAY);
        wrapped(script.recommendation(), ACCENT);
        wrapped(script.explanation, Color.LIGHT_GRAY);
        line("Buy / unit", gp(script.candidateBuy()), Color.WHITE);
        line("Sell / unit", gp(script.candidateSell()), Color.WHITE);
        line("Quantity", number(script.candidateQuantity()), Color.WHITE);
        line(
                "Estimated net profit",
                gp(script.expectedProfit()),
                script.expectedProfit() > 0 ? ACCENT : Color.WHITE);
        return super.render(graphics);
    }

    private void wrapped(String value, Color color) {
        if (value == null || value.isEmpty()) {
            title("-", color);
            return;
        }
        String remaining = value;
        while (remaining.length() > 32) {
            int split = remaining.lastIndexOf(' ', 32);
            if (split <= 0) split = 32;
            title(remaining.substring(0, split), color);
            remaining = remaining.substring(split).trim();
        }
        if (!remaining.isEmpty()) title(remaining, color);
    }

    private void title(String value, Color color) {
        panelComponent.getChildren().add(TitleComponent.builder().text(value).color(color).build());
    }

    private void line(String label, String value, Color color) {
        panelComponent
                .getChildren()
                .add(LineComponent.builder().left(label).right(value).rightColor(color).build());
    }

    private static String number(long value) {
        return String.format(Locale.US, "%,d", value);
    }

    private static String gp(long value) {
        return number(value) + " GP";
    }
}
