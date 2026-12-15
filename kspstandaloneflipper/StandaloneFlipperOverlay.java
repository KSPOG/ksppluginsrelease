package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import com.google.inject.Inject;

import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.components.LineComponent;
import net.runelite.client.ui.overlay.components.TitleComponent;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;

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
        panelComponent.setPreferredSize(new Dimension(250, 0));
        title("KSP Standalone GE Flipper", ACCENT);
        title("v" + StandaloneFlipperPlugin.VERSION, Color.LIGHT_GRAY);
        PresentationSnapshot data = script.presentation();
        line("Time running", data.runtime(), Color.WHITE);
        line("Available capital", data.gp(data.capital), Color.WHITE);
        if (script.showSession()) {
            line("Session profit", data.gp(data.sessionNet), !data.verified || data.sessionNet < 0 ? Color.ORANGE : ACCENT);
            line("Profit / hour", data.gp(data.profitPerHour), Color.WHITE);
            line("Session flips", data.count(data.sessionCount), Color.WHITE);
        }
        if (script.showLifetime()) {
            line("Lifetime profit", data.gp(data.lifetimeNet), !data.verified || data.lifetimeNet < 0 ? Color.ORANGE : ACCENT);
        }
        line("GE slots used / free", data.slots(), Color.WHITE);
        line("Recovery holds", data.recoveryHolds(), data.verified ? ACCENT : Color.ORANGE);
        line("Recovery cost", RecoverySnapshot.gp(data.verified && data.recovery.verified ? data.recovery.cost : null), Color.WHITE);
        line("Committed capital", data.gp(data.committed), Color.WHITE);
        line("Managed exposure", data.managedExposure >= 0 ? data.gp(data.managedExposure) : PresentationSnapshot.UNAVAILABLE, Color.WHITE);
        title("Current status", Color.LIGHT_GRAY);
        wrapped(data.status, data.verified ? Color.WHITE : Color.ORANGE);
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

}
