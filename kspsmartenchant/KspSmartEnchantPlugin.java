package net.runelite.client.plugins.microbot.kspsmartenchant;

import com.google.inject.Provides;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.microbot.PluginConstants;
import net.runelite.client.plugins.microbot.kspsupport.KspBreakService;
import net.runelite.client.ui.overlay.OverlayManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.inject.Inject;

@PluginDescriptor(
    name = PluginConstants.KSP + "Smart Enchant",
    description = "Profit-aware progressive jewellery enchanting with automatic banking and GE restocking",
    tags = {"enchant", "magic", "jewellery", "grand exchange", "money making", "profit"},
    authors = {"KSP"},
    version = KspSmartEnchantPlugin.VERSION,
    minClientVersion = "2.6.74",
    enabledByDefault = PluginConstants.DEFAULT_ENABLED,
    isExternal = PluginConstants.IS_EXTERNAL
)
public class KspSmartEnchantPlugin extends Plugin {
    public static final String VERSION="0.0.6";
    private static final Logger LOG=LoggerFactory.getLogger(KspSmartEnchantPlugin.class);
    private final KspBreakService breaks=new KspBreakService();
    @Inject private KspSmartEnchantConfig config;
    @Inject private KspSmartEnchantScript script;
    @Inject private KspSmartEnchantOverlay overlay;
    @Inject private OverlayManager overlays;
    @Provides KspSmartEnchantConfig provideConfig(ConfigManager manager) { return manager.getConfig(KspSmartEnchantConfig.class); }
    KspSmartEnchantScript getScript() { return script; }

    @Override protected void startUp() {
        breaks.start(config); overlays.add(overlay); script.run(config);
        LOG.info("KSP Smart Enchant v{} started",VERSION);
    }

    @Override protected void shutDown() {
        try { script.stopScript(); overlays.remove(overlay); }
        finally { breaks.shutdown(); }
    }

    public void prepareHotUnload() throws Exception { shutDown(); }
}
