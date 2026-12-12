package net.runelite.client.plugins.microbot.geflipper;

import com.google.inject.Inject;
import com.google.inject.Provides;
import net.runelite.api.Client;
import net.runelite.api.events.GameTick;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.microbot.PluginConstants;

@PluginDescriptor(
    name = PluginConstants.KSP + "Flipper",
    description = "Follows Flipping Copilot's highlighted Grand Exchange actions",
    tags = {"flip", "flipping", "copilot", "ge", "grand-exchange"},
    authors = {"Choken", "afss0"},
    version = FlipperPlugin.VERSION,
    minClientVersion = "2.6.16",
    enabledByDefault = PluginConstants.DEFAULT_ENABLED,
    isExternal = PluginConstants.IS_EXTERNAL
)
public final class FlipperPlugin extends Plugin
{
    public static final String VERSION = "1.2.86";

    @Inject
    private FlipperScript script;

    @Inject private Client client;
    @Inject private OverlayManager overlayManager;
    @Inject private FlipperOverlay overlay;
    private final FlipperSessionStats stats = new FlipperSessionStats();

    FlipperSessionStats getStats() { return stats; }
    FlipperScript getScript() { return script; }

    @Subscribe
    public void onGameTick(GameTick event)
    {
        if (client.getLocalPlayer() != null)
            stats.observe(client.getLocalPlayer().getName(), client.getGrandExchangeOffers());
    }

    @Provides
    FlipperConfig provideConfig(ConfigManager configManager)
    {
        return configManager.getConfig(FlipperConfig.class);
    }

    @Override
    protected void startUp()
    {
        stats.reset();
        overlayManager.add(overlay);
        script.run();
    }

    @Override
    protected void shutDown()
    {
        overlayManager.remove(overlay);
        script.shutdown();
    }
}
