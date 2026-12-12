package net.runelite.client.plugins.microbot.kspstandaloneflipper;
import com.google.inject.Inject;
import com.google.inject.Provides;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.microbot.PluginConstants;
import net.runelite.client.ui.overlay.OverlayManager;
@PluginDescriptor(name=PluginConstants.KSP+"Standalone GE Flipper",description="Independent Wiki market scanner and single-offer flipper",tags={"ge","flipping","ksp"},authors={"KSP"},version=StandaloneFlipperPlugin.VERSION,minClientVersion="2.6.16",enabledByDefault=PluginConstants.DEFAULT_ENABLED,isExternal=PluginConstants.IS_EXTERNAL)
public final class StandaloneFlipperPlugin extends Plugin {
    public static final String VERSION="1.0.4";
    @Inject private StandaloneFlipperScript script;
    @Inject private StandaloneFlipperOverlay overlay;
    @Inject private OverlayManager overlays;
    StandaloneFlipperScript getScript(){return script;}
    @Provides StandaloneFlipperConfig provideConfig(ConfigManager manager){return manager.getConfig(StandaloneFlipperConfig.class);}
    @Override protected void startUp(){script.run();overlays.add(overlay);}
    @Override protected void shutDown(){script.shutdown();overlays.remove(overlay);}
    public void prepareHotUnload(){shutDown();}
}
