package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import com.google.inject.Inject;
import com.google.inject.Provides;

import net.runelite.client.config.ConfigManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.microbot.PluginConstants;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import javax.swing.SwingUtilities;

@PluginDescriptor(
        name = PluginConstants.KSP + "Standalone GE Flipper",
        description = "Independent public market scanner and multi-slot flipper",
        tags = {"ge", "flipping", "ksp"},
        authors = {"KSP"},
        version = StandaloneFlipperPlugin.VERSION,
        minClientVersion = "2.6.74",
        enabledByDefault = PluginConstants.DEFAULT_ENABLED,
        isExternal = PluginConstants.IS_EXTERNAL
)
public final class StandaloneFlipperPlugin extends Plugin {
    public static final String VERSION = "4.7.50";
    @Inject private StandaloneFlipperScript script;
    @Inject private StandaloneFlipperOverlay overlay;
    @Inject private OverlayManager overlays;

    StandaloneFlipperScript getScript() {
        return script;
    }

    @Provides
    StandaloneFlipperConfig provideConfig(ConfigManager manager) {
        return manager.getConfig(StandaloneFlipperConfig.class);
    }

    @Inject private ClientToolbar toolbar;
    private StandaloneFlipperPanel panel;
    private NavigationButton navigation;
    private final java.util.concurrent.atomic.AtomicLong uiGeneration =
            new java.util.concurrent.atomic.AtomicLong();

    @Override
    protected void startUp() {
        try {
            script.run();
            overlays.add(overlay);
            long generation = uiGeneration.incrementAndGet();
            onEdt(() -> {
                if (uiGeneration.get() != generation) return;
                removeSidebar();
                try {
                    panel = new StandaloneFlipperPanel(script, script::requestDashboard);
                    navigation = NavigationButton.builder()
                            .tooltip("KSP Standalone GE Flipper")
                            .priority(20)
                            .icon(StandaloneFlipperPanel.icon())
                            .panel(panel)
                            .build();
                    toolbar.addNavigation(navigation);
                    panel.start();
                } catch (RuntimeException failure) {
                    removeSidebar();
                    org.slf4j.LoggerFactory.getLogger(StandaloneFlipperPlugin.class)
                            .warn("Standalone Flipper | sidebar initialization failed", failure);
                }
            });
        } catch (RuntimeException | Error failure) {
            shutDown();
            throw failure;
        }
    }

    private static void onEdt(Runnable task) {
        if (SwingUtilities.isEventDispatchThread()) task.run();
        else SwingUtilities.invokeLater(task);
    }

    private void removeSidebar() {
        if (panel != null) {
            panel.stop();
            panel = null;
        }
        if (navigation != null) {
            toolbar.removeNavigation(navigation);
            navigation = null;
        }
    }

    @Override
    protected void shutDown() {
        uiGeneration.incrementAndGet();
        onEdt(this::removeSidebar);
        try {
            if (script != null) script.shutdown();
        } finally {
            if (overlays != null && overlay != null) overlays.remove(overlay);
        }
    }

    public void prepareHotUnload() {
        try {
            shutDown();
        } finally {
            if (script != null) script.disposeForUnload();
        }
    }
}
