package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import com.google.inject.Inject;
import com.google.inject.Provides;

import net.runelite.client.config.ConfigManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.overlay.OverlayManager;

@PluginDescriptor(
        name = "<html>[<font color=#b8f704>KSP</font>] Standalone GE Flipper",
        description = "Independent Wiki market scanner and multi-slot flipper",
        tags = {"ge", "flipping", "ksp"},
        authors = {"KSP"},
        version = StandaloneFlipperPlugin.VERSION,
        minClientVersion = "2.6.74",
        enabledByDefault = false,
        isExternal = true)
public final class StandaloneFlipperPlugin extends Plugin {
    public static final String VERSION = "4.6.12";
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
        try {
            script.run();
            overlays.add(overlay);
        } catch (RuntimeException | Error failure) {
            script.shutdown();
            throw failure;
        }
    }

    @Override
    protected void shutDown() {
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
