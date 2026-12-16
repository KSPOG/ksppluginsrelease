package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import com.google.inject.Inject;

import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.GrandExchangeOffer;
import net.runelite.api.GrandExchangeOfferState;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.MenuAction;
import net.runelite.api.WorldType;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.config.ConfigProfile;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.Script;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.bank.enums.BankLocation;
import net.runelite.client.plugins.microbot.util.player.Rs2Pvp;
import net.runelite.client.plugins.microbot.util.combat.Rs2Combat;
import net.runelite.client.plugins.microbot.util.grandexchange.GrandExchangeAction;
import net.runelite.client.plugins.microbot.util.grandexchange.GrandExchangeRequest;
import net.runelite.client.plugins.microbot.util.grandexchange.GrandExchangeSlots;
import net.runelite.client.plugins.microbot.util.grandexchange.Rs2GrandExchange;
import net.runelite.client.plugins.microbot.util.menu.NewMenuEntry;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.security.LoginIndex;
import net.runelite.client.plugins.microbot.util.security.LoginLockout;
import net.runelite.client.plugins.microbot.util.security.LoginManager;
import net.runelite.client.plugins.microbot.util.widget.Rs2Widget;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.concurrent.TimeUnit;

public final class StandaloneFlipperScript extends Script {
    private static final Logger LOG = LoggerFactory.getLogger(StandaloneFlipperScript.class);
    private final Client client;
    private final StandaloneFlipperConfig config;
    private volatile StandaloneFlipperMarket market;
    private OfferRecovery returningOffer = new OfferRecovery();
    private ReceiptRecovery lateReceipt = new ReceiptRecovery();
    private RebidLedger refunds = new RebidLedger();
    private final Map<String, Long> retryAfter = new HashMap<>();
    private int cursor;
    volatile SlotBook book = SlotBook.EMPTY;
    private final AutomaticReview automaticReview = new AutomaticReview();
    volatile int capacity;

    private final Map<Integer, Long> cooldown = new HashMap<>();
    // KspRuntimeDebugMonitor reads simple operational fields by name.
    private volatile String status = "Starting",
            transactionState = "Idle",
            marketState = "Starting";
    volatile MarketScan scan = MarketScan.EMPTY;
    private final Map<String, OfferTiming.Comparison> comparisons = new HashMap<>();
    private long nextComparison;
    private volatile long startedAt;
    private volatile int availableCoins, occupiedSlots;
    private long nextDashboard, nextTable, nextDecisions;
    private long nextStatusLog, nextScanLog, nextErrorLog;
    private String previousStatus = "";

    long runtimeSeconds() {
        return ClientSession.elapsedSeconds();
    }

    long pluginInstanceSeconds() {
        long start = startedAt;
        return start == 0
                ? 0
                : TimeUnit.NANOSECONDS.toSeconds(Math.max(0, System.nanoTime() - start));
    }

    int availableCoins() {
        return availableCoins;
    }

    int occupiedSlots() {
        return occupiedSlots;
    }

    boolean current(MarketScan.Entry entry) {
        StandaloneFlipperMarket feed = market;
        if (entry == null || feed == null || !running || !feed.current(entry.quote)) return false;
        long now = System.currentTimeMillis() / 1000;
        int age = policy(book).rules(entry.quote).age;
        return StandaloneFlipperStrategy.fresh(entry.quote.lowTime, now, age)
                && StandaloneFlipperStrategy.fresh(entry.quote.highTime, now, age);
    }

    String marketStatus() {
        StandaloneFlipperMarket feed = market;
        return feed == null ? marketState : feed.status();
    }

    long marketAgeSeconds() {
        StandaloneFlipperMarket feed = market;
        return feed == null ? -1 : feed.ageSeconds();
    }

    boolean executionEnabled() {
        return config.execute();
    }

    private void report(String value) {
        report(value, 0);
    }

    private void report(String value, long checkAt) {
        if (!running) return;
        nextLogoutCheck = checkAt;
        status = value;
        if (!value.equals(previousStatus)) {
            String severity = value.toLowerCase(Locale.ROOT).matches(".*(error|failed|blocked|review).*")
                    ? "WARN" : "INFO";
            ActivityLog.record("STATUS", severity, value, active == null ? 0 : active.item);
        }
        publishPresentation();
        long now = System.currentTimeMillis();
        if (!value.equals(previousStatus) || now >= nextStatusLog) {
            LOG.info(
                    "Standalone Flipper | status={} mode={} itemId={} quantity={} occupiedSlots={}"
                            + " coins={} transaction={} market={}",
                    value,
                    config.execute() ? "AUTO" : "SCAN",
                    active == null ? 0 : active.item,
                    active == null ? 0 : active.requested,
                    occupiedSlots,
                    availableCoins,
                    transactionState,
                    marketState);
            previousStatus = value;
            nextStatusLog = now + 30000;
        }
    }

    @Inject
    StandaloneFlipperScript(Client client, StandaloneFlipperConfig config) {
        this.client = client;
        this.config = config;
    }

    String status() {
        long deadline = nextLogoutCheck;
        if (deadline == 0 || !config.smartWaiting() || !config.execute()) return status;
        long now = System.currentTimeMillis();
        return status + (now >= deadline ? " - logout check due"
                : " - next logout check " + SessionPolicy.countdown(deadline, now));
    }

    private final SessionPolicy.Workers workers = new SessionPolicy.Workers();

    public synchronized boolean run() {
        long ticket = workers.start();
        if (ticket == 0) return false;
        currentTicket = ticket;
        retryStart = 0;
        try {
            mainScheduledFuture =
                    scheduledExecutorService.scheduleWithFixedDelay(
                            () -> tick(ticket), 0, 1000, TimeUnit.MILLISECONDS);
            return true;
        } catch (RuntimeException failure) {
            workers.stop();
            throw failure;
        }
    }

    private void tick(long ticket) {
        if (!workers.enter(ticket)) return;
        try {
            synchronized (this) {
                if (ticket != currentTicket) return;
                if (!running) {
                    if (retryStart != 0 && System.nanoTime() - retryStart < 0) return;
                    try {
                        initialize();
                        retryStart = 0;
                    } catch (RuntimeException failure) {
                        running = false;
                        if (market != null) market.close();
                        retryStart = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
                        status = "Initialization failed - retry in 30s";
                        presentationVerified = false;
                        presentation = PresentationSnapshot.unavailable(runtimeSeconds(), status);
                        ActivityLog.record("ERROR", "ERROR",
                                "Initialization failed: " + failure.getClass().getSimpleName(), 0);
                        LOG.warn("Standalone Flipper | initialization failed", failure);
                        return;
                    }
                }
            }
            long cpu = cpuTime();
            long start = System.nanoTime();
            FeedHealth health = market.health;
            health.tickStarted(start);
            try {
                safeTick();
            } finally {
                health.tickFinished();
            }
            long elapsed = System.nanoTime() - start;
            if (cpu >= 0) cpuNanos += Math.max(0, cpuTime() - cpu);
            ticks++;
            tickNanos += elapsed;
            worstTick = Math.max(worstTick, elapsed);
        } finally {
            synchronized (this) {
                workers.leave();
                if (currentTicket == 0) releaseFeed();
            }
        }
    }

    private static long cpuTime() {
        try {
            var threads = java.lang.management.ManagementFactory.getThreadMXBean();
            return threads.isCurrentThreadCpuTimeSupported() ? threads.getCurrentThreadCpuTime() : -1;
        } catch (RuntimeException | LinkageError unavailable) {
            return -1;
        }
    }

    private long currentTicket, cpuNanos, retryStart;

    private void initialize() {
        running = true;
        research = new Research();
        entryBlocker = "";
        ticks = tickNanos = worstTick = cpuNanos = 0;
        scan = MarketScan.EMPTY;
        nextDashboard = nextTable = nextDecisions = 0;
        transactionState = "Idle";
        marketState = "Starting";
        sessionStart = ClientSession.startedAtMillis();
        journal = null;
        account = null;
        active = null;
        blocked = false;
        refunds.clear();
        cursor = 0;
        retryAfter.clear();
        returningOffer.clear();
        lateReceipt = new ReceiptRecovery();
        trades = new LinkedHashMap<>();
        cooldown.clear();
        limits = new BuyLimits();
        growth = "";
        ranking = new Ranking(Collections.emptyList());
        execution = new ExecutionModel(Collections.emptyList(), 0);
        comparisons.clear();
        nextComparison = 0;
        rest.clear();
        nextAction = onlineSince = bankDeadline = nextLogoutCheck = departureSession = 0;
        exchangeReturn.clear();
        nearIdle = false;
        offlineReason = "Waiting for login";
        transfer = null;
        orphan = null;
        reviewSchedule.clear();
        inspectedStock.clear();
        reviewReportAt.clear();
        funded = closingBank = showing = dashboardManuallyOpened = false;
        dashboardRequested.set(false);
        presentationVerified = false;
        snapshotFailure = "Client snapshot not yet requested";
        presentation = PresentationSnapshot.unavailable(runtimeSeconds(), presentationStatus());
        access = new ExchangeAccess();
        withdrawing = null;
        stockVisible = false;
        nextStock = 0;
        funding.reset();
        bankReceipts.clear();
        confirmedFunding = 0;
        openingEpoch = closedBankEpoch = -1;
        automaticReview.reset();
        sessionAction = "Monitoring";
        book = SlotBook.EMPTY;
        session = lifetime = new History.Stats(Collections.emptyList(), 0);
        availableCoins = -1;
        bankCoins = -1;
        journalStatus = "Waiting for account";
        resultsChanged = true;
        recoveryStatus = "Waiting for account";
        startedAt = System.nanoTime();
        previousStatus = "";
        nextStatusLog = nextScanLog = nextErrorLog = 0;
        report("Starting market worker");
        LOG.info("Standalone Flipper | worker identity={}", System.identityHashCode(this));
        LOG.info(
                "Standalone Flipper v{} startup | automatic={} profile={} stored settings |"
                        + " execute={} budget={} minMargin={} minVolume={} maxQuantity={}"
                        + " allowMembers={} excludedIds={}",
                StandaloneFlipperPlugin.VERSION,
                config.automatic(),
                config.riskProfile(),
                config.execute(),
                config.budget(),
                config.minMargin(),
                config.minVolume(),
                config.maxQuantity(),
                config.allowMembers(),
                config.excludedIds());
        LOG.info(
                "Standalone Flipper | stored bankFunding={} reserve={} cancelStale={} staleMin={}"
                        + " smartWaiting={} onlineMin={} restMin={}",
                config.fundFromBank(),
                config.reserve(),
                config.abortStale(),
                config.staleMinutes(),
                config.smartWaiting(),
                config.waitMinutes(),
                config.restMinutes());
        market = new StandaloneFlipperMarket();
        market.priceSource = config::priceSource;
        market.paperEnabled = config::automaticPaperTrading;
        market.start();
    }

    private BuyLimits limits = new BuyLimits();
    volatile String growth = "";
    private volatile Ranking ranking = new Ranking(Collections.emptyList());

    private final History history = new History();
    private final java.util.concurrent.atomic.AtomicBoolean dashboardRequested =
            new java.util.concurrent.atomic.AtomicBoolean();

    void requestDashboard() {
        dashboardRequested.set(true);
    }
    private Research research = new Research();
    private long ticks, tickNanos, worstTick;
    private Map<String, Trade> trades = new LinkedHashMap<>();
    private StandaloneFlipperJournal journal;
    private Properties last = new Properties();
    private Trade active;
    private String account;
    private long nextAction, sessionStart;
    private volatile boolean running;
    private boolean blocked, showing, dashboardManuallyOpened;
    private Set<Integer> occupiedItemIds = Collections.emptySet();
    private Set<Integer> inventoryIds = Collections.emptySet();
    private volatile int freeSlots, ownedSlots;
    volatile long bankCoins = -1;

    volatile History.Stats session = new History.Stats(Collections.emptyList(), 0),
            lifetime = session;
    private volatile String recoveryStatus = "Waiting for account";

    String recoveryStatus() {
        return recoveryStatus;
    }

    int freeSlots() {
        return freeSlots;
    }

    int ownedSlots() {
        return ownedSlots;
    }

    String drawdown() {
        return ranking.drawdownLabel();
    }

    int capital() {
        return policy(book).cash;
    }

    String entryBlocker() {
        return entryBlocker;
    }

    private volatile String entryBlocker = "";

    private void updateEntryBlocker() {
        AdaptivePolicy p = policy(book);
        String reason = research.paused() ? research.limitStatus() : p.cash == 0 ? p.capitalReason() : "";
        if (!reason.equals(entryBlocker)) {
            LOG.info("Standalone Flipper | capital={} inventory={} reserve={} budget={} exposure={} slots={} reason={}",
                    p.cash, availableCoins, p.reserve, p.budget, book.riskExposure, freeSlots,
                    reason.isEmpty() ? "Capital available" : reason);
            entryBlocker = reason;
        }
    }

    private AdaptivePolicy policy(SlotBook positions) {
        StandaloneFlipperMarket feed = market;
        return new AdaptivePolicy(config, positions, availableCoins, ranking, System.currentTimeMillis(),
                feed == null ? RiskModel.EMPTY : activeRisk(feed));
    }

    private RiskModel activeRisk(StandaloneFlipperMarket feed) {
        return feed.risk.forWorld(capacity == 8 && config.allowMembers());
    }

    private int staleMinutes(Trade t) {
        return threshold(policy(book), t, System.currentTimeMillis());
    }

    private OfferTiming.Comparison comparison(Trade t, long now) {
        OfferTiming.Comparison c = comparisons.get(t.id);
        if (c == null || c.updated != t.updated || !OfferTiming.comparable(t, now)
                || now < c.time || now - c.time >= 60000 || !market.current(c.original)
                || (c.alternative != null && !current(c.alternative))) return null;
        int age = policy(book).rules(c.original).age;
        if (!StandaloneFlipperStrategy.fresh(c.original.lowTime, now / 1000, age)
                || !StandaloneFlipperStrategy.fresh(c.original.highTime, now / 1000, age)) return null;
        return c;
    }

    private int threshold(AdaptivePolicy p, Trade t, long now) {
        OfferTiming.Comparison c = comparison(t, now);
        boolean better = c != null && c.better();
        var quote = market.quote(t.item);
        int minutes = p.stale(t, quote, now, better);
        return p.intelligence.timing ? execution.timing(t, quote, now, p, minutes, better) : minutes;
    }

    private void compareOpportunity(View v, long now) {
        if (now < nextComparison || !book.stable(v)) return;
        nextComparison = now + 6000;
        for (Trade t : book.open) {
            if (!OfferTiming.comparable(t, now) || comparison(t, now) != null) continue;
            StandaloneFlipperMarket.Quote q = market.quote(t.item);
            if (q == null) continue;
            int age = policy(book).rules(q).age;
            if (!StandaloneFlipperStrategy.fresh(q.lowTime, now / 1000, age)
                    || !StandaloneFlipperStrategy.fresh(q.highTime, now / 1000, age)) continue;
            // Evaluate only the bid's locked GP. Do not expose simulated cash to submission.
            long released = SlotBook.exposure(t);
            if (released <= 0 || released > Integer.MAX_VALUE) continue;
            java.util.List<Trade> others = new ArrayList<>(book.open);
            others.remove(t);
            AdaptivePolicy hypothetical = new AdaptivePolicy(config, new SlotBook(others),
                    availableCoins + released, ranking, now, activeRisk(market));
            MarketScan.Entry alternative = choose(now, book, hypothetical, (int) released);
            ResearchSignal signal = ResearchSignal.evaluate(
                    market.automated.snapshot.profiles.get(q.id), q, now, hypothetical).live(hypothetical.intelligence);
            comparisons.put(t.id, new OfferTiming.Comparison(now, t, q, alternative, ranking, signal));
            return;
        }
    }

    private int fundingCap() {
        return config.itemCap() > 0
                ? (int) Math.min(Integer.MAX_VALUE, (long) config.itemCap() * freeSlots)
                : 0;
    }

    boolean showSession() {
        return config.showSession();
    }

    boolean showLifetime() {
        return config.showLifetime();
    }

    private volatile int closedBankEpoch = -1;

    static final class View {
        int bankEpoch;
        boolean freshBank, historyOpen;
        final Set<Integer> historyItems = new HashSet<>();
        int world;
        boolean nearIdle, travelSafe;
        int distance;
        String name;
        int capacity, spaces, tradeable;
        long coins, bank = -1;
        Map<Integer, Long> bankItems = new HashMap<>();
        Map<Integer, Integer> inventory = new HashMap<>();
        Map<Integer, Trade.Offer> offers = new HashMap<>();
        Set<Integer> occupied = new HashSet<>();

        int freeSlots() {
            int free = capacity;
            for (int slot : offers.keySet()) if (slot >= 0 && slot < capacity) free--;
            return free;
        }
    }

    private volatile PresentationSnapshot presentation = PresentationSnapshot.unavailable(0, "Awaiting verified account data");

    PresentationSnapshot presentation() {
        return presentation;
    }

    private synchronized void publishPresentation() {
        if (!running || !presentationVerified || availableCoins < 0) {
            presentation = PresentationSnapshot.unavailable(runtimeSeconds(), presentationStatus());
            return;
        }
        long seconds = runtimeSeconds();
        SlotBook positions = book;
        History.Stats current = session;
        java.util.List<String> rows = new java.util.ArrayList<>();
        for (Trade trade : positions.open) {
            rows.add(trade.name + " - " + (trade.recoveryHold() ? "HOLD" : trade.phase.name())
                    + "\nRequested / bought / sold: " + trade.requested + " / " + trade.purchased + " / " + trade.sold);
        }
        presentation = new PresentationSnapshot(true, seconds, availableCoins, capital(), positions.reserved,
                current.net, lifetime.net, current.perHour(seconds), occupiedSlots, freeSlots, positions.parked(), status, rows,
                positions.managedExposure, positions.unresolved, positions.utilization(availableCoins),
                marketAgeSeconds(), marketStatus(), journalStatus(), recoveryStatus(), entryBlocker(), current.count, lifetime.count,
                RecoverySnapshot.capture(positions, id -> {
                    StandaloneFlipperMarket feed = market;
                    return feed == null ? null : feed.quote(id);
                }, System.currentTimeMillis(), config.maxAge()), PresentationSnapshot.exposurePositions(positions));
    }

    private volatile boolean presentationVerified;
    boolean presentationVerified() { return presentationVerified; }
    String presentationStatus() {
        if (presentationVerified) return status;
        String failure = snapshotFailure();
        return failure.isEmpty() ? "Awaiting verified account data" : failure;
    }
    private volatile String snapshotFailure = "Client snapshot not yet requested";

    String snapshotFailure() {
        return snapshotFailure;
    }

    private View snapshot() {
        snapshotFailure = "Client-thread snapshot unavailable";
        View result = Microbot.getClientThread()
                .runOnClientThreadOptional(
                        () -> {
                            View v = new View();
                            if (client.getLocalPlayer() == null) {
                                snapshotFailure = "Local player unavailable";
                                return null;
                            }
                            v.name = client.getLocalPlayer().getName();
                            v.world = client.getWorld();
                            var location = client.getLocalPlayer().getWorldLocation();
                            v.distance = location.distanceTo(BankLocation.GRAND_EXCHANGE.getWorldPoint());
                            v.travelSafe = !WorldType.isPvpWorld(client.getWorldType())
                                    && !WorldType.isDeadmanWorld(client.getWorldType());
                            // History widgets have no managed transaction ID. Use only as context.
                            Widget list = client.getWidget(InterfaceID.GeHistory.LIST);
                            if (list != null && !list.isHidden()) {
                                v.historyOpen = true;
                                Widget[] children = list.getDynamicChildren();
                                if (children != null)
                                    for (Widget child : children)
                                        if (child != null && child.getItemId() > 0)
                                            v.historyItems.add(child.getItemId());
                            }
                            v.nearIdle = SessionPolicy.nearIdle(client.getMouseIdleTicks(),
                                    client.getKeyboardIdleTicks(), client.getIdleTimeout());
                            ItemContainer inv = client.getItemContainer(InventoryID.INV);
                            GrandExchangeOffer[] offers = client.getGrandExchangeOffers();
                            v.capacity = client.getWorldType().contains(WorldType.MEMBERS) ? 8 : 3;
                            if (inv == null) {
                                snapshotFailure = "Inventory container unavailable";
                                return null;
                            }
                            if (v.name == null || v.name.isBlank()) {
                                snapshotFailure = "Player identity unavailable";
                                return null;
                            }
                            if (offers == null) {
                                snapshotFailure = "GE offers array unavailable";
                                return null;
                            }
                            if (offers.length < v.capacity) {
                                snapshotFailure = "Incomplete GE offers array: " + offers.length + "/" + v.capacity;
                                return null;
                            }
                            v.spaces = 28;
                            for (Item item : inv.getItems()) {
                                if (item == null || item.getId() <= 0) continue;
                                v.spaces--;
                                int id = item.getId();
                                if (id == ItemID.COINS) v.coins += item.getQuantity();
                                net.runelite.api.ItemComposition def = client.getItemDefinition(id);
                                if (id != ItemID.COINS && def.isGeTradeable()) v.tradeable++;
                                if (def.getNote() != -1) id = def.getLinkedNoteId();
                                v.inventory.merge(id, item.getQuantity(), Math::addExact);
                            }
                            ItemContainer bank = client.getItemContainer(InventoryID.BANK);
                            v.bankEpoch = Rs2Bank.getBankLiveEpoch();
                            boolean bankOpen = Rs2Bank.isOpen();
                            if (!bankOpen) closedBankEpoch = v.bankEpoch;
                            if (bank != null && bankOpen && v.bankEpoch > 0) {
                                v.freshBank = closedBankEpoch >= 0 && v.bankEpoch > closedBankEpoch;
                                v.bank = 0;
                                for (Item i : bank.getItems())
                                    if (i != null && i.getId() > 0) {
                                        v.bankItems.merge(
                                                i.getId(), (long) i.getQuantity(), Long::sum);
                                        if (i.getId() == ItemID.COINS) v.bank += i.getQuantity();
                                    }
                            }
                            for (int i = 0; i < offers.length; i++) {
                                GrandExchangeOffer o = offers[i];
                                if (o == null || o.getState() == null) {
                                    snapshotFailure = "GE slot " + (i + 1) + " data unavailable";
                                    return null;
                                }
                                if (o.getState() == GrandExchangeOfferState.EMPTY) continue;
                                v.occupied.add(o.getItemId());
                                v.offers.put(
                                        i,
                                        new Trade.Offer(
                                                o.getItemId(),
                                                i,
                                                o.getTotalQuantity(),
                                                o.getQuantitySold(),
                                                o.getPrice(),
                                                o.getSpent(),
                                                o.getState().name()));
                            }
                            snapshotFailure = "";
                            return v;
                        })
                .orElse(null);
        verifyPresentationSnapshot(result);
        return result;
    }

    private void verifyPresentationSnapshot(View result) {
        if (result == null || (account != null && !account.equals(result.name))) {
            invalidatePresentation();
        }
    }

    private void authorizePresentation(View view) {
        if (!blocked && journal != null && account != null && view != null && account.equals(view.name)) {
            presentationVerified = true;
        } else {
            invalidatePresentation();
        }
    }

    private void invalidatePresentation() {
        presentationVerified = false;
        presentation = PresentationSnapshot.unavailable(runtimeSeconds(), presentationStatus());
        if (showing) history.suspendPresentation();
        showing = false;
    }

    private ExecutionModel execution = new ExecutionModel(Collections.emptyList(), 0);
    private boolean resultsChanged;
    private volatile String journalStatus = "Waiting for account";

    String journalStatus() {
        return journalStatus;
    }

    private void publish() {
        book = new SlotBook(trades.values(), automaticReview.isolated);
        comparisons.clear();
        reviewSchedule.retain(book);
        inspectedStock.removeIf(id -> book.open.stream().noneMatch(t -> id.equals(t.id) && t.stockReview()));
        reviewReportAt.keySet().removeIf(id -> book.open.stream()
                .noneMatch(t -> id.equals(t.id) && t.phase == Trade.Phase.REVIEW));
        transactionState =
                book.open.isEmpty()
                        ? "Idle"
                        : book.active.size() + " active | " + book.parked() + " held | " + book.reserved + " GP committed";
        int staleMinutes = policy(book).baseStale;
        long now = System.currentTimeMillis();
        cooldown.values().removeIf(until -> until <= now);
        for (Trade t : trades.values()) {
            long until = t.cooldownUntil(staleMinutes);
            if (until > now) cooldown.merge(t.item, until, Math::max);
        }
        // Open fills change reservations, not the ranking of settled items.
        if (resultsChanged) {
            ranking = new Ranking(trades.values());
            research.refresh(trades.values(), System.currentTimeMillis(), true);
            growth = ranking.growthLabel();
            resultsChanged = false;
        }
        if (ranking.pauseSeconds(System.currentTimeMillis()) > 0 && policy(book).capitalAuto) {
            scan = MarketScan.EMPTY;
            if (showing) history.clearOpportunities("Loss protection - new buys paused");
        }
        lifetime = new History.Stats(trades.values(), 0);
        session = History.Stats.currentSession(trades.values());
        publishPresentation();
        refreshDashboardVisibility();
    }

    private void refreshDashboardVisibility() {
        if (!presentationVerified) {
            invalidatePresentation();
            return;
        }
        boolean requested = dashboardRequested.getAndSet(false);
        boolean previouslyShowing = showing;
        if (requested) {
            history.reopen();
            dashboardManuallyOpened = true;
        }
        showing = config.showHistory() || dashboardManuallyOpened;
        if (showing && running && !history.dismissed()) {
            history.update(trades.values(), ranking, book, () -> running);
            history.rate(presentation());
            history.dashboard(
                    trades.values(), session, lifetime, System.currentTimeMillis(), runtimeSeconds());
            nextDashboard = System.currentTimeMillis() + 30000;
            nextTable = 0;
        } else if (previouslyShowing && !showing) history.close();
    }

    // A sibling may have settled after the last update of the surviving offer.
    static long sessionSeconds(Collection<Trade> trades, Trade recent, long now) {
        long seconds = recent.elapsedSeconds;
        for (Trade t : trades) {
            if (t.sessionStarted == recent.sessionStarted && t.updated >= recent.updated
                    && t.updated <= now && t.created >= t.sessionStarted && t.updated >= t.created
                    && t.elapsedSeconds <= (t.updated - t.sessionStarted) / 1000 + 1)
                seconds = Math.max(seconds, t.elapsedSeconds);
        }
        return seconds;
    }

    private void load(View view) throws java.io.IOException {
        String name = view.name;
        account = name;
        journal = new StandaloneFlipperJournal(name);
        research.restore(journal);
        StandaloneFlipperJournal.Snapshot restored =
                journal.startup(limits, System.currentTimeMillis());
        journalStatus = journal.integrity();
        LOG.info("Standalone Flipper | journal={}", journalStatus);
        last = restored.last;
        confirmedFunding = restored.confirmedFunding;
        returningOffer = restored.offers;
        trades = restored.trades;
        execution = new ExecutionModel(trades.values(), System.currentTimeMillis());
        lateReceipt = restored.receipts;
        book = new SlotBook(trades.values(), automaticReview.isolated);
        boolean restoredGP = refunds.restore(last, book, view.world, view.coins);
        // Account journals restore transactions, not client-session timing.
        sessionStart = ClientSession.startedAtMillis();
        if ("BANK_PENDING".equals(last.getProperty("state"))) {
            if (!book.open.isEmpty())
                throw new java.io.IOException("Conflicting funding and offer receipts");
            transfer = SessionPolicy.Withdrawal.restore(last);
        } else if (!last.containsKey("trade")
                && !"BANK_CONFIRMED".equals(last.getProperty("state"))
                && !"BANK_UNCHANGED".equals(last.getProperty("state"))
                && !last.isEmpty()
                && !"CLOSED_OBSERVED".equals(last.getProperty("state"))) {
            blocked = true;
        }
        if (!blocked)
            for (Trade t : book.open)
                if (t.uncertainIntent()) {
                    select(t);
                    review("Interrupted submission without confirmed ownership");
                }
        active = null;
        recoveryStatus =
                blocked
                        ? "Legacy record requires review"
                        : book.open.isEmpty()
                                ? "Ledger ready"
                                : "Restored "
                                        + book.open.size()
                                        + " transactions"
                                        + (restoredGP ? " - GP verified" : "");
        LOG.info(
                "Standalone Flipper | ledger loaded trades={} recovery={}",
                trades.size(),
                recoveryStatus);
        publish();
    }

    private void select(Trade position) {
        active = position == null ? null : Trade.read(position.snapshot());
    }

    private void persist() throws java.io.IOException {
        persist(refunds);
    }

    private void persist(RebidLedger staged) throws java.io.IOException {
        Trade previous = trades.get(active.id);
        if (previous != null && previous.snapshot().equals(active.snapshot())) return;
        active.updated = System.currentTimeMillis();
        if (previous != null && previous.phase == Trade.Phase.REVIEW && active.bankUnits == 0
                && active.phase != Trade.Phase.REVIEW) active.recovered = true;
        if (previous != null && previous.phase == Trade.Phase.REVIEW && active.phase == Trade.Phase.HELD)
            LOG.info("Standalone Flipper | recovery transition={} item={} slot={} REVIEW->HELD stock={} cost={} proceeds={} reason={}",
                    active.id, active.name, active.slot + 1, active.outstanding(), active.cost, active.proceeds, active.reason);
        if (active.buySettledAt == 0 && active.phase == Trade.Phase.HELD
                && active.purchased > 0 && active.sold == 0 && active.firstSaleAt == 0
                && (previous != null && (previous.phase == Trade.Phase.COLLECT_BUY
                        || previous.receiptPhase == Trade.Phase.COLLECT_BUY)))
            active.buySettledAt = active.updated;
        ExecutionModel.confirm(previous, active);
        if (active.phase == Trade.Phase.COMPLETE
                && (previous == null || previous.phase != Trade.Phase.COMPLETE)
                && active.settlementSessionId == null) {
            active.settlementSessionId = ClientSession.identity();
        }
        active.sessionStarted = sessionStart;
        active.elapsedSeconds = runtimeSeconds();
        Properties next = active.snapshot();
        staged.checkpoint(next);
        if (active.phase == Trade.Phase.ARCHIVED && active.orphanRecovered
                && orphan != null && orphan.group() != null)
            orphan.group().checkpoint(next, book, active, reviewWorld);
        ReceiptRecovery receipts = lateReceipt.stage(previous, active, next);
        journal.save(next, last);
        journalStatus = journal.integrity();
        lateReceipt = receipts;
        refunds = staged;
        last = next;
        Trade committed = Trade.read(next);
        limits.record(trades.put(active.id, committed), committed, committed.updated);
        if (previous != null && previous.collecting() && !committed.collecting())
            execution = new ExecutionModel(trades.values(), committed.updated);
        LOG.info(
                "Standalone Flipper | transaction={} state={} bought={} sold={} cost={} received={}"
                        + " reason={}",
                active.id,
                active.phase,
                active.purchased,
                active.sold,
                active.cost,
                active.proceeds,
                active.reason);
        recoveryStatus = active.phase == Trade.Phase.REVIEW ? active.reason : active.phase.name();
        if (active.phase == Trade.Phase.COMPLETE) resultsChanged = true;
        if (active.finished()) {
            if (previous != null && previous.phase == Trade.Phase.REVIEW && book.open.size() == 1
                    && transfer == null && active.phase == Trade.Phase.ARCHIVED) {
                funded = false;
                funding.reset();
                bankDeadline = 0;
                openingEpoch = -1;
            }
            scan = MarketScan.EMPTY;
            nextTable = 0;
            if (showing) history.clearOpportunities("Refreshing after settlement");
            LOG.info(
                    "Standalone Flipper | settled transaction={} status={} net={} tax={}"
                            + " outstanding={}",
                    active.id,
                    active.phase,
                    active.phase == Trade.Phase.COMPLETE ? Long.toString(active.net()) : "excluded",
                    active.tax < 0 ? "unknown" : Long.toString(active.tax),
                    active.outstanding());
            active = null;
            orphan = null;
        }
        publish();
    }

    private void review(String why) throws java.io.IOException {
        if (active.collecting() || active.phase == Trade.Phase.BUY_INTENT) refunds.clear();
        active.review(why);
        persist();
        report("Review - " + why);
    }

    private final SmartLogoutTitle logoutTitle = new SmartLogoutTitle();
    private final SessionPolicy.Rest rest = new SessionPolicy.Rest();
    private SessionPolicy.Withdrawal transfer;
    private boolean funded, closingBank, nearIdle;
    private final FundingWindow funding = new FundingWindow();
    private final BankReceipts bankReceipts = new BankReceipts();
    private long confirmedFunding;
    private String offlineReason;
    private long onlineSince, bankDeadline;
    private long departureSession;
    private volatile long nextLogoutCheck;
    private final ExchangeReturn exchangeReturn = new ExchangeReturn();
    private int openingEpoch = -1;
    volatile int freeInventory, tradeableStacks;
    volatile String sessionAction = "Monitoring";

    String sessionLine() {
        if (rest.phase == SessionPolicy.Rest.Phase.ONLINE) return sessionAction;
        return rest.phase + " " + SessionPolicy.countdown(rest.deadline, System.currentTimeMillis());
    }

    private boolean sessionAllowed() {
        return running
                && config.execute()
                && !blocked
                && !Microbot.pauseAllScripts.get()
                && !Thread.currentThread().isInterrupted();
    }

    private ExchangeAccess access = new ExchangeAccess();
    private String withdrawing;
    private long nextStock;
    private boolean stockVisible;

    private void requestBank() {
        if (!sessionAllowed() || unsafeInterface() || !access.request(ExchangeAccess.Target.BANK,
                System.currentTimeMillis())) return;
        var banker = Microbot.getRs2NpcCache().query().withName("Banker")
                .fromWorldView().nearestOnClientThread();
        if (banker == null) Rs2Bank.openBank();
        else if (!banker.click("Bank")) report("Waiting for banker - verify bank window");
    }

    private boolean approach(View v, long now) {
        if (Rs2Bank.isOpen() || Rs2GrandExchange.isOpen() || v.historyOpen || transfer != null
                || closingBank || bankReceipts.sampling() || book.open.stream().anyMatch(Trade::collecting))
            return false;
        if (v.distance <= 8) {
            access.arrived(ExchangeAccess.Target.WALK);
            return false;
        }
        if (!v.travelSafe || Rs2Pvp.isInWilderness() || Rs2Player.IsInInstance() || unsafeInterface() || loginBlocker() != null) {
            report("Travel blocked - move to the GE safely");
            return true;
        }
        report("Approaching Varrock GE");
        if (sessionAllowed() && !Rs2Player.isMoving() && access.request(ExchangeAccess.Target.WALK, now))
            Rs2GrandExchange.walkToGrandExchange();
        return true;
    }

    private void showStock(View v, long now) {
        if (!showing || history.dismissed() || !v.freshBank || !sessionAllowed() || transfer != null) {
            if (stockVisible) history.stock(List.of());
            stockVisible = false;
            nextStock = 0;
            return;
        }
        if (now < nextStock) return;
        nextStock = now + 2000;
        List<BankSale> rows = new ArrayList<>();
        for (Trade t : book.open)
            if (t.bankedStock && t.bankStockBefore != null && t.receiptWorld == v.world
                    && !v.inventory.containsKey(t.item) && !v.occupied.contains(t.item)
                    && v.bankItems.getOrDefault(t.item, 0L) == t.bankStockBefore + t.outstanding())
                rows.add(new BankSale(v, t.item, t.name, t, t.sell, now));
        if (book.active.isEmpty() && book.safeForEntry(v)) {
            AdaptivePolicy p = policy(book);
            Set<Integer> excluded = excludedItems();
            for (int id : v.bankItems.keySet()) {
                if (book.items.contains(id) || excluded.contains(id) || id == ItemID.COINS) continue;
                var q = market.quote(id);
                if (q == null || q.members && (v.capacity != 8 || !config.allowMembers())
                        || v.inventory.containsKey(id) || v.occupied.contains(id)
                        || v.bankItems.get(id) <= 0 || !freshSale(q)) continue;
                int price = q.analysis.prices(q.low, q.high, p.rules(q).pricing).sell;
                if (price > 0) rows.add(new BankSale(v, id, q.name, null, price, now));
            }
        }
        rows.sort(Comparator.comparing(row -> row.name));
        history.stock(rows);
        stockVisible = true;
    }

    private boolean stockReady(BankSale.Request request, View v) {
        BankSale row = request.row;
        if (!sessionAllowed() || !showing || history.dismissed() || !Microbot.isLoggedIn()
                || unsafeInterface() || transfer != null || closingBank || !Rs2Bank.isOpen()
                || !row.valid(v, book, request.quantity, System.currentTimeMillis())
                || v.bankEpoch != Rs2Bank.getBankLiveEpoch()
                || !Rs2Bank.verifyBankMirrorAfterOpen(false, closedBankEpoch)) return false;
        var q = market.quote(row.item);
        if (q == null || !row.name.equals(q.name) || (q.members && v.capacity != 8)
                || SessionPolicy.effectiveInvalid(config) != null) return false;
        if (row.existing && (!freshSale(q) || (q.members && !config.allowMembers())
                || excludedItems().contains(row.item)
                || q.analysis.prices(q.low, q.high, policy(book).rules(q).pricing).sell != row.target))
            return false;
        boolean noted = Rs2Bank.hasWithdrawAsNote();
        return Microbot.getClientThread().runOnClientThreadOptional(() -> {
            var def = client.getItemDefinition(row.item);
            return def != null && def.isGeTradeable() && def.getNote() == -1
                    && (def.isStackable() || request.quantity == 1
                            || (def.getLinkedNoteId() > 0 && noted));
        }).orElse(false);
    }

    private void withdrawStock(BankSale.Request request, View v, long now) throws java.io.IOException {
        BankSale row = request.row;
        if (withdrawing != null || !stockReady(request, v) || !stockReady(request, snapshot())) {
            history.stockStatus("Check bank, price, free slots and Note mode. Refresh your selection.");
            return;
        }
        if (row.managedId == null) {
            active = row.intent(request.quantity, now);
            var quote = market.quote(row.item);
            if (quote == null) return;
            active.membershipKnown = true;
            active.membersItem = quote.members;
            persist();
        }
        View check = snapshot();
        Trade saved = trades.get(row.managedId == null ? active.id : row.managedId);
        BankSale pending = saved == null ? null
                : new BankSale(v, row.item, row.name, saved, row.target, row.observed);
        if (pending == null || check == null || !saved.bankedStock
                || !stockReady(new BankSale.Request(pending, request.quantity), check)) {
            history.stockStatus("Evidence changed. No withdrawal sent. Inspect Managed slots.");
            return;
        }
        withdrawing = saved.id;
        withdrawDeadline = now + 15000;
        Rs2Bank.withdrawX(row.item, request.quantity);
        history.stockStatus("Checking exact bank and inventory changes for " + row.name);
        nextAction = System.currentTimeMillis() + 1500;
    }

    private long withdrawDeadline;

    private boolean unsafeInterface() {
        return Rs2Bank.isBankPinWidgetVisible() || Rs2Combat.inCombat()
                || Rs2Widget.isWidgetVisible(30474266)
                || Rs2Widget.isWidgetVisible(InterfaceID.Trademain.ACCEPT)
                || Rs2Widget.isWidgetVisible(InterfaceID.Tradeconfirm.TRADE2ACCEPT)
                || Rs2GrandExchange.isOfferScreenOpen()
                || Microbot.getClientThread()
                        .runOnClientThreadOptional(
                                () ->
                                        client.getVarcIntValue(VarClientID.MESLAYERMODE) == 7
                                                || client.isMenuOpen())
                        .orElse(true);
    }

    private boolean bankReady(View v, long now) {
        if (!config.fundFromBank() && !Rs2Bank.isOpen()) {
            report("Open bank to verify previous withdrawal");
            return false;
        }
        if (unsafeInterface()) {
            report("Waiting for safe banking");
            return false;
        }
        if (!sessionAllowed()) return false;
        if (bankDeadline == 0) bankDeadline = now + 45000;
        if (now >= bankDeadline && !Rs2Bank.isOpen()) {
            if (transfer == null) {
                funded = true;
                funding.completed(now);
                bankDeadline = 0;
                report("Funding check timed out - using inventory");
            } else report("Open bank manually to verify pending withdrawal");
            return false;
        }
        if (Rs2GrandExchange.isOpen()) {
            Rs2GrandExchange.closeExchange();
            nextAction = now + 2000;
            return false;
        }
        if (!Rs2Bank.isOpen()) {
            if (!funding.canOpen(now)) {
                report("Waiting for bank - open manually if needed");
                return false;
            }
            report("Opening bank for GP");
            openingEpoch = Rs2Bank.getBankLiveEpoch();
            requestBank();
            nextAction = System.currentTimeMillis() + 3000;
            return false;
        }
        if (!v.freshBank || v.bank < 0 || v.bankEpoch != Rs2Bank.getBankLiveEpoch()
                || !Rs2Bank.verifyBankMirrorAfterOpen(openingEpoch < 0, openingEpoch)) {
            report(now < bankDeadline ? "Waiting for bank balance"
                    : "Bank balance stale - close and reopen the bank");
            return false;
        }
        return true;
    }

    private void saveTransfer(String state) throws java.io.IOException {
        Properties next = transfer.snapshot(state);
        journal.save(next, last);
        journalStatus = journal.integrity();
        last = next;
    }

    // Only reachable before withdrawX. A false API result still needs receipt reconciliation.
    private boolean cancelUnsentFunding(long now) throws java.io.IOException {
        Properties next = transfer.snapshot("BANK_UNCHANGED");
        next.setProperty("dispatch", "NOT_SENT");
        journal.save(next, last);
        last = next;
        journalStatus = journal.integrity();
        transfer = null;
        funded = true;
        funding.completed(now);
        recoveryStatus = "Funding cancelled before dispatch - conditions changed";
        report(recoveryStatus);
        return true;
    }

    private boolean fund(View v, long now) throws java.io.IOException {
        if (transfer != null) {
            if (!bankReady(v, now)) return true;
            SessionPolicy.Receipt receipt = transfer.reconcile(v.coins, v.bank, now);
            if (receipt == SessionPolicy.Receipt.PENDING) {
                report("Verifying GP transfer");
                return true;
            }
            LOG.info("Standalone Flipper | bank receipt={} amount={}", receipt, transfer.amount);
            boolean unchanged = v.coins == transfer.inventory && v.bank == transfer.bank;
            if (receipt == SessionPolicy.Receipt.MISMATCH && !unchanged) {
                blocked = true;
                invalidatePresentation();
                recoveryStatus = "Unconfirmed GP transfer";
                return true;
            }
            saveTransfer(unchanged ? "BANK_UNCHANGED" : "BANK_CONFIRMED");
            if (!unchanged) confirmedFunding = Math.addExact(confirmedFunding, transfer.amount);
            funding.completed(now);
            transfer = null;
            recoveryStatus = unchanged ? "No GP moved - funding skipped" : "Withdrawal confirmed";
            funded = true;
            closingBank = true;
            bankDeadline = now + 15000;
        }
        if (closingBank && !config.fundFromBank()) closingBank = false;
        if (closingBank) {
            if (!Rs2Bank.isOpen()) {
                closingBank = false;
                sessionAction = "Funded";
                return false;
            }
            if (now >= bankDeadline) {
                report("Close bank to continue");
                return true;
            }
            Rs2Bank.closeBank();
            nextAction = now + 3000;
            return true;
        }
        if (research.paused()) {
            report(research.limitStatus());
            return true;
        }
        AdaptivePolicy fundingPolicy = policy(book);
        if (fundingPolicy.fundingRiskBlocked(config.fundFromBank())) {
            report("Market risk - automatic funding and entries paused");
            return true;
        }
        long pause = fundingPolicy.pauseSeconds;
        if (pause > 0) {
            report("Loss protection - new buys paused (see Decisions)");
            return true;
        }
        if (funded && funding.due(now, v.coins, config.budget(), fundingCap(),
                config.reserve(), config.fundFromBank())) {
            funded = false;
            bankDeadline = 0;
            openingEpoch = -1;
        }
        if (funded || !config.fundFromBank()) {
            if (Rs2Bank.isOpen()) {
                report("Close bank to continue");
                return true;
            }
            return false;
        }
        int needed =
                SessionPolicy.topUp(
                        v.coins,
                        Integer.MAX_VALUE,
                        config.budget(),
                        fundingCap(),
                        config.reserve());
        if (needed == 0) {
            funded = true;
            if (Rs2Bank.isOpen()) {
                report("Close bank to continue");
                return true;
            }
            return false;
        }
        sessionAction = "Funding";
        if (v.spaces < (v.coins == 0 ? 3 : 2)) {
            report("Need inventory space before banking");
            return true;
        }
        if (fundingPolicy.capitalAuto && market.quotes().isEmpty()) {
            report("Waiting for usable quotes before funding");
            return true;
        }
        if (!bankReady(v, now)) return true;
        int amount = (int) Math.min(needed, v.bank);
        if (amount == 0) {
            funding.completed(now);
            funded = true;
            closingBank = true;
            report("No bank GP available");
            return true;
        }
        View check = snapshot();
        if (check == null
                || !account.equals(check.name)
                || v.coins != check.coins
                || v.bank != check.bank || !check.freshBank || v.world != check.world
                || v.bankEpoch != check.bankEpoch || check.bankEpoch != Rs2Bank.getBankLiveEpoch()
                || !sessionAllowed()
                || !config.fundFromBank()
                || !Rs2Bank.isOpen()) return true;
        transfer = new SessionPolicy.Withdrawal(v.coins, v.bank, amount, now);
        saveTransfer("BANK_PENDING");
        bankDeadline = 0;
        check = snapshot();
        if (check == null
                || !account.equals(check.name)
                || v.coins != check.coins
                || v.bank != check.bank || !check.freshBank || v.world != check.world
                || v.bankEpoch != check.bankEpoch || check.bankEpoch != Rs2Bank.getBankLiveEpoch()
                || !sessionAllowed()
                || !config.fundFromBank()
                || !Rs2Bank.isOpen()) return cancelUnsentFunding(now);
        AdaptivePolicy latest = policy(book);
        if (SessionPolicy.effectiveInvalid(config) != null
                || !research.verifyEntry() || latest.pauseSeconds > 0
                || latest.capitalAuto != fundingPolicy.capitalAuto
                || (latest.capitalAuto && (latest.observedRisk != fundingPolicy.observedRisk
                        || latest.intelligence.risk != fundingPolicy.intelligence.risk
                        || market.quotes().isEmpty()))
                || amount
                        != SessionPolicy.topUp(
                                check.coins,
                                check.bank,
                                config.budget(),
                                fundingCap(),
                                config.reserve())) {
            // The account and open bank were verified above. Close only this funding session.
            cancelUnsentFunding(now);
            closingBank = true;
            bankDeadline = now + 15000;
            return true;
        }
        boolean sent = Rs2Bank.withdrawX(ItemID.COINS, amount);
        LOG.info("Standalone Flipper | bank GP requested={} dispatched={}", amount, sent);
        nextAction = System.currentTimeMillis() + 1000;
        return true;
    }

    private boolean stillOwned(Trade t) {
        View check = snapshot();
        if (check == null
                || !account.equals(check.name)
                || check.inventory.containsKey(t.item)
                || !SessionPolicy.same(t, check.offers.get(t.slot))) return false;
        for (Trade.Offer o : check.offers.values())
            if (o.item == t.item && o.slot != t.slot) return false;
        return true;
    }

    private void abort(Trade t, long now, boolean park) throws java.io.IOException {
        if (unsafeInterface() || Rs2Bank.isOpen() || !open() || !ready()) return;
        // Microbot's high-level abort helpers also collect unrelated offers.
        java.awt.Rectangle bounds =
                Microbot.getClientThread()
                        .runOnClientThreadOptional(
                                () -> {
                                    Widget root =
                                            client.getWidget(InterfaceID.GE_OFFERS, 7 + t.slot);
                                    if (root == null
                                            || root.isHidden()
                                            || root.getChild(19) == null
                                            || !t.name.equalsIgnoreCase(
                                                    root.getChild(19).getText())) return null;
                                    Widget action = root.getChild(2);
                                    if (action == null
                                            || action.getActions() == null
                                            || action.getActions().length < 2
                                            || !"Abort offer"
                                                    .equalsIgnoreCase(action.getActions()[1]))
                                        return null;
                                    return root.getBounds();
                                })
                        .orElse(null);
        if (bounds == null || bounds.isEmpty()) {
            report("Abort unavailable - inspect slot");
            return;
        }
        if (!stillOwned(t) || !ready() || !config.abortStale()) return;
        if (park && !shouldPark(t, System.currentTimeMillis())) return;
        t.holdAt = park ? now : 0;
        t.abortAt = now;
        persist();
        if (!stillOwned(t) || !ready() || !config.abortStale()
                || (park && !shouldPark(t, System.currentTimeMillis()))) {
            // Nothing was dispatched. Reconcile any fill instead of timing out an unsent abort.
            t.holdAt = t.abortAt = 0;
            persist();
            report("Abort skipped - rechecking offer");
            return;
        }
        NewMenuEntry entry =
                new NewMenuEntry()
                        .option("Abort offer")
                        .target("")
                        .identifier(2)
                        .type(MenuAction.CC_OP)
                        .param0(2)
                        .param1((InterfaceID.GE_OFFERS << 16) | (7 + t.slot))
                        .itemId(-1)
                        .forceLeftClick(false);
        Microbot.doInvoke(entry, bounds);
        t.abortSent = true;
        persist();
        LOG.info("Standalone Flipper | abort requested transaction={} slot={}", t.id, t.slot);
        nextAction = now + 2000;
    }

    private boolean shouldPark(Trade t, long now) {
        if (t.phase != Trade.Phase.SELLING || t.reprices >= retryLimit() || (t.holdAt == 0 && !book.canPark())
                || SessionPolicy.effectiveInvalid(config) != null) return false;
        var q = market.quote(t.item);
        if (q == null) return false;
        var rules = policy(book).rules(q);
        return HoldRecovery.drop(t, q, now, rules.age, rules.volume, rules.crash, retryLimit());
    }

    private int recoveryPrice(Trade t, StandaloneFlipperMarket.Quote q, View v, long now) {
        if (!t.recoveryHold() || t.bankedStock || freeSlots <= 0
                || q == null || !t.name.equals(q.name) || !freshSale(q)
                || q.members && (v.capacity != 8 || !config.allowMembers())
                || excludedItems().contains(t.item) || SessionPolicy.effectiveInvalid(config) != null)
            return 0;
        var p = policy(book);
        if (p.crashBlocked(q, p.rules(q).crash, now)) return 0;
        int sell = resaleTarget(t, q);
        if (sell <= 0) return 0;
        int target = Math.max(HoldRecovery.floor(t), sell);
        if (t.reprices >= retryLimit()) target = Math.max(target, t.sell);
        return HoldRecovery.ready(t, q, target, now, retryLimit(), v.coins) ? target : 0;
    }

    private boolean protectedSale(Trade t) {
        return t.phase == Trade.Phase.SELLING && t.bankUnits == 0 && t.abortAt == 0
                && t.terminal.isEmpty() && t.outstanding() > 0
                && (t.reprices >= retryLimit() ? t.recoveryRelisted
                    : !shouldPark(t, System.currentTimeMillis())
                        && !OfferTiming.canLower(t, resaleTarget(t, market.quote(t.item)), config.maxLossGp()));
    }

    private SessionPolicy.Wait marketWait(long now) {
        AdaptivePolicy p = policy(book);
        if (!book.open.isEmpty() && book.active.isEmpty())
            return new SessionPolicy.Wait(SessionPolicy.minutes(p.restMinutes), "Waiting for price recovery");
        return SessionPolicy.Wait.shortest(book, t -> {
            StandaloneFlipperMarket.Quote q = market.quote(t.item);
            if (q == null) return SessionPolicy.precheck(t, null);
            AdaptivePolicy.Rules r = p.rules(q);
            boolean deviation = r.deviation > 0 && p.observedDeviation(q) > r.deviation;
            return SessionPolicy.waitFor(
                    t, q, now, r.age, r.volume, r.crash, threshold(p, t, now), p.restMinutes,
                    rest.phase == SessionPolicy.Rest.Phase.OFFLINE, deviation, protectedSale(t));
        });
    }

    /** The scheduler has already reconciled every managed slot against a live snapshot. */
    private SessionPolicy.Wait departureWait(View view, long now) {
        if (transfer != null || withdrawing != null || closingBank || bankReceipts.sampling()
                || lateReceipt.sampling() || automaticReview.opening || automaticReview.sampling()
                || returningOffer.sampling() || orphan != null || exchangeReturn.pending())
            return new SessionPolicy.Wait(0, "Bank, receipt or return verification pending");
        if (view == null || !book.stable(view) || book.isolated.size() > 0
                || book.hasReadyCollection(view))
            return new SessionPolicy.Wait(0, "Managed offers or collections not confirmed unchanged");
        if (book.open.stream().anyMatch(t -> !t.recoveryHold() && (t.collecting() || t.awaitingReceipt()
                || t.uncertainIntent() || t.abortAt != 0 || !t.terminal.isEmpty())))
            return new SessionPolicy.Wait(0, "Transaction receipt or cancellation unresolved");
        if (book.open.stream().anyMatch(t -> t.phase == Trade.Phase.REVIEW || t.bankedStock
                || t.stockReview()))
            return new SessionPolicy.Wait(0, "Unresolved review or bank stock requires verification");
        if (book.open.stream().anyMatch(t -> t.phase == Trade.Phase.BUY_INTENT
                || t.phase == Trade.Phase.SELL_INTENT))
            return new SessionPolicy.Wait(0, "Unconfirmed offer submission");
        AdaptivePolicy p = policy(book);
        if (book.active.isEmpty())
            return new SessionPolicy.Wait(SessionPolicy.minutes(p.restMinutes), "Verified recovery holds");
        return SessionPolicy.Wait.shortest(book, t -> {
            StandaloneFlipperMarket.Quote q = market.quote(t.item);
            AdaptivePolicy.Rules r = q == null ? null : p.rules(q);
            return SessionPolicy.departure(t, q, now,
                    r == null ? 120 : r.age, r == null ? 1 : r.volume,
                    r == null ? config.crashPercent() : r.crash,
                    threshold(p, t, now), p.restMinutes,
                    config.abortStale(),
                    r != null && r.deviation > 0 && p.observedDeviation(q) > r.deviation,
                    protectedSale(t));
        });
    }

    private String loginBlocker() {
        if (LoginManager.inputHeld()) return "User input or pause";
        if (LoginManager.isLoginAttemptActive()) return "Login already active";
        if (LoginManager.latchedForActiveProfile().isPresent()) return "Profile login restricted";
        if (LoginLockout.getInstance().isActive()) return "Login cooldown";
        return null;
    }

    private boolean departureDue(long now) {
        if (!config.smartWaiting() || exchangeReturn.pending() || onlineSince <= 0) {
            departureSession = 0;
            return false;
        }
        if (departureSession == onlineSince) return true;
        if (now < SessionPolicy.checkAt(book, onlineSince, policy(book).waitMinutes)) return false;
        departureSession = onlineSince;
        return true;
    }

    private void stayOnline(String reason) {
        sessionAction = "Monitor online";
        report("Smart logout deferred - " + reason);
    }

    private void monitor(Trade t, long now) throws java.io.IOException {
        boolean smart = config.smartWaiting() && !exchangeReturn.pending();
        int delay = policy(book).waitMinutes;
        long checkAt = departureDue(now) ? now : SessionPolicy.checkAt(book, onlineSince, delay);
        SessionPolicy.Action action =
                SessionPolicy.decideAt(t, now, config.abortStale(), staleMinutes(t), smart, checkAt);
        // A scheduled session check spans the entire book, not merely the last
        // selected slot. Do not ignore a newly terminal or unconfirmed transaction.
        if (smart && departureDue(now)
                && (action == SessionPolicy.Action.MONITOR || action == SessionPolicy.Action.STALE)
                && t.terminal.isEmpty() && !t.collecting() && t.abortAt == 0
                && (t.phase == Trade.Phase.BUYING || t.phase == Trade.Phase.SELLING))
            action = SessionPolicy.Action.LOGOUT;
        if (t.recoveryHold() && action == SessionPolicy.Action.MONITOR) {
            boolean looking = book.entrySlots(freeSlots, capacity) > 0 && freeInventory >= 2
                    && !research.paused() && capital() > 0 && !Rs2Bank.isOpen();
            sessionAction = looking ? "Scanning" : "Hold & Recover";
            report(looking ? "Waiting for opportunities" : "Waiting for price recovery - " + t.name,
                    smart ? checkAt : 0);
            return;
        }
        if (action == SessionPolicy.Action.ABORT && protectedSale(t)) {
            if (!smart || now < checkAt) {
                sessionAction = "Monitoring";
                report("Holding " + t.name + " within loss limit", smart ? checkAt : 0);
                return;
            }
            action = SessionPolicy.Action.LOGOUT;
        }
        sessionAction = action.name();
        switch (action) {
            case REVIEW:
                review("Abort unconfirmed - inspect slot");
                return;
            case CONFIRM_ABORT:
                report("Awaiting cancellation");
                return;
            case ABORT:
                if (t.bankUnits > 0) {
                    report("Bank sale at confirmed price - inspect manually");
                    return;
                }
                if (protectedSale(t)) {
                    report("Keeping sale - no verified lower price within loss limit");
                    return;
                }
                boolean park = shouldPark(t, now);
                report(park ? "Price drop - verifying recovery cancellation" : "Stale offer - checking slot");
                abort(t, now, park);
                return;
            case STALE:
                report("Stale - inspect " + t.name);
                return;
            case LOGOUT:
                sessionAction = "Logout check";
                View departureSnapshot = snapshot();
                SessionPolicy.Wait wait = departureWait(departureSnapshot, now);
                if (wait.millis == 0) {
                    stayOnline(wait.reason);
                    return;
                }
                if (unsafeInterface() || Rs2Bank.isOpen()) {
                    stayOnline("Combat, bank, menu or offer setup active");
                    return;
                }
                Long profile = profileId();
                if (profile == null) {
                    stayOnline("No active login profile");
                    return;
                }
                String blocker = loginBlocker();
                if (blocker != null) {
                    stayOnline(blocker);
                    return;
                }
                if (Rs2GrandExchange.isOpen()) {
                    report("Closing GE before logout");
                    Rs2GrandExchange.closeExchange();
                    nextAction = now + 2000;
                    return;
                }
                View check = snapshot();
                if (check == null || check.world <= 0 || !Objects.equals(account, check.name)
                        || !book.stable(check)
                        || !sessionAllowed()
                        || !config.smartWaiting()
                        || !profile.equals(profileId())
                        || Rs2GrandExchange.isOpen()
                        || Rs2Bank.isOpen()
                        || unsafeInterface()
                        || !Microbot.isLoggedIn()) {
                    stayOnline("Account, offers or interface changed");
                    return;
                }
                long decision = System.currentTimeMillis();
                wait = departureWait(check, decision);
                blocker = loginBlocker();
                if (wait.millis == 0 || blocker != null) {
                    stayOnline(blocker == null ? wait.reason : blocker);
                    return;
                }
                if (!sessionAllowed() || !config.smartWaiting()
                        || rest.phase != SessionPolicy.Rest.Phase.ONLINE) return;
                rest.start(profile, check.world, decision, decision + wait.millis);
                LOG.info(
                        "Standalone Flipper | smart wait offers={} limiting={} seconds={}",
                        book.active.size(), wait.reason, wait.millis / 1000);
                sessionAction = "Logging out";
                report("Requesting logout");
                Rs2Player.logout();
                return;
            default:
                if (exchangeReturn.pending()) {
                    sessionAction = "Checking offers";
                    report(exchangeReturn.reason);
                } else {
                    sessionAction = "Monitoring";
                    report("Waiting for " + t.phase + " " + t.name, smart ? checkAt : 0);
                }
        }
    }

    private Long profileId() {
        ConfigProfile profile = LoginManager.getActiveProfile();
        return profile == null ? null : profile.getId();
    }

    private void manualLogin(String reason) {
        exchangeReturn.clear();
        rest.clear();
        offlineReason = reason + " - manual login required";
        report(offlineReason);
    }

    private int loginScreen() {
        return Microbot.getClientThread()
                .runOnClientThreadOptional(() -> client.getGameState() == GameState.LOGIN_SCREEN
                        ? client.getLoginIndex() : -1)
                .orElse(-1);
    }

    private void offline(long now) {
        boolean transitioned = onlineSince != 0;
        onlineSince = 0;
        GameState state = client.getGameState();
        if (rest.phase == SessionPolicy.Rest.Phase.ONLINE) {
            if (exchangeReturn.pending() && (state == GameState.LOGIN_SCREEN
                    || state == GameState.LOGIN_SCREEN_AUTHENTICATOR
                    || state == GameState.HOPPING || state == GameState.CONNECTION_LOST)) {
                manualLogin("GE return interrupted");
                return;
            }
            if (transitioned) {
                offlineReason = SessionPolicy.unplanned(state, nearIdle);
                LOG.info("Standalone Flipper | unexpected offline state={} nearIdle={} lastStatus={}",
                        state, nearIdle, status);
            }
            report(offlineReason);
            return;
        }
        if (!sessionAllowed() || !config.smartWaiting()) {
            manualLogin("Smart return cancelled");
            return;
        }
        if (!rest.profile.equals(profileId())) {
            manualLogin("Profile changed");
            return;
        }
        if (state == GameState.CONNECTION_LOST || state == GameState.HOPPING
                || state == GameState.LOGIN_SCREEN_AUTHENTICATOR) {
            manualLogin("Client state " + state);
            return;
        }
        if (rest.phase == SessionPolicy.Rest.Phase.RETURNING) {
            if (now >= rest.deadline) manualLogin("Login timed out");
            else if (state == GameState.LOGIN_SCREEN && !SessionPolicy.returnScreen(loginScreen()))
                manualLogin("Login screen requires attention");
            else if (Rs2Widget.isWidgetVisible(InterfaceID.WelcomeScreen.PLAY)
                    && !LoginManager.inputHeld()) {
                rest.clear();
                sessionAction = "Returning to GE";
                report("Waiting for welcome screen to close");
                Rs2Widget.clickWidget(InterfaceID.WelcomeScreen.PLAY);
            }
            return;
        }
        if (rest.phase == SessionPolicy.Rest.Phase.REQUESTED) {
            if (now > rest.deadline) {
                manualLogin("Logout confirmation expired");
                return;
            }
            if (state == GameState.LOGGING_IN || LoginManager.isLoginAttemptActive()) {
                manualLogin("Another login started");
                return;
            }
            if (state != GameState.LOGIN_SCREEN) return;
            rest.offline(now, policy(book).restMinutes);
        }
        int index = loginScreen();
        if (!SessionPolicy.returnScreen(index)) {
            manualLogin("Unexpected login screen " + LoginIndex.of(index));
            return;
        }
        String blocker = loginBlocker();
        if (blocker != null || book.open.isEmpty()) {
            manualLogin(blocker == null ? "No managed offers" : blocker);
            return;
        }
        SessionPolicy.Wait wait = marketWait(now);
        long planned = rest.deadline;
        boolean recalled = rest.monitor(now, wait);
        if (rest.diagnosticDue(now, wait)) {
            LOG.info("Standalone Flipper | offline decision={} remaining={} plannedReturnMs={} observation={}",
                    recalled ? "urgent return" : now >= planned ? "deadline reached" : "keep deadline",
                    SessionPolicy.countdown(rest.deadline, now), planned, wait.reason);
        }
        report("Smart wait - offline");
        if (now < rest.deadline) return;
        ConfigProfile expected = LoginManager.getActiveProfile();
        int screen = loginScreen();
        if (expected == null || !sessionAllowed() || !config.smartWaiting()
                || loginBlocker() != null
                || !rest.beginReturn(expected.getId(), System.currentTimeMillis(), screen)) {
            manualLogin("Return conditions changed");
            return;
        }
        refreshLogoutTitle();
        report("Returning to original world");
        if (!sessionAllowed() || !config.smartWaiting() || !rest.profile.equals(profileId())) {
            manualLogin("Smart return cancelled");
            return;
        }
        // The welcome screen can clear Rest before the world is fully loaded.
        exchangeReturn.start(rest.profile, rest.world);
        if (!LoginManager.login(expected, rest.world))
            manualLogin("Login refused " + LoginManager.lastRefusal());
    }

    // Serialize title requests with shutdown, including a tick unwinding after hot unload.
    private synchronized void refreshLogoutTitle() {
        if (running && !blocked) logoutTitle.update(rest, book);
        else logoutTitle.clear();
    }

    private void paperInventory(View view) {
        boolean verified = view != null && account != null && account.equals(view.name)
                && view.coins >= 0 && view.coins <= Integer.MAX_VALUE
                && (view.capacity == 3 || view.capacity == 8);
        long coins = verified ? view.coins : -1;
        research.inventory(coins, verified ? view.capacity : 0);
        ResearchPanel panel = history.research;
        if (panel != null) panel.publishInventory(coins);
    }

    private void updateResearch(View v, long now) {
        research.refresh(trades.values(), now, false);
        research.sample(now, v.coins, v.freshBank ? v.bank : -1, book.managedExposure);
        ResearchPanel panel = history.research;
        if (research.settings != null && research.settings.consume(research)) {
            nextDecisions = nextTable = 0;
            scan = MarketScan.EMPTY;
            if (showing) history.clearOpportunities(research.limitStatus());
            if (panel != null) panel.status(research.lossLimit < 0 || research.caps == null
                    ? research.limitStatus() : "Account limits saved and verified. " + research.limitStatus());
        }
        if (showing && panel != null && !history.dismissed()) {
            panel.bind(research.settings);
            panel.discovery.publish(market.automated.snapshot, ranking, market.status());
            var auto = research.automaticSnapshot();
            if (auto != null) panel.paper.publish(auto, ranking,
                    config.automaticPaperTrading() ? market.status() : "Automatic paper paused");
            panel.strategies.publish(market.tape.strategies);
            panel.publishExecution(execution, now, ExecutionModel.active(book.open));
            panel.publishSettings(research.lossLimit, research.caps, research.limitStatus());
            panel.publishRisk(policy(book), book, now);
            panel.publishDedicatedViews("Market feed: " + market.status() + "\n" + market.metrics()
                    + "\n\nAutomatic research: " + market.automated.snapshot.status
                    + "\nWalk-forward evaluation: " + market.tape.strategies.status,
                    "Automatic paper trading: " + (config.automaticPaperTrading() ? "Enabled" : "Paused")
                    + "\n\nManual virtual experiment\n" + research.paper(), research.paperPerformanceRows(), panel.marketObservationRows(market.automated.snapshot));
        }
        ResearchPanel.Request request = showing && !history.dismissed() && panel != null
                ? panel.pending.getAndSet(null) : null;
        if (request != null) {
            switch (request.action) {
                case RESUME:
                    research.resumePaper();
                    panel.status(research.paperStatus());
                    break;
                case START:
                    if (request.followsInventory && request.cash != v.coins) {
                        panel.status("Inventory changed. Check Virtual GP and start again.");
                        break;
                    }
                    research.startPaper(request.items, request.cash);
                    panel.status(research.paperStatus());
                    break;
                case STOP:
                    research.stopPaper();
                    panel.status(research.paperStatus());
                    break;
                case UPDATE:
                    Runtime rt = Runtime.getRuntime();
                    String diagnostics = "Version " + StandaloneFlipperPlugin.VERSION + "   " + journalStatus
                            + "\nTicks " + ticks + "   mean / max ms " + tickNanos / Math.max(1, ticks) / 1000000
                            + " / " + worstTick / 1000000 + "   script CPU ms "
                            + (cpuTime() < 0 ? "unavailable" : Long.toString(cpuNanos / 1000000))
                            + "   JVM heap MiB "
                            + (rt.totalMemory() - rt.freeMemory()) / 1048576
                            + "   heap ceiling MiB " + rt.maxMemory() / 1048576
                            + "\nTransactions " + trades.size() + "   active limit items " + limits.tracked()
                            + "   active " + book.active.size() + "   recovery holds " + book.parked()
                            + "\nSlots " + occupiedSlots + "/" + capacity + "   " + scan.filters;
                    panel.update(new Research.Input(research, now, trades.values(), book, v, market,
                            journal, diagnostics), request);
                    break;
            }
        }
    }

    private int intelligenceMask = -1;

    private void safeTick() {
        if (!running) return;
        try {
            marketState = market.status();
            if (history.dismissed()) dashboardManuallyOpened = false;

            int mask = new Intelligence(config).mask;
            if (mask != intelligenceMask) {
                intelligenceMask = mask;
                comparisons.clear();
                scan = MarketScan.EMPTY;
                nextComparison = nextDecisions = nextTable = 0;
            }
            if (!Microbot.isLoggedIn()) {
                snapshotFailure = "Waiting for login";
                invalidatePresentation();
                dashboardManuallyOpened = false;
                paperInventory(null);
                history.takeStock();
                withdrawing = null;
                closedBankEpoch = -1;
                automaticReview.reset();
                returningOffer.clear();
                bankReceipts.clear();
                lateReceipt.interrupt(book.open);
                refunds.clear();
                orphan = null;
                scan = MarketScan.EMPTY;
                if (active != null && active.uncertainIntent())
                    review("Logout before confirmation");
                if (showing) {
                    history.close();
                    showing = false;
                }
                offline(System.currentTimeMillis());
                refreshLogoutTitle();
                return;
            }
            logoutTitle.clear();
            long tickTime = System.currentTimeMillis();
            if (exchangeReturn.pending() && (!config.smartWaiting() || !config.execute()))
                exchangeReturn.clear();
            if (onlineSince == 0 && !exchangeReturn.pending()) {
                onlineSince = tickTime;
                nearIdle = false;
            }
            if (rest.phase == SessionPolicy.Rest.Phase.RETURNING
                    && tickTime < rest.deadline
                    && sessionAllowed()
                    && config.smartWaiting()
                    && rest.profile.equals(profileId())
                    && !LoginManager.inputHeld()
                    && Rs2Widget.isWidgetVisible(InterfaceID.WelcomeScreen.PLAY)) {
                rest.clear();
                sessionAction = "Returning to GE";
                report("Waiting for welcome screen to close");
                Rs2Widget.clickWidget(InterfaceID.WelcomeScreen.PLAY);
                return;
            }
            if (rest.phase == SessionPolicy.Rest.Phase.REQUESTED
                    && rest.profile.equals(profileId())
                    && tickTime < rest.deadline
                    && sessionAllowed()
                    && config.smartWaiting()) return;
            if (rest.phase != SessionPolicy.Rest.Phase.ONLINE) {
                boolean unconfirmed = rest.phase == SessionPolicy.Rest.Phase.REQUESTED;
                if (unconfirmed) {
                    report("Logout unconfirmed - retrying departure");
                    nextAction = tickTime + 3000;
                }
                rest.clear();
                if (!unconfirmed && !exchangeReturn.pending()) onlineSince = tickTime;
            }
            View v = snapshot();
            if (!running) return;
            if (v == null) {
                paperInventory(null);
                if (exchangeReturn.pending()) sessionAction = "Returning to GE";
                returningOffer.clear();
                bankReceipts.clear();
                lateReceipt.interrupt(book.open);
                refunds.clear();
                orphan = null;
                report("Waiting for client data: " + snapshotFailure());
                return;
            }
            if (account != null && !account.equals(v.name)) {
                paperInventory(null);
                market.bindPaper(null, false);
                dashboardManuallyOpened = showing = false;
                dashboardRequested.set(false);
                snapshotFailure = "Account changed - restart required";
                history.close();
                blocked = true;
                book = SlotBook.EMPTY;
                lifetime = session = new History.Stats(Collections.emptyList(), 0);
                growth = "";
                ranking = new Ranking(Collections.emptyList());
                execution = new ExecutionModel(Collections.emptyList(), 0);
                availableCoins = -1;
                bankCoins = -1;
                scan = MarketScan.EMPTY;
                transactionState = "Account changed";
                freeInventory = tradeableStacks = occupiedSlots = freeSlots = ownedSlots = 0;
                journalStatus = "Account changed";
                recoveryStatus = "Account changed";
                report("Account changed - restart required");
                return;
            }
            if (v.nearIdle && !nearIdle)
                LOG.info("Standalone Flipper | nearing idle timeout smart={} offers={} status={}",
                        config.smartWaiting(), book.active.size(), status);
            nearIdle = v.nearIdle;
            if (journal == null && !blocked) load(v);
            paperInventory(v);
            if (account != null && account.equals(v.name))
                market.bindPaper(research, v.capacity == 8 && config.allowMembers(), excludedItems());
            if (v.freshBank) v.freshBank = v.bankEpoch == Rs2Bank.getBankLiveEpoch()
                    && Rs2Bank.isOpen() && Rs2Bank.verifyBankMirrorAfterOpen(false, closedBankEpoch);
            if (Rs2Bank.isOpen()) access.arrived(ExchangeAccess.Target.BANK);
            if (Rs2GrandExchange.isOpen()) access.arrived(ExchangeAccess.Target.CLERK);
            bankReceipts.remember(v, tickTime);
            if (!blocked && (automaticReview.refresh(book, v)
                    || !book.isolated.equals(automaticReview.isolated)
                    || showing != (config.showHistory() || dashboardManuallyOpened))) publish();
            availableCoins = (int) Math.min(Integer.MAX_VALUE, v.coins);
            bankCoins = v.bank;
            freeInventory = v.spaces;
            tradeableStacks = v.tradeable;
            occupiedItemIds = v.occupied;
            inventoryIds = v.inventory.keySet();
            occupiedSlots = v.offers.size();
            capacity = v.capacity;
            freeSlots = v.freeSlots();
            refunds.observe(book, v.world, v.coins, tickTime, retryLimit());
            limits.expire(tickTime);
            retryAfter.values().removeIf(deadline -> deadline <= tickTime);
            ownedSlots = book.owned(v);
            authorizePresentation(v);
            if (presentationVerified && (dashboardRequested.get()
                    || showing != (config.showHistory() || dashboardManuallyOpened))) refreshDashboardVisibility();
            updateResearch(v, tickTime);
            updateEntryBlocker();
            publishPresentation();
            if (showing) history.rate(presentation());
            if (Microbot.pauseAllScripts.get()) {
                history.takeStock();
                automaticReview.cancel();
                returningOffer.clear();
                bankReceipts.clear();
                lateReceipt.interrupt(book.open);
                refunds.clear();
                orphan = null;
                if (showing && scan.time != 0) history.clearOpportunities("Paused");
                scan = MarketScan.EMPTY;
                nextTable = 0;
                if (!exchangeReturn.pending()) onlineSince = tickTime;
                sessionAction = "Paused";
                report("Paused");
                return;
            }
            long now = System.currentTimeMillis();
            if (showing && now >= nextDashboard) {
                history.dashboard(trades.values(), session, lifetime, now, runtimeSeconds());
                nextDashboard = now + 30000;
            }
            History.ArchiveRequest request = history.takeRequest();
            if (request != null) {
                select(trades.get(request.id));
                recoveryStatus = handleArchive(request, v, now);
                history.feedback(recoveryStatus);
                report(recoveryStatus);
                return;
            }
            String invalid = SessionPolicy.effectiveInvalid(config);
            if (invalid == null) showStock(v, now);
            else history.takeStock();
            if (showing && !history.dismissed() && invalid == null && now >= nextDecisions) {
                AdaptivePolicy p = policy(book);
                java.util.List<Object[]> rows = p.decisions(scan, book.reserved);
                rows.add(new Object[] {"Portfolio exposure", book.riskExposure + " GP",
                        "Includes outstanding stock at cost and unresolved reservations. Free trading GP "
                                + p.cash});
                rows.add(new Object[] {"Intelligence", p.intelligence.describe(), "Public observations continue"});
                rows.add(new Object[] {"Manual experiment", research.paperStatus(),
                        "Virtual only • sampled on fresh market updates independently of execution"});
                rows.add(new Object[] {"Concentration", research.capStatus(), "Percentage of managed trading budget • new bids only"});
                rows.add(new Object[] {"Portfolio protection", research.limitStatus(), "Research tab • active across restarts"});
                rows.add(new Object[] {"Journal integrity", journalStatus,
                        "Account and checksum verified at startup and commit. Previous backup is inspection only."});
                rows.add(new Object[] {"Capital utilization", book.utilization(availableCoins),
                        "Managed exposure / (inventory GP + managed exposure), excluding unverified bids"});
                rows.add(new Object[] {"Verified bank funding", confirmedFunding + " GP",
                        "Lifetime confirmed withdrawals, excluded from realized profit"});
                rows.add(new Object[] {"New offer capacity", book.entrySlots(v) + " slots",
                        freeSlots + " vacant / " + book.parked() + " recovery holds using 0 slots / "
                                + book.heldCost + " GP held at cost"});
                rows.add(new Object[] {"Reserved outside managed GP",
                        book.outsideManaged + " GP",
                        "Pending submissions, missing zero-fill bids and isolated reviews"});
                for (Trade t : book.open) {
                    if (t.recoveryHold()) {
                        var quote = market.quote(t.item);
                        int price = recoveryPrice(t, quote, v, now);
                        rows.add(new Object[] {t.name, "Hold & Recover", t.diagnostic()
                                + " / committed " + SlotBook.exposure(t) + " GP"
                                + (quote == null ? " / no quote" : " / high " + quote.high + " GP")
                                + (t.bankedStock ? " / awaiting withdrawal"
                                    : t.reprices >= retryLimit() && price == 0 ? " / waiting for final recovery price or retry setting"
                                    : book.entrySlots(v) == 0 ? " / waiting for slot"
                                    : price == 0 ? " / waiting for verified recovery" : " / relist " + price + " GP")});
                        continue;
                    }
                    OfferTiming.Comparison c = comparison(t, now);
                    long age = OfferTiming.exposure(t, now);
                    rows.add(new Object[] {t.name, t.phase == Trade.Phase.REVIEW
                            ? "Slot " + (t.slot + 1) + " • REVIEW" : threshold(p, t, now) + " min stale",
                            t.phase + " / " + age + " min exposed"
                                    + (t.phase == Trade.Phase.REVIEW
                                            ? " / " + t.reason + " / expected stock " + t.outstanding() : "")
                                    + (age >= 3L * p.baseStale ? " (extended)" : "")
                                    + (protectedSale(t) ? " / holding price within loss limit"
                                            : config.abortStale() ? " / cancellation enabled" : " / monitor only")});
                    if (c != null) rows.add(new Object[] {t.name + " alternative",
                            c.better() ? "Higher return" : "No strong advantage", c.explain()});
                }
                history.decisions(rows.toArray(Object[][]::new));
                nextDecisions = now + 2000;
            }
            if (invalid != null) {
                scan = MarketScan.EMPTY;
                if (showing && now >= nextTable) {
                    history.clearOpportunities("Invalid configuration - " + invalid);
                    nextTable = now + 5000;
                }
                if (!config.execute() || (book.open.isEmpty() && transfer == null)) {
                    report("Check settings - " + invalid);
                    return;
                }
            }
            if (!config.execute()) {
                history.takeStock();
                automaticReview.cancel();
                returningOffer.clear();
                bankReceipts.clear();
                lateReceipt.interrupt(book.open);
                refunds.clear();
                orphan = null;
                sessionAction = "Scan only";
                onlineSince = tickTime;
                choose(now);
                reviewSchedule.clear();
                report("Scan only - offers disabled");
                return;
            }
            if (blocked) {
                report("Manual review required - " + recoveryStatus);
                return;
            }
            if (invalid == null
                    && showing
                    && !history.dismissed()
                    && now >= nextTable
                    && (!book.open.isEmpty() || transfer != null || freeSlots <= 0 || v.spaces < 2))
                choose(now);
            if (now < nextAction || !running) return;
            if (!super.run()) {
                if (exchangeReturn.pending()) report("Waiting for Microbot to resume GE return");
                return;
            }
            if (invalid == null && approach(v, now)) return;
            if (exchangeReturn.pending() && returning(v, now)) return;
            drive(v, now, invalid == null);
        } catch (Exception ex) {
            paperInventory(null);
            logoutTitle.clear();
            rest.clear();
            blocked = true;
            if (ex instanceof java.io.IOException) {
                journalStatus = journal != null && journal.integrity().startsWith("Blocked")
                        ? journal.integrity() : "Journal I/O failed - inspect log";
                recoveryStatus = journalStatus;
            } else recoveryStatus = "Client or ledger failure";
            invalidatePresentation();
            report("Trading stopped - check log");
            if (System.currentTimeMillis() >= nextErrorLog) {
                nextErrorLog = System.currentTimeMillis() + 30000;
                LOG.error("Standalone Flipper | recovery failure", ex);
            }
        }
    }

    private boolean returning(View v, long now) {
        sessionAction = "Returning to GE";
        String blocker = loginBlocker();
        if (client.getGameState() != GameState.LOGGED_IN
                || Rs2Widget.isWidgetVisible(InterfaceID.WelcomeScreen.PLAY))
            blocker = "Waiting for login to finish";
        else if (blocker == null) {
            if (v.historyOpen) blocker = "Close GE history to check offers";
            else if (Rs2Bank.isOpen()) blocker = "Close bank to return to GE";
            else if (unsafeInterface()) blocker = "Waiting for combat, menu or offer setup to end";
        }
        ExchangeReturn.Step step = exchangeReturn.advance(profileId(), v, book, now,
                Rs2GrandExchange.isOpen(), blocker);
        switch (step) {
            case OPEN:
                report(exchangeReturn.reason);
                if (sessionAllowed() && config.smartWaiting() && Microbot.isLoggedIn()
                        && loginBlocker() == null && exchangeReturn.matches(profileId(), client.getWorld())) {
                    open();
                    nextAction = System.currentTimeMillis() + 2000;
                }
                return true;
            case WAIT:
                report(exchangeReturn.reason);
                return true;
            case RECONCILE:
                sessionAction = "Checking offers";
                report(exchangeReturn.reason);
                return false;
            case RESUME:
                onlineSince = now;
                nearIdle = false;
                sessionAction = "Monitoring";
                LOG.info("Standalone Flipper | GE return checked positions={} owned={} world={}",
                        book.active.size(), ownedSlots, v.world);
                return false;
            default:
                return false;
        }
    }

    private void drive(View v, long now, boolean valid) throws java.io.IOException {
        SlotBook positions = book;
        boolean departureDue = !positions.open.isEmpty() && departureDue(now);
        if (v.historyOpen) {
            report("GE history visible - waiting for exchange view");
            return;
        }
        if (!Rs2Bank.isOpen() && transfer == null && withdrawing == null && !closingBank
                && !bankReceipts.sampling()) {
            // Confirm submissions before global collection can require their receipts.
            Trade intent = pendingCollectionIntent(positions);
            if (intent != null) {
                select(intent);
                sessionAction = "Confirming offer";
                reconcile(v, now);
                return;
            }
            if (positions.open.stream().noneMatch(Trade::collecting)) {
                Trade stock = GlobalCollection.stockOnlyReview(positions, v);
                if (stock != null) {
                    active = stock;
                    RebidLedger staged = refunds.copy();
                    staged.clear();
                    persist(staged);
                    report(stock.reason);
                    return;
                }
            }
            if (globalCollect(v, now)) return;
        }
        Trade bankResult = bankReceipts.observe(positions, v, lateReceipt, now, retryLimit());
        if (bankReceipts.sampling()) {
            report("Verifying bank receipt against recorded balances");
            return;
        }
        if (bankResult != null) {
            if (!sessionAllowed() || !Rs2Bank.isOpen() || Rs2Bank.getBankLiveEpoch() != v.bankEpoch
                    || !Rs2Bank.verifyBankMirrorAfterOpen(false, closedBankEpoch)) return;
            boolean requested = bankResult.id.equals(withdrawing);
            boolean close = requested || automaticReview.opening || (orphan != null && orphanEpoch >= 0);
            if (requested) {
                withdrawing = null;
                history.stockStatus("Verified withdrawal for " + bankResult.name + " - " + bankResult.phase);
            }
            automaticReview.finish(now);
            orphan = null;
            commitReceipt(bankResult, v.coins);
            recoveryStatus = bankResult.bankedStock ? bankResult.diagnostic()
                    : "Verified bank receipt for " + bankResult.name;
            history.feedback(recoveryStatus);
            report(recoveryStatus);
            if (close && sessionAllowed()) Rs2Bank.closeBank();
            nextAction = now + 1500;
            return;
        }
        if (withdrawing != null) {
            history.takeStock();
            if (now < withdrawDeadline && Rs2Bank.isOpen()) {
                report("Verifying bank withdrawal");
                return;
            }
            withdrawing = null;
            history.stockStatus("Withdrawal unconfirmed. Reopen bank to reconcile before retrying.");
        }
        BankSale.Request request = history.takeStock();
        if (request != null && valid && !automaticReview.opening && orphan == null) {
            withdrawStock(request, v, now);
            return;
        }
        if (automaticReview.opening || automaticReview.sampling()) {
            if (!positions.hasReadyCollection(v)) {
                inspectPurchases(v, now);
                return;
            }
            boolean close = automaticReview.opening && Rs2Bank.isOpen();
            automaticReview.cancel();
            if (close && sessionAllowed()) {
                Rs2Bank.closeBank();
                nextAction = now + 1500;
                return;
            }
        }
        Trade recovered = lateReceipt.observe(positions, v, now, retryLimit());
        if (recovered != null) {
            commitReceipt(recovered, v.coins);
            return;
        }
        if (lateReceipt.sampling()) {
            report("Confirming delayed collection evidence");
            return;
        }
        // Migrate already verified HELD rows without altering cost or proceeds.
        for (Trade position : positions.open) {
            Trade parked = Trade.read(position.snapshot());
            if (parked.parkExhausted(retryLimit(), positions.canPark(),
                    v.inventory.getOrDefault(position.item, 0), AutomaticReview.matching(position, v)
                            || v.occupied.contains(position.item))) {
                active = parked;
                persist();
                report(parked.name + " - " + parked.reason);
                return;
            }
        }
        if (valid && !departureDue) compareOpportunity(v, now);
        Trade next =
                positions.next(v, now, this::staleMinutes, config.abortStale(), cursor,
                        reviewSchedule.schedulingDelays(positions, v, now, retryAfter),
                        this::protectedSale, t -> valid && !departureDue && recoveryPrice(t, market.quote(t.item), v, now) > 0);
        if (next != null && next.phase == Trade.Phase.REVIEW && !Rs2Bank.isOpen()) {
            // Pin a potential match across scheduler rotations, without preempting collections.
            Trade restored = returningOffer.observe(next, positions, v, now);
            if (restored != null) {
                orphan = null;
                active = restored;
                persist();
                report("Restored " + restored.name + " " + restored.phase + " from GE");
                return;
            }
            if (returningOffer.sampling()) {
                report("Confirming restored offer for " + next.name);
                return;
            }
        }
        returningOffer.clear();
        // A REVIEW documenting a cancelled sale is never a missing purchase.
        // Late receipts have priority; unresolved stock reviews remain visible.
        if (next == null) {
            for (Trade candidate : positions.open) {
                if (candidate.phase == Trade.Phase.REVIEW && candidate.slot < v.capacity
                        && reviewSchedule.pending(candidate, v.world, now) == null
                        && now - candidate.updated >= 15000) {
                    next = candidate;
                    break;
                }
            }
        }
        // A live fill takes precedence over a read-only check. Never strand a collection
        // behind a bank window opened by this review.
        if (orphan != null && (next == null || next.phase != Trade.Phase.REVIEW)) {
            orphan = null;
            if (orphanEpoch >= 0 && Rs2Bank.isOpen() && sessionAllowed()) {
                Rs2Bank.closeBank();
                nextAction = now + 1500;
                return;
            }
        }
        select(next);
        if (next != null) {
            cursor = positions.open.indexOf(next) + 1;
            if (active.phase == Trade.Phase.REVIEW) {
                if (orphan != null && (!orphan.current(positions) || orphan.target(positions) == null))
                    orphan = null;
                if (orphan != null) {
                    Trade target = orphan.target(positions);
                    if (target != null) select(target);
                }
                if (active.bankUnits > 0) {
                    report("Bank sale review - verify bank, inventory and offer");
                    return;
                }
                if (active.bankedStock) {
                    report(active.name + " • slot " + (active.slot + 1) + " • REVIEW • " + active.diagnostic());
                    return;
                }
                if (active.cancelledSaleReview() || active.stockReview()) {
                    String condition = active.awaitingReceipt()
                            ? "Awaiting verified returned stock / GP receipt"
                            : "Stock ownership or sale price needs manual verification";
                    report(active.name + " • slot " + (active.slot + 1) + " • REVIEW • " + condition);
                    if (reviewReportAt.getOrDefault(active.id, 0L) + 60000 <= now) {
                        reviewReportAt.put(active.id, now);
                        LOG.warn("Standalone Flipper | recovery pending id={} item={} slot={} phase={} condition={} expected={} observed={} sold={} cost={} proceeds={}",
                                active.id, active.name, active.slot + 1, active.phase, condition,
                                active.outstanding(), v.inventory.getOrDefault(active.item, 0),
                                active.sold, active.cost, active.proceeds);
                    }
                    reviewSchedule.defer(active, v.world, now, condition);
                } else if (orphan != null) {
                    recoverReview(v, now);
                } else if (automaticReview.needed(positions, v, now)) {
                    inspectPurchases(v, now);
                } else if (AutomaticReview.eligible(active) && !AutomaticReview.matching(active, v)) {
                    // The purchase inspector owns this retry window. Do not start a second
                    // zero-fill bank sweep immediately after a failed purchase inspection.
                    report("Waiting for purchase evidence - " + active.name);
                } else if (AutomaticReview.matching(active, v)) {
                    reviewSchedule.deferMatching(active, v, now);
                    report("Review awaiting verified offer evidence - " + active.name + " - " + active.reason + " - retry in 60s");
                } else {
                    String pending = reviewSchedule.pending(active, v.world, now);
                    if (pending == null) recoverReview(v, now);
                    else report(active.name + " review pending - " + pending);
                }
                return;
            }
            if (Rs2Bank.isOpen()) {
                report("Close bank for offer reconciliation");
                return;
            }
            sessionAction = active.collecting() ? "Settlement" : "Reconciling";
            reconcile(v, now);
            // Yield a blocked slot. A new fill or terminal state bypasses this delay.
            if (book == positions && nextAction <= now && !next.collecting() && !protectedSale(next))
                retryAfter.put(next.id, now + 4000);
            return;
        }
        if (positions.open.isEmpty()) {
            if (freeSlots == 0 && transfer == null && !closingBank) {
                report("No free GE slots");
                return;
            }
            if (fund(v, now) || !valid) return;
        } else if (!positions.safeForEntry(v)) {
            report("Check world, inventory and managed GE slots");
            return;
        }
        // Once departure is due, do not let fresh buy intents win over a
        // verified standing book. Collections and reconciliation above retain priority.
        if (valid
                && !departureDue
                && freeSlots > 0
                && v.spaces >= 2
                && positions.entrySlots(v) > 0
                && capital() > 0
                && !Rs2Bank.isOpen()) {
            sessionAction = "Scanning";
            MarketScan.Entry pick = choose(now);
            if (pick != null) {
                begin(v, pick);
                return;
            }
        }
        if (positions.open.isEmpty()) {
            report(
                    freeSlots == 0
                            ? "No free GE slots"
                            : v.spaces < 2
                                    ? "Need two inventory spaces"
                                    : capital() == 0
                                            ? policy(book).capitalReason()
                                            : "No eligible fresh quote");
            return;
        }
        if (!positions.stable(v)) {
            report(reconciliationBlocker(positions, v, now));
            return;
        }
        // Smart Logout must not be gated by the scheduler's chosen slot. All
        // unchanged standing offers are reviewed together after reconciliation.
        if (departureDue
                && positions.active.stream().anyMatch(t ->
                        t.phase == Trade.Phase.BUYING || t.phase == Trade.Phase.SELLING)) {
            Trade latest = positions.active.stream()
                    .max(Comparator.comparingLong(t -> t.updated)).orElse(positions.active.get(0));
            select(latest);
            monitor(active, now);
            return;
        }
        // Retry cooldowns only defer a failed interaction. Once every GE offer is
        // confirmed unchanged they must not suppress the independent logout clock.
        if (!retryAfter.isEmpty() && !config.smartWaiting()) {
            report("Waiting for blocked slot retry");
            return;
        }
        Trade latest =
                positions.active.stream()
                        .max(Comparator.comparingLong(t -> t.updated)).orElse(positions.open.get(0));
        select(latest);
        monitor(active, now);
    }

    static String reconciliationBlocker(SlotBook positions, View v, long now) {
        for (Trade t : positions.open) {
            if (t.phase == Trade.Phase.REVIEW)
                return t.name + " • slot " + (t.slot + 1) + " • REVIEW • " + t.reason
                        + (t.awaitingReceipt() ? " • receipt evidence pending" : " • ownership check required")
                        + " • waiting " + Math.max(0, now - t.updated) / 1000 + "s";
            if (t.phase == Trade.Phase.HELD && v.inventory.getOrDefault(t.item, 0) != t.outstanding())
                return t.name + " • slot " + (t.slot + 1) + " • HELD • expected "
                        + t.outstanding() + ", observed " + v.inventory.getOrDefault(t.item, 0);
            if (t.abortAt > 0 && t.terminal.isEmpty())
                return t.name + " • slot " + (t.slot + 1) + " • " + t.phase
                        + " • cancellation unconfirmed";
        }
        return "Offer reconciliation pending • check managed GE slots and inventory";
    }

    private boolean ready() {
        return running
                && config.execute()
                && Microbot.isLoggedIn()
                && !Microbot.pauseAllScripts.get()
                && !Thread.currentThread().isInterrupted()
                && Rs2GrandExchange.isOpen()
                && !Rs2GrandExchange.isOfferScreenOpen();
    }

    static GrandExchangeSlots buySlot(SlotBook positions, View view, int item, GrandExchangeSlots[] slots) {
        if (slots != null) for (GrandExchangeSlots slot : slots)
            if (slot != null && positions.canOpen(view, slot.ordinal(), item)) return slot;
        return null;
    }

    private static boolean stillAvailable(int slot) {
        GrandExchangeSlots[] free = Rs2GrandExchange.getAvailableSlots();
        if (free != null) for (GrandExchangeSlots candidate : free)
            if (candidate != null && candidate.ordinal() == slot) return true;
        return false;
    }

    private boolean unchanged(View before, Trade trade, int held, SlotBook prior) {
        View after = snapshot();
        return ready()
                && after != null
                && account.equals(after.name)
                && before.world == after.world
                && before.coins == after.coins
                && after.capacity == before.capacity
                && after.spaces == before.spaces
                // Microbot sells through inventory and chooses the first free slot itself.
                && (trade.phase == Trade.Phase.SELL_INTENT
                        ? Rs2GrandExchange.getAvailableSlot() == GrandExchangeSlots.values()[trade.slot]
                        : stillAvailable(trade.slot))
                && prior.vacant(after, trade.slot)
                && (held != 0 || prior.canOpen(after, trade.slot, trade.item))
                && !after.occupied.contains(trade.item)
                && after.inventory.getOrDefault(trade.item, 0) == held;
    }

    private static boolean matches(MarketScan.Entry a, MarketScan.Entry b) {
        return b != null
                && a.quote == b.quote
                && a.quantity == b.quantity
                && a.prices.buy == b.prices.buy
                && a.prices.sell == b.prices.sell;
    }

    private void begin(View v, MarketScan.Entry pick) throws java.io.IOException {
        SlotBook before = book;
        StandaloneFlipperMarket.Quote q = pick.quote;
        if (!open() || !ready()) return;
        GrandExchangeSlots slot = buySlot(before, v, q.id, Rs2GrandExchange.getAvailableSlots());
        if (slot == null) {
            report("No verified vacant buy slot - refreshing offers");
            return;
        }
        active =
                new Trade(
                        q.id,
                        q.name,
                        pick.quantity,
                        pick.prices.buy,
                        pick.prices.sell,
                        slot.ordinal());
        Trade refunded = refunds.get(q.id);
        if (refunded != null) {
            active.buyReprices = refunded.buyReprices + 1;
            active.priorBuyId = refunded.id;
        }
        active.membershipKnown = true;
        active.membersItem = q.members;
        active.openingCapital = capital();
        active.submissionCoins = v.coins;
        active.legStarted = active.created;
        active.entryProfile = config.automatic() ? String.valueOf(config.riskProfile()) : "Manual";
        active.estimatedNet = pick.profit;
        active.estimatedMinutes = pick.minutes();
        if (refunded == null) {
            AdaptivePolicy policy = policy(before);
            var profile = policy.rules(q).pricing;
            ResearchSignal signal = pick.signal;
            var base = policy.entryPrices(q, profile);
            var prior = signal.original == null ? pick.prices : signal.original.prices(q, base);
            active.buyForecast = execution.predict(q, true, profile, !policy.marketAuto,
                    prior.buy == active.buy ? 100 : signal.validatedOffset,
                    active.requested, active.buy, active.created);
            if (active.buyForecast != null)
                active.buyForecast.saleTarget = prior.sell == active.sell ? 100 : signal.validatedOffset;
        }
        persist();
        // Re-run the same eligibility rules after the durable write, including live config changes.
        if (SessionPolicy.effectiveInvalid(config) != null
                || !research.verifyEntry()
                || !matches(pick, choose(System.currentTimeMillis(), before))
                || !unchanged(v, active, 0, before)
                || book.riskExposure > policy(before).budget
                || !current(pick)
                || (active.buyReprices > 0 && active.buyReprices > retryLimit())) {
            // This branch precedes processOffer. No order has been submitted.
            refunds.remove(q.id);
            active.discardUnsentBuy();
            persist();
            report("Quote or client changed - rescanning");
            return;
        }
        refunds.remove(q.id);
        report(
                (active.buyReprices > 0 ? "Rebidding " : "Buying ")
                        + q.name
                        + " at "
                        + active.buy
                        + " GP");
        boolean sent =
                Rs2GrandExchange.processOffer(
                        GrandExchangeRequest.builder()
                                .action(GrandExchangeAction.BUY)
                                .slot(slot)
                                .itemName(q.name)
                                .exact(true)
                                .quantity(active.requested)
                                .price(active.buy)
                                .build());
        if (!sent) review("Buy dispatch uncertain");
        else {
            active.dispatched = true;
            persist();
        }
        nextAction = System.currentTimeMillis() + 3000;
    }

    private int retryLimit() {
        return config.abortStale() && config.repriceStale()
                ? Math.min(10, Math.max(0, config.maxReprices()))
                : 0;
    }

    private int resaleTarget(Trade t, StandaloneFlipperMarket.Quote q) {
        if (!freshSale(q) || !OfferTiming.saleEvidence(t, q)) return 0;
        AdaptivePolicy p = policy(book);
        var prices = q.analysis.prices(q.low, q.high, p.rules(q).pricing);
        if (t.bankUnits > 0) return prices.sell;
        return ResearchSignal.evaluate(market.automated.snapshot.profiles.get(q.id), q,
                System.currentTimeMillis(), p).live(p.intelligence).prices(q, prices).sell;
    }

    private boolean freshSale(StandaloneFlipperMarket.Quote q) {
        long now = System.currentTimeMillis() / 1000;
        if (q == null || !market.current(q)) return false;
        AdaptivePolicy p = policy(book);
        AdaptivePolicy.Rules r = p.rules(q);
        return (!q.analysis.fiveMinuteOnly || !q.analysis.blocked(r.crash))
                && q.analysis.liquidity >= Math.max(1, r.volume)
                && (r.deviation <= 0 || p.observedDeviation(q) <= r.deviation)
                && StandaloneFlipperStrategy.fresh(q.lowTime, now, r.age)
                && StandaloneFlipperStrategy.fresh(q.highTime, now, r.age);
    }

    static String archiveRejection(
            History.ArchiveRequest request, Trade t, View v, boolean execute) {
        if (t == null || !t.id.equals(request.id) || t.phase != Trade.Phase.REVIEW)
            return "Selected trade is no longer the active REVIEW";
        if (t.purchased > 0 && request.originalGP == 0)
            return ReviewEvidence.conflict(t, v, execute);
        if (OrphanRecovery.legacy(t) && (execute || request.originalGP != 0)) {
            if (!execute) return "Enable Execute offers before confirming the legacy refund";
            if (request.originalGP <= 0) return "Original GP confirmation required";
            if (request.originalGP != v.coins)
                return "Confirmed " + request.originalGP + " GP but inventory has " + v.coins;
            if (request.originalGP < (long) t.requested * t.buy)
                return "Confirmed GP below buy commitment";
            if (AutomaticReview.matching(t, v)) return "Matching GE offer still present";
        } else {
            if (request.originalGP != 0) return "Cannot override existing transaction evidence";
            if (execute) return "Disable Execute offers to archive a manually settled trade";
            if (v.bank < 0) return "Open the bank and wait for live stock before archiving";
            if (AutomaticReview.matching(t, v)) return "Matching GE offer still present";
        }
        if (v.inventory.containsKey(t.item)) return "Inventory contains " + t.name;
        if (v.bankItems.getOrDefault(t.item, 0L) != 0) return "Bank contains " + t.name;
        return null;
    }

    private String handleArchive(History.ArchiveRequest request, View v, long now)
            throws java.io.IOException {
        if (book.open.stream().anyMatch(Trade::collecting)) return "Wait for pending collection";
        if (blocked) return "Ledger blocked - inspect the log before recovery";
        String refusal = archiveRejection(request, active, v, config.execute());
        if (refusal != null) return refusal;
        orphan = null;
        reviewSchedule.clear();
        if (request.originalGP > 0) {
            if (book.open.size() != 1)
                return "Wait for other transactions to settle before confirming GP";
            if (!sessionAllowed() || unsafeInterface() || !Microbot.isLoggedIn())
                return "Wait for a safe logged-in session and retry";
            if (Rs2Bank.isOpen()) return "Close the bank before confirming legacy recovery";
            orphan =
                    new OrphanRecovery(
                            active,
                            account,
                            v.world,
                            now,
                            config.reserve(),
                            config.budget(),
                            request.originalGP);
            orphanEpoch = -1;
            return "Original GP confirmed - checking GE and bank";
        }
        if (active.purchased > 0) {
            if (request.confirmed == null) {
                ReviewEvidence evidence = journal.inspect(active, v, now, last, lateReceipt);
                if (evidence == null) return "Journal evidence changed or inconsistent. Restart to verify.";
                history.confirmReview(evidence);
                return "Check the evidence for " + active.name + " before confirming";
            }
            View fresh = snapshot();
            Trade resolved = request.confirmed.resolve(active, fresh, config.execute(),
                    System.currentTimeMillis());
            if (resolved == null || !running || !Microbot.isLoggedIn()
                    || !Rs2Bank.verifyBankMirrorAfterOpen(false, closedBankEpoch)
                    || Rs2Bank.getBankLiveEpoch() != fresh.bankEpoch)
                return "Trade or bank evidence changed. Inspect again.";
            long released = SlotBook.exposure(active);
            active = resolved;
            persist();
            return resolved.name + " archived without profit. Released " + released
                    + " GP of exposure, " + book.reserved + " GP still committed";
        }
        View fresh = snapshot();
        if (fresh == null || !running || !Microbot.isLoggedIn() || !account.equals(fresh.name)
                || v.world != fresh.world || !fresh.freshBank || !Rs2Bank.isOpen()
                || !Rs2Bank.verifyBankMirrorAfterOpen(false, closedBankEpoch)
                || Rs2Bank.getBankLiveEpoch() != fresh.bankEpoch)
            return "Bank stock not verified - reopen the bank";
        refusal = archiveRejection(request, active, fresh, config.execute());
        if (refusal != null || AutomaticReview.matching(active, fresh))
            return refusal != null ? refusal : "Matching offer still present";
        v = fresh;
        Trade resolved = Trade.read(active.snapshot());
        boolean missing = OrphanRecovery.eligible(resolved);
        if (!resolved.archive(
                request.id,
                config.execute(),
                v.occupied.contains(active.item),
                v.inventory.getOrDefault(active.item, 0),
                v.bankItems.getOrDefault(active.item, 0L)))
            return "Trade or settings changed - retry";
        resolved.orphanRecovered = missing;
        active = resolved;
        persist();
        return resolved.name + " archived without profit, " + book.reserved + " GP still committed";
    }

    private OrphanRecovery orphan;
    private int orphanEpoch, reviewWorld;
    private final ReviewSchedule reviewSchedule = new ReviewSchedule();
    private final Set<String> inspectedStock = new HashSet<>();
    private final Map<String, Long> reviewReportAt = new HashMap<>();

    private void inspectPurchases(View v, long now) throws java.io.IOException {
        sessionAction = "Checking purchase evidence";
        if (!sessionAllowed() || !Microbot.isLoggedIn() || unsafeInterface()) {
            report("Waiting for safe purchase verification");
            return;
        }
        boolean bank = Rs2Bank.isOpen();
        boolean expired = automaticReview.expired(now);
        if (!expired) {
            if (!bank && !automaticReview.opening) {
                if (Rs2GrandExchange.isOpen()) {
                    Rs2GrandExchange.closeExchange();
                } else {
                    automaticReview.opening = true;
                    requestBank();
                }
                nextAction = now + 2000;
                report("Checking bank for missing purchases");
                return;
            }
            if (!bank || !v.freshBank || !Rs2Bank.verifyBankMirrorAfterOpen(false, closedBankEpoch)) {
                report("Waiting for fresh bank stock");
                return;
            }
            Trade recovered = automaticReview.inspect(book, v, now, journal, last, lateReceipt);
            if (automaticReview.sampling()) {
                report("Confirming bank, inventory and GP evidence");
                return;
            }
            if (recovered != null) {
                active = recovered;
                persist();
                recoveryStatus = recovered.missingStockQuarantined
                        ? "Missing stock isolated - " + recovered.name + " (cost reserved)"
                        : "Verified purchase - " + recovered.name;
            } else {
                publish();
                recoveryStatus = book.isolated.size() + " isolated, " + book.reserved
                        + " GP committed - see Managed slots";
            }
        } else recoveryStatus = "Bank check timed out - reopen bank for verification";
        boolean close = automaticReview.opening && bank;
        automaticReview.finish(now);
        history.feedback(recoveryStatus);
        report(recoveryStatus);
        if (close && sessionAllowed()) Rs2Bank.closeBank();
        nextAction = now + 1500;
    }

    private void recoverReview(View v, long now) throws java.io.IOException {
        Trade t = active;
        sessionAction = "Review";
        if (!sessionAllowed() || !Microbot.isLoggedIn() || unsafeInterface()) {
            recoveryStatus = "Waiting for safe verification";
            report(recoveryStatus);
            return;
        }
        if (orphan == null) {
            reviewWorld = v.world;
            Properties evidence = book.open.size() > 1 || last.containsKey("reviewBalance")
                    ? journal.refundEvidence(book, v.world, last) : new Properties();
            orphan = new OrphanRecovery(t, account, v.world, now, config.reserve(), config.budget());
            orphan.monitor(book, v.coins, evidence);
            orphanEpoch = -1;
        }
        boolean ge = Rs2GrandExchange.isOpen(), bank = Rs2Bank.isOpen();
        boolean live =
                bank
                        && v.freshBank && v.bank >= 0
                        && Rs2Bank.verifyBankMirrorAfterOpen(orphanEpoch < 0, orphanEpoch);
        OrphanRecovery.Action action = orphan.observe(t, v, now, ge, bank, live);
        if (showing
                && !orphan.status.equals(recoveryStatus)
                && !(OrphanRecovery.legacy(t) && orphan.needsConfirmation())) {
            history.feedback(orphan.status);
        }
        recoveryStatus = orphan.status;
        report(
                action == OrphanRecovery.Action.MANUAL
                        ? "Inspect in dashboard - Transactions"
                        : "Checking " + t.name);
        if (!sessionAllowed()) return;
        switch (action) {
            case OPEN_GE:
                open();
                nextAction = now + 2000;
                break;
            case CLOSE_GE:
                Rs2GrandExchange.closeExchange();
                nextAction = now + 2000;
                break;
            case OPEN_BANK:
                orphanEpoch = Rs2Bank.getBankLiveEpoch();
                requestBank();
                nextAction = now + 2500;
                break;
            case ARCHIVE:
                View check = snapshot();
                if (check == null
                        || !sessionAllowed()
                        || !Microbot.isLoggedIn()
                        || unsafeInterface()
                        || !Rs2Bank.isOpen()
                        || Rs2GrandExchange.isOpen()
                        || !check.freshBank || check.bankEpoch != Rs2Bank.getBankLiveEpoch()
                        || !Rs2Bank.verifyBankMirrorAfterOpen(orphanEpoch < 0, orphanEpoch)
                        || orphan.observe(t, check, System.currentTimeMillis(), false, true, true)
                                != OrphanRecovery.Action.ARCHIVE) return;
                Trade resolved = Trade.read(orphan.selected(t).snapshot());
                orphan.archive(resolved);
                active = resolved;
                persist();
                recoveryStatus = "Archived zero-fill " + resolved.name + " - "
                        + book.reserved + " GP still committed";
                history.feedback(recoveryStatus);
                sessionAction = "Resuming scan";
                report(recoveryStatus);
                if (sessionAllowed() && Rs2Bank.isOpen()) Rs2Bank.closeBank();
                nextAction = System.currentTimeMillis() + 2000;
                break;
            case MANUAL:
                sessionAction = "Manual review";
                String reviewProblem = orphan.status + " | Check Transactions";
                reviewSchedule.defer(t, v.world, now, reviewProblem);
                if (t.stockReview()) inspectedStock.add(t.id);
                LOG.info("Standalone Flipper | review item={} reason={} reserved={} matchingGE={}"
                                + " inventory={} liveBank={} inventoryGP={} bankGP={} decision={}",
                        t.name, t.reason, SlotBook.exposure(t),
                        AutomaticReview.matching(t, v), v.inventory.getOrDefault(t.item, 0),
                        live ? v.bankItems.getOrDefault(t.item, 0L) : "unknown",
                        v.coins, live ? v.bank : "unknown", reviewProblem);
                orphan = null;
                if (orphanEpoch >= 0 && bank && sessionAllowed()) {
                    Rs2Bank.closeBank();
                    nextAction = now + 1500;
                }
                break;
            default:
                break;
        }
    }

    private void commitReceipt(Trade candidate, long gp) throws java.io.IOException {
        active = candidate;
        RebidLedger staged = refunds.copy();
        // Delayed evidence settles accounting only. Never renew a stale rebid permission.
        Trade previous = trades.get(candidate.id);
        int limit = previous != null && previous.awaitingReceipt() ? 0 : retryLimit();
        boolean rebid = staged.settled(candidate, gp, limit);
        persist(staged);
        if (previous != null && previous.awaitingReceipt())
            recoveryStatus = candidate.name + " • " + candidate.phase + " • "
                    + (candidate.reason.isEmpty() ? "Verified delayed receipt" : candidate.reason);
        if (rebid) recoveryStatus = "Full refund verified - comparing new bids";
        report(recoveryStatus);
    }

    private void reconcile(View v, long now) throws java.io.IOException {
        Trade t = active;
        if (t.slot >= v.capacity && t.phase != Trade.Phase.HELD) {
            report("Owned slot inaccessible on this world");
            return;
        }
        int held = v.inventory.getOrDefault(t.item, 0);
        Trade.Offer offer = v.offers.get(t.slot);
        for (Trade.Offer other : v.offers.values()) {
            if (other.item == t.item && other.slot != t.slot) {
                review(t.collecting() ? "Slot changed during collection" : "Ambiguous matching offers");
                return;
            }
        }
        if (t.collecting()) {
            if (offer != null && offer.item != t.item) {
                // A different occupant provides no collection evidence. Use the delayed
                // two-snapshot path, including the original account/world and GP checks.
                review("Collection unconfirmed");
                return;
            }
            if (v.occupied.contains(t.item) && offer == null) {
                review("Slot changed during collection");
                return;
            }
            if (offer != null) {
                if (!t.sameCollection(offer)) review("Slot changed during collection");
                else if (now - t.updated > 15000) review("Collection unconfirmed");
                else report("Waiting for collection");
                return;
            }
            // A restored collection can bypass REVIEW if the slot cleared while offline.
            // Send it through fresh, repeated observations before accepting the receipt.
            if (lateReceipt.interrupted(t) || book.ambiguousCredit(t, v)
                    || (t.receiptStarted > 0 && t.receiptWorld > 0
                            && (v.world != t.receiptWorld || now < t.receiptStarted
                                    || now - t.receiptStarted > 10000))) {
                review("Collection unconfirmed");
                return;
            }
            Trade candidate = Trade.read(t.snapshot());
            candidate.settle(held, v.coins, retryLimit());
            if (candidate.phase == Trade.Phase.REVIEW && now - t.updated < 10000) {
                report("Waiting for inventory settlement");
                return;
            }
            commitReceipt(candidate, v.coins);
            return;
        }
        if (t.phase == Trade.Phase.HELD) {
            if (held != t.outstanding() || v.occupied.contains(t.item)) {
                review("Stock mismatch");
                return;
            }
            if (freeSlots <= 0) {
                report("Waiting for a free sale slot");
                return;
            }
            if (!open() || !ready()) return;
            GrandExchangeSlots slot = Rs2GrandExchange.getAvailableSlot();
            SlotBook prior = book;
            if (slot == null || !prior.vacant(v, slot.ordinal())) {
                report("Waiting for verified sale slot");
                return;
            }
            boolean recovery = t.recoveryHold();
            boolean retry = t.retrySale();
            StandaloneFlipperMarket.Quote quote = null;
            int price = t.sell;
            if (recovery) {
                quote = market.quote(t.item);
                price = recoveryPrice(t, quote, v, now);
                if (price <= 0) {
                    report("Waiting for price recovery - " + t.name);
                    return;
                }
            } else if (retry) {
                if (SessionPolicy.effectiveInvalid(config) != null) {
                    report("Check settings before repricing");
                    return;
                }
                if (t.reprices >= retryLimit()) {
                    report(t.name + " held • repricing limit reached, preserving stock");
                    return;
                }
                quote = market.quote(t.item);
                int target = resaleTarget(t, quote);
                if (target <= 0 || target >= t.sell) {
                    report("Waiting for a lower verified sale target");
                    return;
                }
                price = t.replacement(target, config.maxLossGp());
            }
            if (!t.permits(price, config.maxLossGp())) {
                review("No sale price within loss limit");
                return;
            }
            if (t.bankUnits > 0) {
                var current = market.quote(t.item);
                if (current == null || excludedItems().contains(t.item) || (current.members && (v.capacity != 8 || !config.allowMembers()))
                        || !freshSale(current) || !current.name.equals(t.name)
                        || (long) price * t.outstanding() > Integer.MAX_VALUE - v.coins) {
                    report("Check bank sale price, membership, fresh quote and GP room");
                    return;
                }
            }
            Trade checkpoint = trades.get(t.id);
            t.beginSale(slot.ordinal(), price, recovery && HoldRecovery.finalListing(t, price, retryLimit()));
            t.legStarted = now;
            if (t.firstSaleAt == 0) {
                t.firstSaleAt = now;
                var entry = t.buyForecast;
                if (entry != null && entry.valid() && entry.verified > 0 && !t.recovered)
                    t.sellForecast = execution.predict(market.quote(t.item), false, entry.profile,
                            entry.manual, entry.saleTarget, t.outstanding(), price, now);
            }
            persist();
            if (!unchanged(v, t, t.outstanding(), prior)
                    || !t.permits(price, config.maxLossGp())
                    || (recovery && recoveryPrice(checkpoint, quote, v, System.currentTimeMillis()) != price)
                    || (retry && (t.reprices > retryLimit() || !freshSale(quote)))) {
                active = t.restoreUnsentSale(checkpoint);
                persist();
                retryAfter.put(t.id, System.currentTimeMillis() + 4000);
                report("Sale not sent - rechecking stock and price");
                return;
            }
            report("Selling " + t.name);
            boolean sent =
                    Rs2GrandExchange.processOffer(
                            GrandExchangeRequest.builder()
                                    .action(GrandExchangeAction.SELL)
                                    .slot(slot)
                                    .itemName(t.name)
                                    .exact(true)
                                    .quantity(t.outstanding())
                                    .price(t.sell)
                                    .build());
            if (!sent) review("Sell dispatch uncertain");
            else {
                t.dispatched = true;
                persist();
            }
            nextAction = System.currentTimeMillis() + 3000;
            return;
        }
        // A reused slot is missing our order. Never observe or act on its new occupant.
        if (offer != null && offer.item != t.item) offer = null;
        if (offer == null && now - t.updated < 10000) {
            report("Waiting for offer confirmation");
            return;
        }
        if (offer == null || held != 0) {
            review(OrphanRecovery.MISSING);
            return;
        }
        if (t.phase == Trade.Phase.BUY_INTENT
                && t.submissionCoins > 0
                && t.submissionCoins - v.coins != (long) t.buy * t.requested) {
            if (now - t.updated < 10000) report("Waiting for purchase debit");
            else review("Purchase debit does not match intent");
            return;
        }
        if (!t.terminal.isEmpty() && !t.terminal.equals(offer.state)) {
            review("Terminal state changed");
            return;
        }
        // A newly dispatched sale may temporarily expose an earlier offer snapshot.
        // Allow a bounded confirmation window without changing cumulative accounting.
        if (t.phase == Trade.Phase.SELL_INTENT && t.dispatched
                && now >= t.updated && now - t.updated < 10000) {
            Trade observed = Trade.read(t.snapshot());
            observed.observe(offer);
            if (observed.phase == Trade.Phase.REVIEW) {
                report("Waiting for consistent sale confirmation - " + t.name);
                return;
            }
        }
        boolean firstDebit = t.phase == Trade.Phase.BUY_INTENT;
        t.observe(offer);
        if (t.phase == Trade.Phase.BUYING || t.phase == Trade.Phase.SELLING)
            t.offerWorld = v.world;
        RebidLedger staged = refunds;
        if (firstDebit) {
            staged = refunds.copy();
            staged.debit(t, v.coins);
        }
        persist(staged);
        if (t.phase == Trade.Phase.REVIEW) {
            report(t.reason);
            return;
        }
        ownedSlots = book.owned(v);
        if (t.terminal.isEmpty()) {
            monitor(t, now);
            return;
        }
        sessionAction = "Settlement";
        if (!SlotBook.canCollect(offer, v)) {
            report("Waiting for inventory or GP stack capacity");
            return;
        }
        // The confirmation may have changed the journal and slot book.
        // Re-enter collection on the next fresh snapshot, not the pre-confirmation view.
        if (firstDebit) return;
        if (!open() || !ready()) return;
        globalCollect(v, now);
    }

    static Trade pendingCollectionIntent(SlotBook positions) {
        return positions.open.stream()
                .filter(t -> t.phase == Trade.Phase.BUY_INTENT || t.phase == Trade.Phase.SELL_INTENT)
                .findFirst().orElse(null);
    }

    private boolean globalCollect(View v, long now) throws java.io.IOException {
        Trade pending = book.open.stream().filter(t -> t.collecting() && t.collectBatch != null)
                .findFirst().orElse(null);
        List<Trade> rows = new ArrayList<>();
        if (pending != null) {
            for (Trade t : trades.values()) if (pending.collectBatch.equals(t.collectBatch)) rows.add(t);
            int committedSize = rows.stream().mapToInt(t -> t.batchSize).max().orElse(0);
            boolean inconsistentSize = rows.stream().anyMatch(t -> t.batchSize != committedSize);
            if (rows.size() < committedSize || inconsistentSize) {
                // A crash during preparation cannot have dispatched the widget.
                // Rebuild only when every persisted receipt is still present,
                // the inventory is unchanged, and the original GP baseline matches.
                if (v.coins != pending.batchBase || rows.stream().anyMatch(t ->
                        !t.collecting() || !t.sameCollection(v.offers.get(t.slot))
                                || t.receiptWorld != v.world || v.inventory.containsKey(t.item))) {
                    report("Incomplete global batch - original receipt evidence missing");
                    return true;
                }
                List<Trade> rebuilt = GlobalCollection.prepare(book, v, now);
                if (rebuilt.size() < committedSize || rows.stream().anyMatch(t ->
                        rebuilt.stream().noneMatch(n -> n.id.equals(t.id)))) {
                    report("Incomplete global batch - waiting for all terminal receipts");
                    return true;
                }
                // Preserve group identity while appending missing checkpoints.
                // Existing rows retain their original common timestamp and count.
                if (rebuilt.size() != committedSize) {
                    report("Incomplete global batch - terminal offer set changed");
                    return true;
                }
                for (Trade t : rebuilt) {
                    t.collectBatch = pending.collectBatch;
                    t.receiptStarted = pending.receiptStarted;
                    if (rows.stream().noneMatch(old -> old.id.equals(t.id))
                            || rows.stream().anyMatch(old -> old.id.equals(t.id)
                                    && old.batchSize != committedSize)) {
                        active = t;
                        persist();
                    }
                }
                rows = rebuilt;
            }
            if (rows.size() != committedSize || rows.stream().anyMatch(t -> t.batchSize != committedSize)) {
                report("Global collection checkpoint incomplete - batch=" + pending.collectBatch
                        + " persisted=" + rows.size() + " expected=" + committedSize);
                return true;
            }
            List<Trade> missing = GlobalCollection.missingReceipts(rows, trades.values(), v, retryLimit());
            if (!missing.isEmpty()) {
                for (Trade result : missing) {
                    active = result;
                    RebidLedger staged = refunds.copy();
                    staged.clear();
                    persist(staged);
                }
                report("Global collection recovered - " + missing.size() + " missing receipts");
                return true;
            }
            long earlyCredit = 0;
            for (Trade t : trades.values())
                if (pending.collectBatch.equals(t.earlySaleBatch)) earlyCredit += t.earlySaleBatchCredit;
            if (earlyCredit == 0) {
                Trade early = GlobalCollection.earlySaleReceipt(rows, trades.values(), v);
                if (early != null) {
                    active = early;
                    persist();
                    earlyCredit = early.earlySaleBatchCredit;
                    LOG.info("Standalone Flipper | verified early sale receipt item={} credit={} batch={}",
                            early.item, earlyCredit, pending.collectBatch);
                }
            }
            List<Trade> delivered = GlobalCollection.verifiedSubset(rows, v, earlyCredit);
            if (!delivered.isEmpty()) {
                List<Trade> results = new ArrayList<>();
                for (Trade t : delivered) {
                    Trade result = GlobalCollection.settle(t, v, retryLimit());
                    if (result.phase == Trade.Phase.REVIEW && !result.stockReview()) {
                        report("Global collection receipt requires verification - " + t.name);
                        return true;
                    }
                    results.add(result);
                }
                for (Trade result : results) {
                    active = result;
                    RebidLedger staged = refunds.copy();
                    staged.clear();
                    persist(staged);
                }
                report("Global collection reconciled - " + results.size()
                        + " newly verified of " + rows.size() + " offers");
                return true;
            }
            if (!GlobalCollection.live(rows, v)) {
                List<Trade> expanded = GlobalCollection.expand(book, rows, v, now);
                if (expanded.isEmpty()) {
                    Trade detached = GlobalCollection.detachExpired(rows, v, now);
                    if (detached != null) {
                        active = detached;
                        persist();
                        report("Detached unresolved receipt - " + detached.name + " (capital reserved)");
                        return true;
                    }
                    report("Global collection pending - " + GlobalCollection.pendingBlocker(rows, v));
                    return true;
                }
                for (Trade t : expanded) {
                    active = t;
                    persist();
                }
                rows = expanded;
                LOG.info("Standalone Flipper | expanded pending global collection offers={}", rows.size());
            }
            if (now - pending.receiptStarted < 5000) return true;
        } else {
            if (v.offers.values().stream().noneMatch(GlobalCollection::terminal)) return false;
            if (book.open.stream().anyMatch(t -> t.collecting() && !t.sameCollection(v.offers.get(t.slot))))
                return false; // Finish a legacy isolated receipt before collecting again.
            rows = GlobalCollection.prepare(book, v, now);
            if (rows.isEmpty()) {
                report("Global collection blocked - " + GlobalCollection.blocker(book, v));
                return true;
            }
            if (!open() || !ready() || collectInventoryBounds() == null) {
                report("Waiting for Collect to inventory widget");
                return true;
            }
            for (Trade t : rows) {
                active = t;
                persist();
            }
        }
        View current = snapshot();
        if (current != null && account.equals(current.name) && ready()
                && GlobalCollection.live(rows, current)) {
            java.awt.Rectangle bounds = collectInventoryBounds();
            if (bounds != null && !bounds.isEmpty()) {
                Microbot.doInvoke(new NewMenuEntry()
                        .option("Collect to inventory").target("").identifier(1)
                        .type(MenuAction.CC_OP).param0(0).param1(30474246)
                        .itemId(-1).forceLeftClick(false), bounds);
                LOG.info("Standalone Flipper | global collect widget=30474246 action=Collect to inventory offers={}", rows.size());
                nextAction = System.currentTimeMillis() + 5000;
                return true;
            }
        }
        report("Global collection waiting for verified overview widget");
        return true;
    }

    static boolean singleCollectable(View v, int slot) {
        if (v == null || !v.offers.containsKey(slot)) return false;
        for (Trade.Offer offer : v.offers.values()) {
            if (offer.slot != slot && !"BUYING".equals(offer.state) && !"SELLING".equals(offer.state))
                return false;
        }
        return true;
    }

    private java.awt.Rectangle collectInventoryBounds() {
        return Microbot.getClientThread().runOnClientThreadOptional(() -> {
            Widget root = client.getWidget(465, 6);
            if (root == null || root.isHidden()) return null;
            Widget action = root.getChild(0);
            if (action == null || action.isHidden() || action.getActions() == null
                    || action.getActions().length == 0
                    || !"Collect to inventory".equalsIgnoreCase(action.getActions()[0])) return null;
            return action.getBounds();
        }).orElse(null);
    }

    private boolean open() {
        if (Rs2GrandExchange.isOpen()) return true;
        if (!sessionAllowed() || unsafeInterface() || Rs2Bank.isOpen()
                || !access.request(ExchangeAccess.Target.CLERK, System.currentTimeMillis())) {
            report("Waiting for GE clerk or clear interface");
            return false;
        }
        report("Opening GE at clerk");
        boolean dispatched = Rs2GrandExchange.openExchange();
        LOG.debug("Standalone Flipper | open GE dispatched={}", dispatched);
        nextAction = System.currentTimeMillis() + 3000;
        return false;
    }

    private Set<Integer> excludedItems() {
        Set<Integer> excluded = new HashSet<>();
        for (String token : config.excludedIds().split(",")) {
            try {
                excluded.add(Integer.parseInt(token.trim()));
            } catch (NumberFormatException ignored) {
            }
        }
        return excluded;
    }

    private MarketScan.Entry choose(long now) {
        return choose(now, book);
    }

    private MarketScan.Entry choose(long now, SlotBook positions) {
        return choose(now, positions, policy(positions), 0);
    }

    private MarketScan.Entry choose(long now, SlotBook positions, AdaptivePolicy p, int released) {
        boolean simulate = released > 0;
        if (research.paused()) {
            if (!simulate) scan = MarketScan.EMPTY;
            return null;
        }
        int cash = simulate ? Math.min(released, p.cash) : p.cash;
        boolean members =
                config.allowMembers()
                        && Microbot.getClientThread()
                                .runOnClientThreadOptional(
                                        () -> client.getWorldType().contains(WorldType.MEMBERS))
                                .orElse(false);
        Set<Integer> excluded = excludedItems();
        cooldown.entrySet().removeIf(e -> e.getValue() <= now);
        int slots = positions.entrySlots(freeSlots, capacity);
        MarketScan.Top top = new MarketScan.Top(simulate ? 0 : slots, p.minTotal);
        Concentration.Remaining caps = new Concentration.Remaining(research.caps,
                Math.min(p.budget, p.total), positions);
        ScanAudit audit = new ScanAudit();
        int eligible = 0;
        AutoResearch.Snapshot observations = market.automated.snapshot;
        StrategyBook strategies = market.tape.strategies;
        var candidates = market.quotes();
        // Never mix a new feed with an earlier capital decision during dispatch revalidation.
        if (p.capitalAuto && p.observedRisk != market.risk.forWorld(members)) return null;
        for (int pass = 0; pass < 2; pass++) {
            for (StandaloneFlipperMarket.Quote q : candidates) {
                audit.visit();
                ScanAudit.Reason blocked = positions.items.contains(q.id) ? ScanAudit.Reason.MANAGED
                        : inventoryIds.contains(q.id) ? ScanAudit.Reason.INVENTORY
                        : occupiedItemIds.contains(q.id) ? ScanAudit.Reason.OCCUPIED
                        : q.members && !members ? ScanAudit.Reason.MEMBERS
                        : excluded.contains(q.id) ? ScanAudit.Reason.EXCLUDED
                        : p.capitalAuto && p.protection.model.percent(q.id) == 0 ? ScanAudit.Reason.ITEM_RISK : null;
                if (blocked != null) {
                    if (blocked == ScanAudit.Reason.ITEM_RISK)
                        audit.riskBlock(p.protection.model.items.get(q.id));
                    audit.reject(blocked, q);
                    continue;
                }
                AdaptivePolicy.Rules r = p.rules(q);
                if (q.analysis.liquidity < Math.max(1, r.volume) && pass == 0) {
                    audit.reject(ScanAudit.Reason.FLOW, q);
                    if (!simulate) {
                        int floor = p.retryFloor(q, now);
                        String reason = p.retryBlock(q, floor);
                        audit.flow(q, r.volume, floor, reason);
                        if (slots > 0 && cash > 0 && reason == null) audit.consider(q);
                    }
                    continue;
                }
                if (r.deviation > 0 && p.observedDeviation(q) > r.deviation) {
                    audit.reject(ScanAudit.Reason.DEVIATION, q);
                    continue;
                }
                if (!StandaloneFlipperStrategy.fresh(q.lowTime, now / 1000, r.age)) {
                    audit.reject(ScanAudit.Reason.STALE_LOW, q);
                    continue;
                }
                if (!StandaloneFlipperStrategy.fresh(q.highTime, now / 1000, r.age)) {
                    audit.reject(ScanAudit.Reason.STALE_HIGH, q);
                    continue;
                }
                if (p.crashBlocked(q, r.crash, now)) {
                    audit.reject(ScanAudit.Reason.CRASH, q);
                    continue;
                }
                int remaining = limits.remaining(q.id, q.limit, now);
                if (remaining == 0) {
                    audit.reject(ScanAudit.Reason.BUY_LIMIT, q);
                    continue;
                }
                if (ranking.excluded(q.id, now)) {
                    audit.reject(ScanAudit.Reason.PERFORMANCE, q);
                    continue;
                }
                MarketAnalysis.Prices base = p.entryPrices(q, r.pricing);
                Intelligence switches = p.intelligence;
                ResearchSignal raw = switches.data || switches.pricing || switches.timing
                        ? ResearchSignal.evaluate(observations.profiles.get(q.id), q, now, p) : ResearchSignal.NONE;
                ResearchSignal normal = raw.live(switches);
                MarketAnalysis.Prices prior = normal.prices(q, base);
                Trade refunded = refunds.get(q.id);
                boolean rebid = refunded != null;
                // Keep repricing and exits independent of simulated strategy results.
                ResearchSignal adapted = switches.pricing
                        ? raw.forEntry(strategies, execution, q, now, p, r.pricing, rebid) : raw;
                ResearchSignal signal = adapted == raw ? normal : adapted.live(switches);
                MarketAnalysis.Prices prices = signal == normal ? prior : signal.prices(q, base);
                if (rebid
                        ? refunded.buyReprices >= retryLimit()
                                || !refunded.matchesRebid(q, base.buy, now)
                                || !refunded.matchesRebid(q, prices.buy, now)
                        : cooldown.containsKey(q.id)) {
                    audit.reject(rebid ? ScanAudit.Reason.REBID : ScanAudit.Reason.COOLDOWN, q);
                    continue;
                }
                long margin = StandaloneFlipperStrategy.margin(prices.buy, prices.sell);
                long baseline = StandaloneFlipperStrategy.margin(base.buy, base.sell);
                long priorMargin = StandaloneFlipperStrategy.margin(prior.buy, prior.sell);
                if (Math.min(priorMargin, Math.min(baseline, margin)) < Math.max(1, r.margin)) {
                    audit.reject(ScanAudit.Reason.MARGIN, q);
                    continue;
                }
                int qty =
                        StandaloneFlipperStrategy.quantity(
                                Math.min(cash, signal.allocation(r.allocation)),
                                Math.max(0, p.budget),
                                prices.buy,
                                remaining,
                                Math.max(1, r.quantity),
                                q.analysis.liquidity);
                if (pass == 1) qty = p.retryQuantity(q, qty);
                if (rebid) qty = Math.min(qty, refunded.requested);
                int categoryCash = caps.cash(q.name);
                int ceiling = categoryCash / prices.buy;
                if (signal != normal) {
                    // A wider spread may not rescue an ineligible order or increase its quantity.
                    int priorCash = Math.min(categoryCash, Math.min(cash, normal.allocation(r.allocation)));
                    qty = Math.min(qty, priorCash / prior.buy);
                }
                if (qty > ceiling) {
                    if (ceiling > 0) audit.capped++;
                    qty = ceiling;
                }
                long profit = margin * qty;
                if (qty <= 0) {
                    audit.reject(cash < prices.buy ? ScanAudit.Reason.CASH
                            : ceiling == 0 ? ScanAudit.Reason.CONCENTRATION : ScanAudit.Reason.ALLOCATION, q);
                    continue;
                }
                if (margin * 10000L < (long) r.roi * prices.buy
                        || priorMargin * 10000L < (long) r.roi * prior.buy
                        || baseline * 10000L < (long) r.roi * base.buy) {
                    audit.reject(ScanAudit.Reason.ROI, q);
                    continue;
                }
                if (profit < p.minTotal || priorMargin * qty < p.minTotal
                        || baseline * Math.min(qty, Math.min(categoryCash, Math.min(cash, r.allocation))
                                / base.buy) < p.minTotal) {
                    audit.reject(ScanAudit.Reason.MIN_NET, q);
                    continue;
                }
                eligible++;
                double rank = ranking.hourly(q, margin, qty);
                double completion = switches.data && p.marketAuto && !rebid
                        ? execution.completionWeight(q, r.pricing,
                                prior.buy == prices.buy ? 100 : signal.validatedOffset,
                                prior.sell == prices.sell ? 100 : signal.validatedOffset, now) : 1;
                top.add(new MarketScan.Entry(q, prices, qty, remaining, profit, rank,
                        ranking.cycleFactor(q.id), signal, PortfolioPlan.Factors.NEUTRAL,
                        Math.min(baseline, priorMargin), completion));
            }
            if (pass != 0 || simulate || eligible > 0) break;
            candidates = audit.secondary();
            if (candidates.isEmpty()) break;
        }
        int scanned = audit.scanned();
        if (simulate) return top.snapshot(now, scanned, eligible, "").best();
        audit.skipped(eligible, slots, cash, p.marketAuto);
        List<String> details = audit.details();
        String filters = (cash == 0 ? p.capitalReason() + " | " : "") + String.join(" | ", details);
        MarketScan result =
                new PortfolioPlan(top.snapshot(now, scanned, eligible, filters), cash,
                        slots, p.minTotal, ranking, positions, caps,
                        p.intelligence.portfolio(market.tape.portfolio), p.capitalAuto, p.protection, p.freeMarketRoom())
                        .build().audited(details);
        StandaloneFlipperConfig.Pricing strategy =
                result.best() == null
                        ? (p.marketAuto ? p.profile : config.pricingStrategy())
                        : p.rules(result.best().quote).pricing;
        boolean bestWasVisible = scan.best() != null;
        scan = result;
        if (showing && running && (now >= nextTable || (bestWasVisible && result.best() == null))) {
            history.opportunities(
                    result,
                    strategy,
                    result.best() == null ? "No candidates" : result.best().signal.explain()
                            + " | " + ranking.explain(result.best().quote));
            nextTable = now + 5000;
        }
        MarketScan.Entry best = result.best();
        if (now >= nextScanLog) {
            nextScanLog = now + 30000;
            LOG.info(
                    "Standalone Flipper | scan market={} scanned={} eligible={} coins={} members={}"
                        + " candidate={} buy={} sell={} qty={} net={} estimatedGpHour={} strategy={}"
                        + " inventory={} budget={} exposure={} capitalReason={} {} slots={} holds={} filters={}",
                    market.status(), scanned, eligible, cash, members,
                    best == null ? "-" : best.quote.name,
                    best == null ? 0 : best.prices.buy,
                    best == null ? 0 : best.prices.sell,
                    best == null ? 0 : best.quantity,
                    best == null ? 0 : best.profit,
                    best == null ? 0 : Math.round(best.hourly),
                    strategy, availableCoins, p.budget, positions.riskExposure, p.capitalReason(),
                    p.ceilingSource(), slots, positions.parked(), result.filters);
        }
        return best;
    }

    // A tick can unwind after shutdown. It owns the last reference until it leaves.
    private void releaseFeed() {
        market = null;
        marketState = "Stopped";
        scan = MarketScan.EMPTY;
        comparisons.clear();
    }

    @Override
    public synchronized void shutdown() {
        if (!workers.stop()) return;
        currentTicket = 0;
        running = false;
        dashboardRequested.set(false);
        presentationVerified = false;
        snapshotFailure = "Plugin stopped";
        presentation = PresentationSnapshot.unavailable(runtimeSeconds(), presentationStatus());
        try {
            logoutTitle.clear();
            history.close();
        } finally {
            try {
                super.shutdown();
            } finally {
                if (market != null) market.close();
                if (workers.idle()) releaseFeed();
            }
        }
        scan = MarketScan.EMPTY;
        nextLogoutCheck = 0;
        status = "Stopped";
        LOG.info(
                "Standalone Flipper | stopped transaction={} market={}",
                transactionState,
                marketState);
    }
}
