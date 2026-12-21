package net.runelite.client.plugins.microbot.kspseasonalevents;

import com.google.inject.Provides;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import javax.inject.Inject;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.GameTick;
import javax.swing.SwingUtilities;
import net.runelite.api.ChatMessageType;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.microbot.PluginConstants;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.overlay.OverlayManager;

@PluginDescriptor(
        name = PluginConstants.KSP + "Seasonal Events",
        description = "Independent, year-updatable seasonal event workflows",
        tags = {"ksp","holiday","seasonal","halloween","christmas","event","f2p"},
        authors = {"KSP"},
        version = KspSeasonalEventsPlugin.VERSION,
        minClientVersion = "2.6.48",
        enabledByDefault = PluginConstants.DEFAULT_ENABLED,
        isExternal = PluginConstants.IS_EXTERNAL
)
public final class KspSeasonalEventsPlugin extends Plugin {
    public static final String VERSION = "0.3.15";
    @Inject private ClientToolbar toolbar;
    @Inject private ConfigManager configManager;
    @Inject private OverlayManager overlays;
    @Inject private KspSeasonalEventsOverlay overlay;
    @Inject private KspSeasonalEventsConfig config;
    @Inject private KspHalloween2026Script script;
    @Inject private KspChristmas2026Script christmas;
    private KspSeasonalEventsPanel panel;
    private NavigationButton navigation;

    @Provides KspSeasonalEventsConfig provideConfig(ConfigManager manager) {
        return manager.getConfig(KspSeasonalEventsConfig.class);
    }

    @Override protected void startUp() {
        // Migrate the old HALLOWEEN_2026 selection to the reusable slot, keeping progress.
        if ("HALLOWEEN_2026".equals(configManager.getConfiguration(
                "KspSeasonalEvents", "event"))) {
            configManager.setConfiguration("KspSeasonalEvents", "event", "HALLOWEEN");
        }
        script.setCompletionCallback(() -> SwingUtilities.invokeLater(() -> {
            if (script.isActive() && script.getStage() == KspHalloween2026Script.Stage.COMPLETED)
                stopEvent();
        }));
        christmas.setCompletionCallback(() -> SwingUtilities.invokeLater(() -> {
            if (christmas.isActive() && christmas.isCompleted()) stopEvent();
        }));
        // Loading the plugin never starts an event or puts an overlay on screen.
        panel = new KspSeasonalEventsPanel(this, script, christmas);
        navigation = NavigationButton.builder().tooltip("KSP Seasonal Events")
                .priority(10).panel(panel).icon(createIcon()).build();
        toolbar.addNavigation(navigation);
    }

    @Override protected void shutDown() {
        stopEvent();
        if (navigation != null) toolbar.removeNavigation(navigation);
        navigation = null;
        if (panel != null) panel.dispose();
        panel = null;
    }

    KspSeasonalEvent selectedEvent() { return config.event(); }

    void selectEvent(KspSeasonalEvent event) {
        if (!script.isActive() && !christmas.isActive() && event != null)
            configManager.setConfiguration("KspSeasonalEvents", "event", event.name());
    }

    void startEvent(KspChristmas2026Step step) {
        if (script.isActive() || christmas.isActive()) return;
        if (config.event() == KspSeasonalEvent.CHRISTMAS) {
            if (christmas.start(config, step)) overlays.add(overlay);
        } else if (config.event() == KspSeasonalEvent.HALLOWEEN && script.start(config)) {
            overlays.add(overlay);
        }
    }

    void togglePause() {
        if (christmas.isActive()) christmas.setPaused(!christmas.isPaused());
        else if (script.isActive()) script.setPaused(!script.isPaused());
    }

    void stopEvent() {
        if (christmas.isActive()) christmas.shutdown();
        else if (script.isActive() || config.event() == KspSeasonalEvent.HALLOWEEN) script.shutdown();
        overlays.remove(overlay);
    }

    // Completion is also checked on game ticks, so it fires while paused.
    @Subscribe public void onGameTick(GameTick event) {
        if (script.isActive()) script.checkForEventComplete();
    }

    @Subscribe public void onChatMessage(ChatMessage event) {
        if (event == null || !script.isActive()) return;
        // Public, clan and private chat are not evidence of game objectives.
        ChatMessageType type = event.getType();
        if (type == ChatMessageType.GAMEMESSAGE || type == ChatMessageType.SPAM
                || type == ChatMessageType.ENGINE || type == ChatMessageType.MESBOX)
            script.onChatMessage(event.getMessage());
    }

    public void prepareHotUnload() { shutDown(); }

    private static BufferedImage createIcon() {
        BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        try {
            g.setColor(new Color(241, 139, 51));
            g.fillOval(2, 4, 12, 10);
            g.setColor(new Color(59, 106, 54));
            g.fillRect(7, 2, 2, 4);
            g.setColor(Color.BLACK);
            g.fillOval(5, 8, 2, 2);
            g.fillOval(10, 8, 2, 2);
            g.drawLine(6, 11, 10, 11);
        } finally {
            g.dispose();
        }
        return image;
    }
}
