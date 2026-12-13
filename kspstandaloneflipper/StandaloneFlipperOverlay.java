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
        panelComponent.setPreferredSize(new Dimension(225, 0));
        title("KSP Standalone GE Flipper", ACCENT);
        long seconds = script.runtimeSeconds();
        line("Time running", String.format(Locale.ROOT, "%02d:%02d:%02d",
                seconds / 3600, seconds / 60 % 60, seconds % 60), Color.WHITE);
        boolean verified = script.availableCoins() >= 0 && script.presentationVerified();
        if (script.showSession()) {
            History.Stats session = script.session;
            line("Session profit", verified ? gp(session.net) : "Unavailable", !verified || session.net < 0 ? Color.ORANGE : ACCENT);
            line("Profit / hour", verified ? gp(session.perHour(seconds)) : "Unavailable", Color.WHITE);
        }
        line("GE slots used / free", verified ? script.occupiedSlots() + " / " + script.freeSlots() : "Unavailable", Color.WHITE);
        line("Recovery holds", verified ? Integer.toString(script.book.parked()) : "Unavailable", ACCENT);
        wrapped(script.presentationStatus(), verified ? Color.WHITE : Color.ORANGE);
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
