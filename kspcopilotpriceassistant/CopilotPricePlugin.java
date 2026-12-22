package net.runelite.client.plugins.microbot.kspcopilotpriceassistant;

import net.runelite.client.plugins.microbot.kspsupport.KspGePrices;

import com.google.inject.Provides;
import java.awt.event.KeyEvent;
import java.time.Instant;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.events.ClientTick;
import net.runelite.api.events.GameStateChanged;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.config.Keybind;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.game.ItemManager;
import net.runelite.client.input.KeyListener;
import net.runelite.client.input.KeyManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.microbot.PluginConstants;
import net.runelite.client.ui.overlay.OverlayManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@PluginDescriptor(
        name = PluginConstants.KSP + "Price Suggestor",
        description = "Manual Grand Exchange price suggestions from Flipping Copilot's public market data",
        tags = {"ksp", "ge", "copilot", "prices", "members", "f2p"},
        authors = {"KSP"},
        version = CopilotPricePlugin.VERSION,
        minClientVersion = "2.6.74",
        enabledByDefault = PluginConstants.DEFAULT_ENABLED,
        isExternal = PluginConstants.IS_EXTERNAL
)
public final class CopilotPricePlugin extends Plugin {
    public static final String VERSION = "0.0.5";
    private static final Logger LOG = LoggerFactory.getLogger(CopilotPricePlugin.class);

    @Inject private Client client;
    @Inject private ClientThread clientThread;
    @Inject private ItemManager items;
    @Inject private CopilotPriceConfig config;
    @Inject private OverlayManager overlays;
    @Inject private CopilotPriceOverlay overlay;
    @Inject private KeyManager keys;

    private volatile Session session;
    private volatile Display display = Display.EMPTY;

    @Provides
    CopilotPriceConfig provideConfig(ConfigManager manager) {
        return manager.getConfig(CopilotPriceConfig.class);
    }

    private static final class Session {
        final GeOfferReader reader;
        final CopilotPriceFeed feed = new CopilotPriceFeed();
        final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread thread = new Thread(r, "ksp-copilot-price-feed");
            thread.setDaemon(true);
            return thread;
        });
        volatile boolean feedWanted;
        Session(GeOfferReader reader) { this.reader = reader; }
        void close() {
            feedWanted = false;
            worker.shutdownNow();
            feed.close();
        }
    }

    static final class Display {
        static final Display EMPTY = new Display(null, null, -1, "Select a GE item", false);
        final OfferContext context;
        final PriceQuote quote;
        final long connection;
        final String status;
        final boolean geOpen, priceFitsPrompt;

        Display(OfferContext context, PriceQuote quote, long connection, String status, boolean geOpen) {
            this(context, quote, connection, status, geOpen, true);
        }

        Display(OfferContext context, PriceQuote quote, long connection, String status, boolean geOpen, boolean priceFitsPrompt) {
            this.context = context;
            this.quote = quote;
            this.connection = connection;
            this.status = status;
            this.geOpen = geOpen;
            this.priceFitsPrompt = priceFitsPrompt;
        }

        boolean canFill() { return context != null && context.pricePrompt && quote != null && priceFitsPrompt; }
    }

    Display display() { return display; }

    @Override protected void startUp() {
        Session next = new Session(new GeOfferReader(client, items));
        session = next;
        try {
            keys.registerKeyListener(hotkey);
            overlays.add(overlay);
            next.worker.scheduleWithFixedDelay(() -> {
                if (session != next) return;
                try { next.feed.tick(next.feedWanted); }
                catch (RuntimeException error) { LOG.warn("Copilot price feed tick failed", error); }
            }, 0, 1, TimeUnit.SECONDS);
        } catch (RuntimeException | Error failure) {
            shutDown();
            throw failure;
        }
    }

    @Override protected void shutDown() {
        Session old = session;
        session = null;
        display = Display.EMPTY;
        keys.unregisterKeyListener(hotkey);
        hotkey.reset();
        overlays.remove(overlay);
        if (old != null) old.close();
    }

    public void prepareHotUnload() { shutDown(); }

    @Subscribe public void onGameStateChanged(GameStateChanged event) {
        display = Display.EMPTY;
        Session current = session;
        if (current != null) current.feedWanted = false;
    }

    @Subscribe public void onClientTick(ClientTick event) {
        Session current = session;
        if (current == null) return;
        try {
            Display next = getDisplay(current);
            if (session == current) display = next;
        } catch (RuntimeException failure) {
            current.feedWanted = false;
            if (session == current) display = Display.EMPTY;
        }
    }

    private Display getDisplay(Session current) {
        boolean open = current.reader.geOpen();
        boolean supported = open && current.reader.supportedWorld();
        KspGePrices.PriceSource selected=KspGePrices.selected(config.priceSource());
        boolean enabled = !selected.usesCopilot() || config.publicFeedEnabled();
        current.feedWanted = supported && enabled && selected.usesCopilot();
        if (!open) return Display.EMPTY;
        if (!supported) return new Display(null, null, -1, "Unsupported market", true);
        OfferContext context = current.reader.read();
        if (context == null) return new Display(null, null, -1, "Select a GE item", true);
        if (!context.eligible()) return new Display(context, null, -1, "Members item on F2P world", true);
        if (!enabled) return new Display(context, null, -1, "Enable public data in settings", true);
        long now = Instant.now().getEpochSecond();
        CopilotPriceFeed.View view = selected.usesCopilot()?current.feed.current(now):null;
        CopilotMarketProtocol.Price price = view==null?null:view.snapshot.prices.get(context.itemId);
        PriceQuote quote = PriceQuote.from(price, now, config.maxPriceAgeMinutes(),
                config.pricingMode() == CopilotPriceConfig.PricingMode.QUICK_TRADE);
        long connection=view==null?-2:view.connection;
        String source="Live public market data";
        if (selected.usesReference()) {
            KspGePrices.Quote guide=KspGePrices.referenceQuote(context.itemId,60L*config.maxPriceAgeMinutes(),selected);
            if (guide!=null) { quote=PriceQuote.guide(guide.buy); connection=-3; source=selected+" (estimate)"; }
        }
        if (quote==null && selected.usesWiki()) {
            KspGePrices.Quote fallback=KspGePrices.wikiQuote(context.itemId,60L*config.maxPriceAgeMinutes());
            if (fallback!=null) {
                quote=PriceQuote.from(new CopilotMarketProtocol.Price(fallback.sell,fallback.buy,fallback.sellTime,fallback.buyTime),
                    now,config.maxPriceAgeMinutes(),config.pricingMode()==CopilotPriceConfig.PricingMode.QUICK_TRADE);
                connection=-2; source=selected==KspGePrices.PriceSource.OSRS_WIKI?"OSRS Wiki":"OSRS Wiki fallback";
            }
        }
        if (quote==null) return new Display(context,null,connection,"Waiting for " + selected + " quote",true);
        boolean fits = !context.pricePrompt || current.reader.supportsCurrentPrice(quote.forSide(context.sell));
        return new Display(context, quote, connection, fits ? source : "Price exceeds prompt range", true, fits);
    }

    private void fill(Session expectedSession, Display requested) {
        if (session != expectedSession || !(!KspGePrices.selected(config.priceSource()).usesCopilot() || config.publicFeedEnabled()) || !requested.canFill()) return;
        Display live = getDisplay(expectedSession);
        if (!live.canFill() || live.connection != requested.connection || !requested.context.canFill(live.context)) return;
        long requestedPrice = requested.quote.forSide(requested.context.sell);
        if (requestedPrice != live.quote.forSide(live.context.sell)) return;
        if (session == expectedSession) expectedSession.reader.fill(requested.context, requestedPrice);
    }

    // Only capture keys while the verified price prompt and a fresh quote are visible.
    // Avoid stealing normal chat or quantity input and suppress held-key repeats.
    private final PriceHotkey hotkey = new PriceHotkey();

    private final class PriceHotkey implements KeyListener {
        private int held = KeyEvent.VK_UNDEFINED;
        private boolean consumeTyped;

        @Override public synchronized void keyPressed(KeyEvent event) {
            consumeTyped = false;
            if (event.isConsumed()) return;
            if (held != KeyEvent.VK_UNDEFINED) {
                if (held == event.getKeyCode() && display.canFill()) { consumeTyped = true; event.consume(); }
                return;
            }
            Session current = session;
            Display requested = display;
            Keybind binding = config.fillPriceHotkey();
            if (current == null || !requested.canFill() || binding == null || binding.equals(Keybind.NOT_SET)
                    || Keybind.getModifierForKeyCode(event.getKeyCode()) != null || !binding.matches(event)) return;
            held = event.getKeyCode();
            consumeTyped = true;
            event.consume();
            clientThread.invokeLater(() -> {
                try { fill(current, requested); }
                catch (RuntimeException failure) { LOG.warn("Copilot price entry refused", failure); }
            });
        }

        @Override public synchronized void keyTyped(KeyEvent event) {
            if (consumeTyped) { event.consume(); consumeTyped = false; }
        }

        @Override public synchronized void keyReleased(KeyEvent event) {
            if (event.getKeyCode() == held) reset();
        }

        @Override public void focusLost() { reset(); }
        synchronized void reset() { held = KeyEvent.VK_UNDEFINED; consumeTyped = false; }
    }
}
