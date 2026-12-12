package net.runelite.client.plugins.microbot.geflipper;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.util.Locale;
import com.google.inject.Inject;
import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.components.LineComponent;
import net.runelite.client.ui.overlay.components.TitleComponent;

public final class FlipperOverlay extends OverlayPanel
{
    private static final Color ACCENT = new Color(184, 247, 4);
    private static final Color LOSS = new Color(255, 100, 100);
    private final FlipperPlugin plugin;
    private final FlipperConfig config;

    @Inject
    FlipperOverlay(FlipperPlugin plugin, FlipperConfig config)
    {
        super(plugin);
        this.plugin = plugin;
        this.config = config;
        setPosition(OverlayPosition.TOP_LEFT);
    }

    @Override
    public Dimension render(Graphics2D graphics)
    {
        if (!config.showOverlay()) return null;
        FlipperSessionStats.Snapshot s = plugin.getStats().snapshot();
        panelComponent.setPreferredSize(new Dimension(275, 0));
        title("KSP GE Flipper", ACCENT);
        title("v" + FlipperPlugin.VERSION, Color.LIGHT_GRAY);
        line("Time running", String.format(Locale.ROOT, "%02d:%02d:%02d",
                s.seconds / 3600, s.seconds / 60 % 60, s.seconds % 60), Color.WHITE);
        title("ACTIVITY", Color.LIGHT_GRAY);
        String status = plugin.getScript().getOverlayStatus();
        if (status != null && !status.isEmpty())
        {
            title(status.length() > 35 ? status.substring(0, 32) + "..." : status, Color.WHITE);
        }
        line("Active GE offers", s.active + " / " + s.capacity, Color.WHITE);
        title("SESSION PROFIT (gross)", Color.LIGHT_GRAY);
        line("Profit", gp(s.margin), profitColor(s.margin));
        line("Profit / PH", s.seconds < 60 ? "Calculating..." : gp(s.perHour()), profitColor(s.perHour()));
        title("TRADE ACTIVITY", Color.LIGHT_GRAY);
        line("Items bought", number(s.bought), Color.WHITE);
        line("Items sold", number(s.sold), Color.WHITE);
        line("Purchase cost", gp(s.purchases), Color.WHITE);
        line("Sale value", gp(s.sales), Color.WHITE);
        if (s.unmatched > 0) line("Unmatched sales", number(s.unmatched), Color.ORANGE);
        return super.render(graphics);
    }

    private void title(String value, Color color)
    {
        panelComponent.getChildren().add(TitleComponent.builder().text(value).color(color).build());
    }

    private void line(String label, String value, Color color)
    {
        panelComponent.getChildren().add(LineComponent.builder().left(label).right(value).rightColor(color).build());
    }

    private static Color profitColor(long value)
    {
        return value > 0 ? ACCENT : value < 0 ? LOSS : Color.WHITE;
    }

    private static String number(long value) { return String.format(Locale.US, "%,d", value); }
    private static String gp(long value) { return number(value) + " GP"; }
}
