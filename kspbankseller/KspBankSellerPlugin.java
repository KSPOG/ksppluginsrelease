package net.runelite.client.plugins.microbot.kspbankseller;

import com.google.inject.Provides;
import java.nio.file.Paths;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.microbot.PluginConstants;
import net.runelite.client.ui.overlay.OverlayManager;

@PluginDescriptor(
        name = PluginConstants.KSP + "Bank Seller",
        description = "Automatically sells eligible bank items on the Grand Exchange using Flipping Copilot public market data",
        tags = {"bank", "seller", "ge", "copilot", "f2p", "members", "microbot", "ksp"},
        authors = {"KSP"},
        version = KspBankSellerPlugin.VERSION,
        minClientVersion = "2.6.74",
        enabledByDefault = PluginConstants.DEFAULT_ENABLED,
        isExternal = PluginConstants.IS_EXTERNAL
)
public final class KspBankSellerPlugin extends Plugin {
    public static final String VERSION = "0.0.10";

    @Inject private Client client;
    @Inject private ClientThread clientThread;
    @Inject private BankSellerConfig config;
    @Inject private OverlayManager overlays;
    @Inject private BankSellerOverlay overlay;
    private volatile BankSellerEngine engine;
    private ScheduledExecutorService worker;

    @Provides BankSellerConfig provideConfig(ConfigManager manager) {
        return manager.getConfig(BankSellerConfig.class);
    }

    @Override protected void startUp() {
        BankSellerEngine next = new BankSellerEngine(config, new BankSellerClient(client, clientThread),
                new SaleJournal(Paths.get(System.getProperty("user.home"), ".runelite", "ksp-bank-seller", "pending.properties")));
        engine = next;
        worker = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "ksp-bank-seller"); t.setDaemon(true); return t;
        });
        try {
            overlays.add(overlay);
            worker.scheduleWithFixedDelay(next::tick, 0, 800, TimeUnit.MILLISECONDS);
        } catch (RuntimeException | Error failure) { shutDown(); throw failure; }
    }

    @Override protected void shutDown() {
        BankSellerEngine old = engine;
        engine = null;
        if (old != null) old.close();
        ScheduledExecutorService stopped = worker;
        worker = null;
        if (stopped != null) stopped.shutdownNow();
        if (old != null) {
            // Do not block the client thread while an interrupted worker may be awaiting a client snapshot.
            Thread cleanup = new Thread(() -> {
                try {
                    if (stopped != null) while (!stopped.awaitTermination(1, TimeUnit.SECONDS)) { /* wait */ }
                    old.releaseJournal();
                } catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
            }, "ksp-bank-seller-cleanup");
            cleanup.setDaemon(true);
            cleanup.start();
        }
        overlays.remove(overlay);
    }

    public void prepareHotUnload() { shutDown(); }

    BankSellerEngine.Display display() {
        BankSellerEngine current = engine;
        return current == null ? null : current.display();
    }
}
