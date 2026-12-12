package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import com.google.inject.Inject;

import net.runelite.api.Client;
import net.runelite.api.GrandExchangeOffer;
import net.runelite.api.GrandExchangeOfferState;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.WorldType;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.Script;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.grandexchange.GrandExchangeAction;
import net.runelite.client.plugins.microbot.util.grandexchange.GrandExchangeRequest;
import net.runelite.client.plugins.microbot.util.grandexchange.GrandExchangeSlots;
import net.runelite.client.plugins.microbot.util.grandexchange.Rs2GrandExchange;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.concurrent.TimeUnit;

public final class StandaloneFlipperScript extends Script {
    private static final Logger LOG = LoggerFactory.getLogger(StandaloneFlipperScript.class);
    private final Client client;
    private final StandaloneFlipperConfig config;
    private volatile StandaloneFlipperMarket market;
    private final Map<Integer, Long> cooldown = new HashMap<>();
    private volatile String status = "Starting", recommendation = "-";
    private volatile long expectedProfit;
    private volatile long startedAt;
    private volatile int scanCount, eligibleCount, availableCoins, occupiedSlots;
    private volatile int candidateQuantity, candidateBuy, candidateSell;
    private long nextStatusLog, nextScanLog, nextErrorLog;
    private String previousStatus = "";

    long runtimeSeconds() {
        long start = startedAt;
        return start == 0
                ? 0
                : TimeUnit.NANOSECONDS.toSeconds(Math.max(0, System.nanoTime() - start));
    }

    int scanCount() {
        return scanCount;
    }

    int eligibleCount() {
        return eligibleCount;
    }

    int availableCoins() {
        return availableCoins;
    }

    int occupiedSlots() {
        return occupiedSlots;
    }

    int candidateQuantity() {
        return candidateQuantity;
    }

    int candidateBuy() {
        return candidateBuy;
    }

    int candidateSell() {
        return candidateSell;
    }

    String marketStatus() {
        return market == null ? "Starting" : market.status();
    }

    long marketAgeSeconds() {
        return market == null ? -1 : market.ageSeconds();
    }

    boolean executionEnabled() {
        return config.execute();
    }

    private void report(String value) {
        status = value;
        long now = System.currentTimeMillis();
        if (!value.equals(previousStatus) || now >= nextStatusLog) {
            LOG.info(
                    "Standalone Flipper | status={} mode={} itemId={} quantity={} occupiedSlots={}"
                            + " coins={}",
                    value,
                    config.execute() ? "AUTO" : "SCAN",
                    active == null ? 0 : active.item,
                    active == null ? 0 : active.requested,
                    occupiedSlots,
                    availableCoins);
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
        return status;
    }

    String recommendation() {
        return recommendation;
    }

    long expectedProfit() {
        return expectedProfit;
    }

    public boolean run() {
        if (running) return false;
        running = true;
        sessionStart = System.currentTimeMillis();
        journal = null;
        account = null;
        active = null;
        blocked = false;
        cooldown.clear();
        startedAt = System.nanoTime();
        previousStatus = "";
        nextStatusLog = nextScanLog = nextErrorLog = 0;
        report("Starting market worker");
        LOG.info("Standalone Flipper | worker identity={}", System.identityHashCode(this));
        LOG.info(
                "Standalone Flipper v{} startup | execute={} budget={} minMargin={} minVolume={}"
                        + " maxQuantity={} allowMembers={} excludedIds={}",
                StandaloneFlipperPlugin.VERSION,
                config.execute(),
                config.budget(),
                config.minMargin(),
                config.minVolume(),
                config.maxQuantity(),
                config.allowMembers(),
                config.excludedIds());
        market = new StandaloneFlipperMarket();
        market.start();
        mainScheduledFuture =
                scheduledExecutorService.scheduleWithFixedDelay(
                        this::safeTick, 0, 1000, TimeUnit.MILLISECONDS);
        return true;
    }

    private Ranking ranking = new Ranking(Collections.emptyList());
    volatile String explanation = "";
    private final History history = new History();
    private Map<String, Trade> trades = new LinkedHashMap<>();
    private StandaloneFlipperJournal journal;
    private Properties last = new Properties();
    private Trade active;
    private String account;
    private long nextAction, sessionStart;
    private volatile boolean running;
    private boolean blocked, showing;
    private Set<Integer> occupiedItemIds = Collections.emptySet();
    private Set<Integer> inventoryIds = Collections.emptySet();
    private volatile int freeSlots, ownedSlots;
    volatile long bankCoins = -1;
    volatile Trade display;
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

    int capital() {
        return Math.min(
                Math.max(0, config.budget()),
                Math.max(0, availableCoins - Math.max(0, config.reserve())));
    }

    boolean showSession() {
        return config.showSession();
    }

    boolean showLifetime() {
        return config.showLifetime();
    }

    private static final class View {
        String name;
        int capacity, spaces;
        long coins, bank = -1;
        Map<Integer, Long> bankItems = new HashMap<>();
        Map<Integer, Integer> inventory = new HashMap<>();
        Map<Integer, Trade.Offer> offers = new HashMap<>();
        Set<Integer> occupied = new HashSet<>();
    }

    private View snapshot() {
        return Microbot.getClientThread()
                .runOnClientThreadOptional(
                        () -> {
                            View v = new View();
                            if (client.getLocalPlayer() == null) return null;
                            v.name = client.getLocalPlayer().getName();
                            ItemContainer inv = client.getItemContainer(InventoryID.INV);
                            GrandExchangeOffer[] offers = client.getGrandExchangeOffers();
                            v.capacity = client.getWorldType().contains(WorldType.MEMBERS) ? 8 : 3;
                            if (inv == null
                                    || v.name == null
                                    || v.name.isBlank()
                                    || offers == null
                                    || offers.length < v.capacity) return null;
                            v.spaces = 28;
                            for (Item item : inv.getItems()) {
                                if (item == null || item.getId() <= 0) continue;
                                v.spaces--;
                                int id = item.getId();
                                if (id == ItemID.COINS) v.coins += item.getQuantity();
                                net.runelite.api.ItemComposition def = client.getItemDefinition(id);
                                if (def.getNote() != -1) id = def.getLinkedNoteId();
                                v.inventory.merge(id, item.getQuantity(), Math::addExact);
                            }
                            ItemContainer bank = client.getItemContainer(InventoryID.BANK);
                            if (bank != null && Rs2Bank.isOpen()) {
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
                                if (o == null) return null;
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
                            return v;
                        })
                .orElse(null);
    }

    private void publish() {
        display = active == null ? null : Trade.read(active.snapshot());
        for (Trade t : trades.values()) {
            if (t.boughtAt > 0) cooldown.merge(t.item, t.boughtAt + 14400000L, Math::max);
        }
        ranking = new Ranking(trades.values());
        lifetime = new History.Stats(trades.values(), 0);
        session = new History.Stats(trades.values(), sessionStart);
        showing = config.showHistory();
        if (showing && running) history.update(trades.values(), sessionStart);
        else history.close();
    }

    private void load(String name) throws java.io.IOException {
        account = name;
        journal = new StandaloneFlipperJournal(name);
        last = journal.load();
        trades = journal.history();
        if (last.containsKey("trade")) {
            Trade t = Trade.read(last);
            if (!t.finished()) {
                active = t;
                if (t.phase == Trade.Phase.BUY_INTENT || t.phase == Trade.Phase.SELL_INTENT)
                    review("Interrupted submission without confirmed ownership");
            }
        } else if (!last.isEmpty() && !"CLOSED_OBSERVED".equals(last.getProperty("state"))) {
            blocked = true;
        }
        recoveryStatus =
                blocked
                        ? "Legacy record requires review"
                        : active == null ? "Ledger ready" : "Reconciling " + active.phase;
        LOG.info(
                "Standalone Flipper | ledger loaded trades={} recovery={}",
                trades.size(),
                recoveryStatus);
        publish();
    }

    private void persist() throws java.io.IOException {
        if (active.snapshot().equals(last)) return;
        active.updated = System.currentTimeMillis();
        Properties next = active.snapshot();
        journal.save(next, last);
        last = next;
        trades.put(active.id, Trade.read(next));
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
        if (active.finished()) active = null;
        publish();
    }

    private void review(String why) throws java.io.IOException {
        active.review(why);
        persist();
        report("Review - " + why);
    }

    private void safeTick() {
        if (!running) return;
        try {
            if (!Microbot.isLoggedIn()) {
                if (active != null
                        && (active.phase == Trade.Phase.BUY_INTENT
                                || active.phase == Trade.Phase.SELL_INTENT))
                    review("Logout before confirmation");
                if (showing) {
                    history.close();
                    showing = false;
                }
                report("Waiting for login");
                return;
            }
            View v = snapshot();
            if (v == null) {
                report("Waiting for client data");
                return;
            }
            if (account != null && !account.equals(v.name)) {
                history.close();
                blocked = true;
                display = null;
                lifetime = session = new History.Stats(Collections.emptyList(), 0);
                availableCoins = -1;
                bankCoins = -1;
                report("Account changed - restart required");
                return;
            }
            if (journal == null && !blocked) load(v.name);
            if (showing != config.showHistory() && !blocked) publish();
            availableCoins = (int) Math.min(Integer.MAX_VALUE, v.coins);
            bankCoins = v.bank;
            occupiedItemIds = v.occupied;
            inventoryIds = v.inventory.keySet();
            occupiedSlots = v.offers.size();
            freeSlots = v.capacity;
            for (int slot : v.offers.keySet()) if (slot < v.capacity) freeSlots--;
            ownedSlots = 0;
            if (Microbot.pauseAllScripts.get()) {
                report("Paused");
                return;
            }
            long now = System.currentTimeMillis();
            String archiveId = history.takeRequest();
            if (archiveId != null) {
                if (!blocked
                        && active != null
                        && v.bank >= 0
                        && active.archive(
                                archiveId,
                                config.execute(),
                                v.occupied.contains(active.item),
                                v.inventory.getOrDefault(active.item, 0),
                                v.bankItems.getOrDefault(active.item, 0L))) {
                    persist();
                    report("Archived without profit");
                } else {
                    recoveryStatus = "Archive refused - check mode, bank, stock and offers";
                    report(recoveryStatus);
                }
                return;
            }
            if (!config.execute()) {
                choose(now);
                report("Scan only - offers disabled");
                return;
            }
            if (blocked) {
                report("Manual review required - " + recoveryStatus);
                return;
            }
            if (now < nextAction || !super.run() || !running) return;
            if (active != null) reconcile(v, now);
            else begin(v, now);
        } catch (Exception ex) {
            blocked = true;
            recoveryStatus = "Client or ledger failure";
            report("Trading stopped - check log");
            if (System.currentTimeMillis() >= nextErrorLog) {
                nextErrorLog = System.currentTimeMillis() + 30000;
                LOG.error("Standalone Flipper | recovery failure", ex);
            }
        }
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

    private boolean unchanged(View before, Trade trade, int held) {
        View after = snapshot();
        return ready()
                && after != null
                && account.equals(after.name)
                && before.coins == after.coins
                && after.capacity == before.capacity
                && after.spaces == before.spaces
                && !after.offers.containsKey(trade.slot)
                && !after.occupied.contains(trade.item)
                && after.inventory.getOrDefault(trade.item, 0) == held;
    }

    private void begin(View v, long now) throws java.io.IOException {
        if (freeSlots <= 0 || v.spaces < 2) {
            report("Need a GE slot and two inventory spaces");
            return;
        }
        StandaloneFlipperMarket.Quote q = choose(now);
        if (q == null) {
            report("No eligible fresh quote");
            return;
        }
        if (!open() || !ready()) return;
        GrandExchangeSlots slot = Rs2GrandExchange.getAvailableSlot();
        if (slot == null || slot.ordinal() >= v.capacity || v.offers.containsKey(slot.ordinal()))
            return;
        active = new Trade(q.id, q.name, candidateQuantity, q.low, q.high, slot.ordinal());
        persist();
        long dispatchTime = System.currentTimeMillis() / 1000;
        if (!market.current(q)
                || !StandaloneFlipperStrategy.fresh(q.lowTime, dispatchTime, config.maxAge())
                || !StandaloneFlipperStrategy.fresh(q.highTime, dispatchTime, config.maxAge())
                || !unchanged(v, active, 0)) {
            review("Buy interrupted before dispatch");
            return;
        }
        report("Buying " + q.name);
        boolean sent =
                Rs2GrandExchange.processOffer(
                        GrandExchangeRequest.builder()
                                .action(GrandExchangeAction.BUY)
                                .slot(slot)
                                .itemName(q.name)
                                .exact(true)
                                .quantity(active.requested)
                                .price(q.low)
                                .build());
        if (!sent) review("Buy dispatch uncertain");
        nextAction = System.currentTimeMillis() + 3000;
    }

    private void reconcile(View v, long now) throws java.io.IOException {
        Trade t = active;
        if (t.phase == Trade.Phase.REVIEW) {
            report("Review - " + t.reason);
            return;
        }
        if (t.slot >= v.capacity) {
            report("Owned slot inaccessible on this world");
            return;
        }
        int held = v.inventory.getOrDefault(t.item, 0);
        Trade.Offer offer = v.offers.get(t.slot);
        for (Trade.Offer other : v.offers.values()) {
            if (other.item == t.item && other.slot != t.slot) {
                review("Ambiguous matching offers");
                return;
            }
        }
        if (t.collecting()) {
            if (v.occupied.contains(t.item) && offer == null) {
                review("Slot changed during collection");
                return;
            }
            if (offer != null) {
                if (now - t.updated > 15000) review("Collection unconfirmed");
                else report("Waiting for collection");
                return;
            }
            Trade candidate = Trade.read(t.snapshot());
            candidate.settle(held, v.coins);
            if (candidate.phase == Trade.Phase.REVIEW && now - t.updated < 10000) {
                report("Waiting for inventory settlement");
                return;
            }
            active = candidate;
            persist();
            report(recoveryStatus);
            return;
        }
        if (t.phase == Trade.Phase.HELD) {
            if (held != t.purchased || v.occupied.contains(t.item)) {
                review("Stock mismatch");
                return;
            }
            if (freeSlots <= 0) {
                report("Waiting for a free sale slot");
                return;
            }
            if (!open() || !ready()) return;
            GrandExchangeSlots slot = Rs2GrandExchange.getAvailableSlot();
            if (slot == null
                    || slot.ordinal() >= v.capacity
                    || v.offers.containsKey(slot.ordinal())) return;
            t.slot = slot.ordinal();
            t.phase = Trade.Phase.SELL_INTENT;
            t.terminal = "";
            persist();
            if (!unchanged(v, t, t.purchased)) {
                review("Sale interrupted before dispatch");
                return;
            }
            report("Selling " + t.name);
            boolean sent =
                    Rs2GrandExchange.processOffer(
                            GrandExchangeRequest.builder()
                                    .action(GrandExchangeAction.SELL)
                                    .itemName(t.name)
                                    .exact(true)
                                    .quantity(t.purchased)
                                    .price(t.sell)
                                    .build());
            if (!sent) review("Sell dispatch uncertain");
            nextAction = System.currentTimeMillis() + 3000;
            return;
        }
        if ((t.phase == Trade.Phase.BUY_INTENT || t.phase == Trade.Phase.SELL_INTENT)
                && now - t.updated > 60000) {
            review("Submission confirmation expired");
            return;
        }
        if (offer == null && now - t.updated < 10000) {
            report("Waiting for offer confirmation");
            return;
        }
        if (offer == null || held != 0) {
            review("Missing offer or unexpected stock");
            return;
        }
        if (!t.terminal.isEmpty() && !t.terminal.equals(offer.state)) {
            review("Terminal state changed");
            return;
        }
        t.observe(offer);
        persist();
        if (t.phase == Trade.Phase.REVIEW) {
            report(t.reason);
            return;
        }
        ownedSlots = 1;
        if (t.terminal.isEmpty()) {
            report(
                    (now - t.updated > 900000 ? "Stale - inspect " : "Waiting for ")
                            + t.phase
                            + " "
                            + t.name);
            return;
        }
        if (v.spaces < 2) {
            report("Need two inventory spaces");
            return;
        }
        if (!open() || !ready()) return;
        t.beginCollection(v.coins);
        persist();
        View latest = snapshot();
        Trade.Offer check = latest == null ? null : latest.offers.get(t.slot);
        if (!ready()
                || check == null
                || !account.equals(latest.name)
                || latest.coins != t.coinsBefore
                || latest.inventory.containsKey(t.item)
                || check.item != offer.item
                || check.filled != offer.filled
                || check.quantity != offer.quantity
                || check.value != offer.value
                || check.price != offer.price
                || !check.state.equals(offer.state)) {
            review("Collection evidence changed");
            return;
        }
        report("Collecting " + t.name);
        boolean sent = Rs2GrandExchange.collectOffer(GrandExchangeSlots.values()[t.slot], false);
        LOG.info("Standalone Flipper | collect slot={} dispatched={}", t.slot, sent);
        nextAction = System.currentTimeMillis() + 2500;
    }

    private boolean open() {
        if (Rs2GrandExchange.isOpen()) return true;
        report("Opening GE - start near a clerk");
        boolean dispatched = Rs2GrandExchange.openExchange();
        LOG.debug("Standalone Flipper | open GE dispatched={}", dispatched);
        nextAction = System.currentTimeMillis() + 3000;
        return false;
    }

    private StandaloneFlipperMarket.Quote choose(long now) {
        int coins = config.itemCap() > 0 ? Math.min(config.itemCap(), capital()) : capital();
        boolean members =
                config.allowMembers()
                        && Microbot.getClientThread()
                                .runOnClientThreadOptional(
                                        () -> client.getWorldType().contains(WorldType.MEMBERS))
                                .orElse(false);
        Set<Integer> excluded = new HashSet<>();
        for (String token : config.excludedIds().split(",")) {
            try {
                excluded.add(Integer.parseInt(token.trim()));
            } catch (NumberFormatException ignored) {
            }
        }
        cooldown.entrySet().removeIf(e -> e.getValue() <= now);
        StandaloneFlipperMarket.Quote best = null;
        long score = 0;
        double bestRank = 0;
        int scanned = 0,
                eligible = 0,
                filtered = 0,
                stale = 0,
                marginRejected = 0,
                unaffordable = 0,
                bestQuantity = 0;
        for (StandaloneFlipperMarket.Quote q : market.quotes()) {
            scanned++;
            if (inventoryIds.contains(q.id)
                    || occupiedItemIds.contains(q.id)
                    || !StandaloneFlipperStrategy.eligible(
                            q.members, members, q.deviation, config.volatility())
                    || excluded.contains(q.id)
                    || cooldown.containsKey(q.id)
                    || q.volume < Math.max(1, config.minVolume())) {
                filtered++;
                continue;
            }
            if (!StandaloneFlipperStrategy.fresh(q.lowTime, now / 1000, config.maxAge())
                    || !StandaloneFlipperStrategy.fresh(q.highTime, now / 1000, config.maxAge())) {
                stale++;
                continue;
            }
            long margin = StandaloneFlipperStrategy.margin(q.low, q.high);
            if (margin < Math.max(1, config.minMargin())) {
                marginRejected++;
                continue;
            }
            int qty =
                    StandaloneFlipperStrategy.quantity(
                            coins,
                            Math.max(0, config.budget()),
                            q.low,
                            q.limit,
                            Math.max(1, config.maxQuantity()),
                            q.volume);
            long profit = margin * qty;
            if (qty <= 0
                    || profit < config.minTotal()
                    || margin * 10000L < (long) config.minRoi() * q.low) {
                unaffordable++;
                continue;
            }
            eligible++;
            double rank = ranking.score(q, margin, qty);
            if (rank > bestRank || (rank == bestRank && best != null && q.id < best.id)) {
                bestRank = rank;
                best = q;
                score = profit;
                bestQuantity = qty;
            }
        }
        explanation =
                best == null
                        ? "Filtered "
                                + filtered
                                + " | stale "
                                + stale
                                + " | margin "
                                + marginRejected
                                + " | capital/ROI "
                                + unaffordable
                        : ranking.explain(best);
        expectedProfit = score;
        recommendation = best == null ? "-" : best.name;
        scanCount = scanned;
        eligibleCount = eligible;
        candidateQuantity = bestQuantity;
        candidateBuy = best == null ? 0 : best.low;
        candidateSell = best == null ? 0 : best.high;
        if (now >= nextScanLog) {
            nextScanLog = now + 30000;
            LOG.info(
                    "Standalone Flipper | scan market={} scanned={} eligible={} filtered={}"
                            + " stale={} marginRejected={} unaffordable={} coins={} members={}"
                            + " candidate={} buy={} sell={} qty={} net={}",
                    market.status(),
                    scanned,
                    eligible,
                    filtered,
                    stale,
                    marginRejected,
                    unaffordable,
                    coins,
                    members,
                    recommendation,
                    candidateBuy,
                    candidateSell,
                    bestQuantity,
                    score);
        }
        return best;
    }

    @Override
    public void shutdown() {
        running = false;
        history.close();
        super.shutdown();
        if (market != null) market.close();
        report("Stopped");
    }
}
