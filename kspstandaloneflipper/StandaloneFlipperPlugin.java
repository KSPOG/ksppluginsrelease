package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import com.google.inject.Inject;
import com.google.inject.Provides;

import net.runelite.client.config.ConfigManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.overlay.OverlayManager;

@PluginDescriptor(
        name = "<html>[<font color=#b8f704>KSP</font>] Standalone GE Flipper",
        description = "Independent Wiki market scanner and single-offer flipper",
        tags = {"ge", "flipping", "ksp"},
        authors = {"KSP"},
        version = StandaloneFlipperPlugin.VERSION,
        minClientVersion = "2.6.74",
        enabledByDefault = false,
        isExternal = true)
public final class StandaloneFlipperPlugin extends Plugin {
    public static final String VERSION = "2.0.3";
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

    @Override
    protected void startUp() {
        script.run();
        overlays.add(overlay);
    }

    @Override
    protected void shutDown() {
        script.shutdown();
        overlays.remove(overlay);
    }

    public void prepareHotUnload() {
        try {
            shutDown();
        } finally {
            script.disposeForUnload();
        }
    }
}
