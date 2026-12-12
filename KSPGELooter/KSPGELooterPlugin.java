package net.runelite.client.plugins.microbot.KSPGELooter;

import net.runelite.client.plugins.microbot.kspsupport.KspBreakService;
import com.google.inject.Provides;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.PluginConstants;
import net.runelite.client.plugins.microbot.kspmule.KspMuleWorkerService;
import net.runelite.client.ui.overlay.OverlayManager;

import javax.inject.Inject;

@PluginDescriptor(
        name = PluginConstants.KSP + "GE Looter",
        description = "Value-based Grand Exchange looter with optional profitable High Alchemy",
        tags = {"looter", "loot", "ge", "alchemy", "microbot", "ksp"},
        version = KSPGELooterPlugin.VERSION,
        minClientVersion = "0.0.3",
        enabledByDefault = PluginConstants.DEFAULT_ENABLED,
        isExternal = PluginConstants.IS_EXTERNAL
)
public class KSPGELooterPlugin extends Plugin
{
    private final KspBreakService breaks = new KspBreakService();

    public static final String VERSION = "0.1.28";

    @Inject private KSPGELooterConfig config;
    @Inject private KSPGELooterScript script;
    @Inject private KSPGELooterOverlay overlay;
    @Inject private OverlayManager overlayManager;
    @Inject private net.runelite.client.plugins.PluginManager pluginManager;
    private KSPGELooterPriorityPlugins priorityPlugins;
    private final KspMuleWorkerService muleService = new KspMuleWorkerService("GE Looter");

    @Provides
    KSPGELooterConfig provideConfig(ConfigManager configManager)
    {
        return configManager.getConfig(KSPGELooterConfig.class);
    }

    @Override
    protected void startUp()
    {
        // GE Looter owns its break schedule, including when Do Breaks is off.
        stopStandaloneBreakHandler("net.runelite.client.plugins.microbot.breakhandler.BreakHandlerPlugin");
        stopStandaloneBreakHandler("net.runelite.client.plugins.microbot.breakhandler.breakhandlerv2.BreakHandlerV2Plugin");
        breaks.start(config);
        muleService.start(config);
        overlayManager.add(overlay);
        priorityPlugins = new KSPGELooterPriorityPlugins(pluginManager, this);
        script.setPriorityPlugins(priorityPlugins);
        script.run(config);
    }

    private static void stopStandaloneBreakHandler(String className)
    {
        Plugin plugin = Microbot.getPlugin(className);
        if (plugin != null && Microbot.isPluginEnabled(plugin))
        {
            Microbot.stopPlugin(plugin);
        }
    }

    @Override
    protected void shutDown()
    {
        try
        {
            muleService.shutdown();
            script.shutdown();
            if (priorityPlugins != null) priorityPlugins.release();
            overlayManager.remove(overlay);
        }
        finally
        {
            breaks.shutdown();
        }
    }
    public void prepareHotUnload() throws Exception
    {
        shutDown();
    }
}
