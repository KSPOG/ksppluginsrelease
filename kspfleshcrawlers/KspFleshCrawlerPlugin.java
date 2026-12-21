package net.runelite.client.plugins.microbot.kspfleshcrawlers;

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
import java.time.Duration;
import java.time.Instant;

@PluginDescriptor(
        name = PluginConstants.KSP + "Flesh Crawlers",
        description = "Deterministic Stronghold Flesh Crawler trainer with fixed room navigation, combat balancing, looting and food banking.",
        tags = {"ksp", "microbot", "combat", "flesh crawler", "stronghold of security", "training"},
        authors = {"KSP"},
        version = KspFleshCrawlerPlugin.VERSION,
        minClientVersion = "1.9.8",
        enabledByDefault = PluginConstants.DEFAULT_ENABLED,
        isExternal = PluginConstants.IS_EXTERNAL
)
public class KspFleshCrawlerPlugin extends Plugin {
    private final KspBreakService breaks = new KspBreakService();

    public static final String VERSION = "2.0.7";

    @Inject private KspFleshCrawlerConfig config;
    @Inject private KspFleshCrawlerScript script;
    @Inject private KspFleshCrawlerOverlay overlay;
    @Inject private OverlayManager overlayManager;
    private final KspMuleWorkerService muleService = new KspMuleWorkerService("Flesh Crawlers");

    private Instant startedAt;
    private long startXp;

    @Provides
    KspFleshCrawlerConfig provideConfig(ConfigManager configManager) { return configManager.getConfig(KspFleshCrawlerConfig.class); }

    @Override
    protected void startUp() {
        breaks.start(config);
        startedAt = Instant.now();
        startXp = Microbot.isLoggedIn() ? Microbot.getClient().getOverallExperience() : 0L;
        muleService.start(config);
        overlayManager.add(overlay);
        script.run(config);
    }

    @Override
    protected void shutDown() {
        try
        {
            muleService.shutdown();
            script.shutdown();
            overlayManager.remove(overlay);
            startedAt = null;
            startXp = 0L;
        }
        finally
        {
            breaks.shutdown();
        }
    }

    String getRuntimeText() {
        long seconds = getRuntimeSeconds();
        return String.format("%02d:%02d:%02d", seconds / 3600, (seconds % 3600) / 60, seconds % 60);
    }
    long getXpGained() { if (!Microbot.isLoggedIn() || startXp <= 0L) return 0L; return Math.max(0L, Microbot.getClient().getOverallExperience() - startXp); }
    long getXpPerHour() { long seconds = getRuntimeSeconds(); return seconds <= 0 ? 0L : (getXpGained() * 3600L) / seconds; }
    long getKillsPerHour() { long seconds = getRuntimeSeconds(); return seconds <= 0 ? 0L : (script.getKills() * 3600L) / seconds; }
    private long getRuntimeSeconds() { return startedAt == null ? 0L : Math.max(0L, Duration.between(startedAt, Instant.now()).getSeconds()); }
    public void prepareHotUnload() throws Exception
    {
        shutDown();
    }
}
