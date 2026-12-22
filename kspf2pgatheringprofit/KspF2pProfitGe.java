package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import net.runelite.client.plugins.microbot.kspsupport.KspGePrices;

import java.io.IOException;
import net.runelite.client.RuneLite;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.awt.Rectangle;
import net.runelite.api.GrandExchangeOffer;
import net.runelite.api.GrandExchangeOfferState;
import net.runelite.api.MenuAction;
import net.runelite.api.widgets.Widget;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.grandexchange.GrandExchangeAction;
import net.runelite.client.plugins.microbot.util.grandexchange.GrandExchangeRequest;
import net.runelite.client.plugins.microbot.util.grandexchange.GrandExchangeSlots;
import net.runelite.client.plugins.microbot.util.grandexchange.Rs2GrandExchange;
import net.runelite.client.plugins.microbot.util.grandexchange.models.WikiPrice;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.item.Rs2ItemManager;
import net.runelite.client.plugins.microbot.util.menu.NewMenuEntry;
import net.runelite.client.plugins.microbot.util.misc.Rs2UiHelper;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;
import net.runelite.client.plugins.microbot.util.widget.Rs2Widget;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Single-slot, fail-closed GE controller for KSP F2P profit.
 *
 * Only buys required inputs and sells tracked outputs, including existing
 * stock of the selected processing recipe's exact output at restock.
 * Never modifies, cancels, collects, or uses another script's GE offer.
 * An unconfirmed placement is deliberately halted instead of duplicated.
 */
final class KspF2pProfitGe
{
    private static final Logger LOG = LoggerFactory.getLogger(KspF2pProfitGe.class);
    private static final WorldPoint EXCHANGE = new WorldPoint(3166, 3485, 0);
    private static final long INTERACT_DELAY_MS = 2_500L;
    private static final long OFFER_TIMEOUT_MS = 10L * 60L * 1000L;
    private static final long GE_BANK_TRANSITION_MS = 3_000L;
    private static final long CANCEL_ACK_TIMEOUT_MS = 20_000L;
    private static final int F2P_SLOTS = 3;
    private static final int COINS = 995;
    private final Deque<Sale> sales = new ArrayDeque<>();
    // Delays repeated unfulfillable purchase plans without locking the GE sale queue.
    private long blockedCapitalRetryAt;
    private int blockedCapitalRecipeId;
    private long blockedCapitalBudget = -1L;
    private KspF2pGatheringProfitConfig pricingConfig;
    private KspGePrices.PriceSource cachedSource;
    private KspGePrices.PriceSource priceSource() {
        KspGePrices.PriceSource choice=KspGePrices.selected(pricingConfig==null?null:pricingConfig.priceSource());
        if (cachedSource!=choice) { market.clear(); cachedSource=choice; }
        return choice;
    }
    private final MarketQuoteCache market = new MarketQuoteCache(id ->
    {
        KspGePrices.Quote price = KspGePrices.marketQuote(id, cachedSource);
        return price == null ? null : new MarketQuoteCache.Quote(price.buy, price.sell);
    }, () -> System.nanoTime() / 1_000_000L);
    void configurePrices(KspF2pGatheringProfitConfig config) {
        pricingConfig=config;
        priceSource();
    }
    private ProcessingProfitMethod restockRecipe;
    private int restockUnits;
    private final Deque<Trade> recipePurchases = new ArrayDeque<>();
    private final Map<Integer, Long> recipeExpectedStock = new HashMap<>();
    private long recipeFunding;
    private boolean recipeTrip;
    private BankTransfer withdrawal;
    private Trade pending;
    private Trade preparing;
    private long nextActionAt;
    private boolean hold, forceSale;
    private boolean collectionRefreshCoins;
    private long collectionCoinsBefore;
    private long collectionExpectedCoins, collectionConsideration;
    private long collectionBankCoinsBefore;
    private long bankBalanceOpenAt;
    private int fundingEpoch = -1;
    private long lastLoggedBudget = -1L;
    private long lastLoggedTotal = -1L;
    private long geBankTransitionAt;
    private long blockedInputRetryAt;
    private String blockedInputName;
    private String blockedInputReason;
    private long firstSaleQueuedAt;
    private long collectionPendingAt;
    private int collectionPendingItemId;
    private GrandExchangeSlots collectionSlot;
    private boolean collectionWasBuy;
    private int collectionBankBefore, collectionQuantity;
    private Trade relistAfterCollection;
    private boolean collectionManualCancel;
    private volatile String status = "GE idle";
    private final GePurchaseAccounting purchaseAccounting = new GePurchaseAccounting();
    private volatile long received, queuedSaleValue;

    private int collectionRemaining;
    private String saleStockName;
    private final Map<ProcessingProfitMethod, Long> limitRetry = new HashMap<>();

    boolean waitingForLimit(ProcessingProfitMethod recipe)
    {
        return System.currentTimeMillis() < limitRetry.getOrDefault(recipe, 0L);
    }

    private final GeInputLimits inputLimits = new GeInputLimits();
    private long sessionStart;
    private boolean limitsRestored;
    final GeHistory history = new GeHistory();

    private final GeOfferGuard guard = new GeOfferGuard();
    private boolean recoveringBank;
    private boolean running;

    private void closeGuard()
    {
        recoveringBank = false;
        try { guard.close(); }
        catch (IOException error) { LOG.warn("Could not close GE recovery file", error); }
    }

    synchronized void start()
    {
        closeGuard();
        running = true;
        sessionStart = System.currentTimeMillis();
        limitsRestored = false;
        sales.clear();
        market.clear();
        inputLimits.clear();
        limitRetry.clear();
        fundingEpoch = -1;
        withdrawal = null;
        pending = preparing = null;
        restockRecipe = null;
        restockUnits = 0;
        recipePurchases.clear();
        recipeExpectedStock.clear();
        recipeFunding = 0L;
        recipeTrip = false;
        history.reset();
        purchaseAccounting.reset();
        nextActionAt = received = queuedSaleValue = 0L;
        hold = forceSale = false;
        geBankTransitionAt = 0L;
        blockedInputRetryAt = 0L;
        blockedCapitalRetryAt = 0L;
        blockedCapitalRecipeId = 0;
        blockedCapitalBudget = -1L;
        blockedInputName = null;
        blockedInputReason = null;
        firstSaleQueuedAt = 0L;
        collectionPendingAt = 0L;
        collectionPendingItemId = 0;
        collectionSlot = null;
        saleStockName = null;
        collectionWasBuy = false;
        collectionRefreshCoins = false;
        collectionCoinsBefore = collectionExpectedCoins = collectionBankCoinsBefore = 0L;
        bankBalanceOpenAt = 0L;
        lastLoggedBudget = lastLoggedTotal = -1L;
        collectionBankBefore = collectionQuantity = 0;
        relistAfterCollection = null;
        collectionManualCancel = false;
        status = "GE idle";
    }

    synchronized void reset()
    {
        closeGuard();
        running = false;
        history.reset();
        purchaseAccounting.clearUnconfirmed();
        sales.clear();
        market.clear();
        inputLimits.clear();
        limitRetry.clear();
        fundingEpoch = -1;
        withdrawal = null;
        pending = preparing = null;
        restockRecipe = null;
        restockUnits = 0;
        recipePurchases.clear();
        recipeExpectedStock.clear();
        recipeFunding = 0L;
        recipeTrip = false;
        firstSaleQueuedAt = queuedSaleValue = 0L;
        forceSale = false;
        geBankTransitionAt = 0L;
        blockedInputRetryAt = 0L;
        blockedCapitalRetryAt = 0L;
        blockedCapitalRecipeId = 0;
        blockedCapitalBudget = -1L;
        blockedInputName = null;
        blockedInputReason = null;
        collectionPendingAt = 0L;
        collectionPendingItemId = 0;
        collectionSlot = null;
        saleStockName = null;
        collectionWasBuy = false;
        collectionRefreshCoins = false;
        collectionCoinsBefore = collectionExpectedCoins = collectionBankCoinsBefore = 0L;
        bankBalanceOpenAt = 0L;
        lastLoggedBudget = lastLoggedTotal = -1L;
        collectionBankBefore = collectionQuantity = 0;
        relistAfterCollection = null;
        collectionManualCancel = false;
        status = "GE stopped";
    }

    String status() { return status; }
    String activity()
    {
        if (hold) return "GE review";
        if (collectionPendingAt > 0) return collectionWasBuy ? "GE buy" : "GE sale";
        Trade current = pending != null ? pending : preparing;
        if (current != null) return current.action == GrandExchangeAction.BUY ? "GE buy" : "GE sale";
        return recipeTrip ? "GE buy" : "Grand Exchange";
    }

    boolean isBusy() { return pending != null || preparing != null || collectionPendingAt > 0L || recipeTrip || hold; }
    boolean isPurchasing() { return pending != null && pending.action == GrandExchangeAction.BUY
            || preparing != null && preparing.action == GrandExchangeAction.BUY; }
    long spent() { return purchaseAccounting.confirmed(); }
    long received() { return received; }
    long queuedSaleValue() { return queuedSaleValue; }

    // Display-only inventory preview. Actual GE offers remain restricted to
    // confirmed deposited stock, so banking cannot create duplicate orders.
    void updateQueuedSaleValue(Map<Integer, Integer> carried,
            KspF2pGatheringProfitConfig config)
    {
        if (!config.geAutoTrade() || !config.geAutoSell())
        {
            queuedSaleValue = 0L;
            return;
        }
        Map<Integer, Long> totals = new HashMap<>();
        for (Sale sale : sales)
        {
            totals.merge(sale.itemId, (long) sale.quantity, Long::sum);
        }
        for (Map.Entry<Integer, Integer> item : carried.entrySet())
        {
            int id = item.getKey();
            long quantity = Math.min(item.getValue(), Rs2Inventory.itemQuantity(id));
            // Withdrawn sale stock is already represented by the sale queue.
            if (preparing != null && preparing.action == GrandExchangeAction.SELL
                    && preparing.itemId == id)
                quantity = Math.max(0L, quantity - preparing.quantity);
            if (pending != null && pending.action == GrandExchangeAction.SELL
                    && pending.itemId == id)
                quantity = Math.max(0L, quantity - pending.quantity);
            if (quantity > 0) totals.merge(id, quantity, Long::sum);
        }
        long value = 0L;
        for (Map.Entry<Integer, Long> item : totals.entrySet())
        {
            int price = quote(item.getKey(), false);
            if (price > 0) value += item.getValue() * price;
        }
        queuedSaleValue = value;
    }

    void recordSale(int itemId, String name, int quantity)
    {
        if (itemId <= 0 || name == null || name.isEmpty() || quantity <= 0) return;
        // Quantities originate from confirmed deposits or reconciliation
        // of the current recipe's exact output during a restock.
        for (Sale sale : sales)
        {
            if (sale.itemId == itemId)
            {
                sale.quantity = (int) Math.min(Integer.MAX_VALUE, (long) sale.quantity + quantity);
                return;
            }
        }
        if (sales.isEmpty()) firstSaleQueuedAt = System.currentTimeMillis();
        sales.addLast(new Sale(itemId, name, quantity));
        LOG.info("KSP F2P GE sale queued | item={} qty={}", name, quantity);
    }

    int quote(int itemId, boolean buying)
    {
        KspGePrices.Quote live=KspGePrices.marketQuote(itemId,priceSource());
        if (live!=null) return buying?KspGePrices.passiveBuy(live):KspGePrices.passiveSell(live);
        return 0;
    }

    int conservativeValue(int itemId)
    {
        KspGePrices.Quote live=KspGePrices.marketQuote(itemId,priceSource());
        return live!=null?Math.min(live.buy,live.sell):0;
    }

    int bankCount(int id)
    {
        if (id <= 0) return 0;
        if (!Rs2Bank.isOpen() && Rs2Bank.getBankLiveEpoch() <= 0) return 0;
        try
        {
            return transferCount(id);
        }
        catch (RuntimeException ex)
        {
            return 0;
        }
    }

    // A failed read must never confirm an expected empty stack.
    int transferCount(int id)
    {
        return Rs2Bank.bankItems().stream().filter(item -> item.getId() == id)
                .mapToInt(item -> item.getQuantity()).sum();
    }

    long availableCoins()
    {
        return (long) Rs2Inventory.itemQuantity(COINS) + bankCount(COINS);
    }

    // Do not plan purchases from an inventory-only or stale closed-bank
    // balance. Allow the live bank container time to populate on opening.
    private boolean ensureFundingSnapshot()
    {
        if (!Rs2Bank.isOpen())
        {
            bankBalanceOpenAt = 0L;
            if (fundingEpoch < 0) fundingEpoch = Rs2Bank.getBankLiveEpoch();
            status = "Opening bank to verify total available coins";
            openNearestBank();
            return false;
        }
        long now = System.currentTimeMillis();
        if (bankBalanceOpenAt == 0L) bankBalanceOpenAt = now;
        if (now - bankBalanceOpenAt < 1_200L || !Rs2Bank.verifyBankMirrorAfterOpen(fundingEpoch < 0, fundingEpoch))
        {
            status = "Waiting for live bank balance";
            if (now - bankBalanceOpenAt >= 15000)
            {
                hold = true;
                status = "Stale bank snapshot: review";
            }
            return false;
        }
        fundingEpoch = -1;
        return true;
    }

    long spendingBudget(KspF2pGatheringProfitConfig config)
    {
        long inventory = Rs2Inventory.itemQuantity(COINS);
        long bank = bankCount(COINS);
        long total = inventory + bank;
        GeSpendingBudget limits = GeSpendingBudget.configured(total, config);
        long budget = limits.spendable();
        if (Rs2Bank.isOpen() && (budget != lastLoggedBudget || total != lastLoggedTotal))
        {
            LOG.info("KSP F2P GE funds | inventory={} bank={} total={} reserve={} cap={} budget={}",
                    inventory, bank, total, limits.reserve(), config.geMaxSpendGp(), budget);
            lastLoggedBudget = budget;
            lastLoggedTotal = total;
        }
        return budget;
    }

    private long ownedQuantity(int id)
    {
        return (long) Rs2Inventory.itemQuantity(id) + bankCount(id);
    }

    private long recipeCost(ProcessingProfitMethod recipe, int batches)
    {
        return recipe.recipe.acquisitionCost(batches, this::ownedQuantity, id -> quote(id, true));
    }

    private int ownedUnits(ProcessingProfitMethod recipe)
    {
        return recipe == null ? 0 : recipe.recipe.ownedUnits(this::ownedQuantity);
    }

    private int minimumPurchaseUnits(KspF2pGatheringProfitConfig config)
    {
        return Math.max(2, config.geMinProcessingBatchUnits());
    }

    private int affordableUnits(ProcessingProfitMethod recipe, KspF2pGatheringProfitConfig config)
    {
        long budget = Math.min((long) Integer.MAX_VALUE, spendingBudget(config));
        // A single snapshot keeps the binary search consistent and avoids scanning
        // bank containers and looking up the same prices at each midpoint.
        Map<Integer, Long> owned = new HashMap<>();
        Map<Integer, Integer> prices = new HashMap<>();
        for (int id : recipe.recipe.requirementsFor(1).keySet()) owned.put(id, ownedQuantity(id));
        long upper = (owned.get(recipe.firstId) + budget) / recipe.firstAmount;
        int maxRatio = Math.max(recipe.firstAmount, recipe.secondAmount);
        int low = 0, high = (int) Math.min(upper, Integer.MAX_VALUE / maxRatio);
        high = ProductionPolicy.restockLimit(high, config.maxRestockUnits());
        while (low < high)
        {
            int mid = low + (int) (((long) high - low + 1) / 2);
            long cost = recipe.recipe.acquisitionCost(mid, owned::get,
                    id -> prices.computeIfAbsent(id, key -> quote(key, true)));
            if (cost <= budget) low = mid;
            else high = mid - 1;
        }
        return low;
    }

    static Set<Integer> protectedInputIds(ProcessingProfitMethod recipe)
    {
        return recipe == null ? Set.of() : recipe.recipe.requirementsFor(1).keySet();
    }

    static Sale firstEligibleSale(Iterable<Sale> queue, Set<Integer> protectedIds)
    {
        for (Sale sale : queue)
            if (!protectedIds.contains(sale.itemId)) return sale;
        return null;
    }

    private static ProcessingProfitMethod protectedRecipe(KspF2pGatheringProfitConfig config,
                                                              ProcessingProfitMethod active)
    {
        var mode = config.skillMode();
        boolean processingEnabled = mode == KspF2pGatheringProfitConfig.SkillMode.COOKING
                || mode == KspF2pGatheringProfitConfig.SkillMode.CRAFTING
                || mode == KspF2pGatheringProfitConfig.SkillMode.SMITHING
                || mode == KspF2pGatheringProfitConfig.SkillMode.AUTO && SkillGoals.includeProcessing(config);
        if (!processingEnabled) return null;
        var target = config.processingTarget();
        return target == KspF2pGatheringProfitConfig.ProcessingTarget.AUTO
                ? active : ProcessingProfitMethod.valueOf(target.name());
    }

    private boolean restockDisabled(KspF2pGatheringProfitConfig config)
    {
        return config.stockOnly() || config.reinvestPercent() <= 0
                || config.maxRestockUnits() > 0 && config.maxRestockUnits() < minimumPurchaseUnits(config);
    }

    boolean recoverCapital(ProcessingProfitMethod active, KspF2pGatheringProfitConfig config)
    {
        if (!config.geAutoTrade() || !config.geAutoSell() || isBusy() || restockDisabled(config)) return false;
        if (!ensureFundingSnapshot()) return true;
        ProcessingProfitMethod protectedMethod = protectedRecipe(config, active);
        reconcileProcessingOutputs(protectedMethod, config);
        if (firstEligibleSale(sales, protectedInputIds(protectedMethod)) == null) return false;
        forceSale = true;
        status = "Selling existing outputs to recover capital";
        return true;
    }

    boolean canFund(ProcessingProfitMethod recipe, KspF2pGatheringProfitConfig config)
    {
        if (recipe == null) return false;
        if (ownedUnits(recipe) > 0) return true;
        if (BakedFood.stockOnly(recipe.firstId)) return false;
        return config.geAutoTrade() && config.geAutoBuy()
                && affordableUnits(recipe, config) >= minimumPurchaseUnits(config)
                && recipeCost(recipe, minimumPurchaseUnits(config)) > 0L;
    }

    /** Scan only declared processing outputs; unrelated bank contents are never liquidated. */
    private void reconcileProcessingOutputs(ProcessingProfitMethod active, KspF2pGatheringProfitConfig config)
    {
        if (!Rs2Bank.isOpen() || Rs2Bank.getBankLiveEpoch() <= 0) return;
        var protectedInputs = protectedInputIds(active);
        for (ProcessingProfitMethod method : ProcessingProfitMethod.values())
        {
            if (method.recipe.station() == ProductionRecipe.Station.TANNER
                    || BakedFood.burntId(method.firstId) != 0 || protectedInputs.contains(method.outputId))
                continue;
            long owned = (long) bankCount(method.outputId)
                    + Rs2Inventory.itemQuantity(method.outputName, true);
            int actual = (int) Math.min(Integer.MAX_VALUE, Math.max(0L, owned));
            Sale existing = null;
            for (Sale sale : sales)
                if (sale.itemId == method.outputId) { existing = sale; break; }
            if (existing != null)
            {
                if (actual == 0) sales.remove(existing);
                else existing.quantity = actual;
            }
            else if (actual > 0) recordSale(method.outputId, method.outputName, actual);
        }
    }

    /**
     * Returns true while GE has exclusive control of this script's tick.
     * With no pending trade and no sale, it leaves gameplay to the caller.
     */
    boolean tick(KspF2pGatheringProfitConfig config, ProcessingProfitMethod activeRecipe, boolean processingAction)
    {
        priceSource(); // invalidate valuation cache immediately on source change
        GeCollectionJournal journal = history.journal();
        if (journal != null && config.showBasis() && config.showFinance())
            journal.revalue(market, System.currentTimeMillis());
        if (!config.geAutoTrade())
        {
            recoveringBank = false;
            guard.confirmedEmpty(false, System.currentTimeMillis());
            if (pending == null && withdrawal == null && collectionPendingAt == 0 && !recipeTrip) return false;
            status = "GE paused with outstanding trade";
            return true;
        }
        if (hold) return true;
        try
        {
            long account = Microbot.getClientThread().runOnClientThreadOptional(
                    () -> Microbot.getClient().getAccountHash()).orElse(0L);
            synchronized (this)
            {
                if (!running) return true;
                guard.open(RuneLite.RUNELITE_DIR.toPath().resolve("ksp-f2p-history"), account);
            }
            if (journal != null && !limitsRestored)
            {
                journal.restoreLimits(inputLimits, sessionStart);
                limitsRestored = true;
            }
            int interrupted = guard.interruptedSlot();
            if (interrupted >= 0)
            {
                if (!recoveringBank)
                {
                    boolean empty = Rs2GrandExchange.isOpen() && isSlotEmpty(GrandExchangeSlots.values()[interrupted]);
                    recoveringBank = guard.confirmedEmpty(empty, System.currentTimeMillis());
                    if (recoveringBank)
                    {
                        fundingEpoch = Rs2Bank.getBankLiveEpoch();
                        bankBalanceOpenAt = 0;
                    }
                    status = empty ? "Verifying interrupted GE slot" :
                            "Resolve GE slot " + (interrupted + 1);
                    return true;
                }
                // Keep watching the slot while walking to the bank. A gap or reuse
                // invalidates the previous five-second observation.
                GrandExchangeSlots slot = GrandExchangeSlots.values()[interrupted];
                if (guard.confirmedEmpty(isSlotEmpty(slot), System.currentTimeMillis()))
                {
                    if (!ensureFundingSnapshot()) return true;
                    if (guard.confirmedEmpty(isSlotEmpty(slot), System.currentTimeMillis()))
                    {
                        guard.clear();
                        recoveringBank = false;
                        status = "GE stock refreshed; interrupted fill excluded";
                        return true;
                    }
                }
                guard.confirmedEmpty(false, System.currentTimeMillis());
                recoveringBank = false;
                fundingEpoch = -1;
                status = "Recheck interrupted GE slot";
                return true;
            }
            if (processingAction && !isBusy()) return false;
            return tradeTick(config, activeRecipe);
        }
        catch (IOException error)
        {
            LOG.warn("GE recovery check failed", error);
            status = "GE paused: " + error.getMessage();
            hold = true;
            return true;
        }
    }

    private boolean tradeTick(KspF2pGatheringProfitConfig config, ProcessingProfitMethod activeRecipe) throws IOException
    {
        Set<Integer> protectedIds = protectedInputIds(protectedRecipe(config, activeRecipe));
        if (withdrawal != null)
        {
            int quantity = withdrawal.item == COINS ? Rs2Inventory.itemQuantity(COINS)
                    : Rs2Inventory.itemQuantity(preparing.name, true);
            BankTransfer.Result result = withdrawal.observe(quantity, System.currentTimeMillis(),
                    Rs2Bank.getBankLiveEpoch(), transferCount(withdrawal.bankItem));
            if (result != BankTransfer.Result.COMPLETE)
            {
                hold = result == BankTransfer.Result.REVIEW;
                status = hold ? "GE withdrawal needs review" : "Waiting for GE withdrawal";
                return true;
            }
            withdrawal = null;
        }
        if (collectionPendingAt > 0L)
        {
            long since = System.currentTimeMillis() - collectionPendingAt;
            if (since < 2_500L || !isSlotEmpty(collectionSlot))
            {
                if (since > 15_000L)
                {
                    status = "GE collection not confirmed after 15s; manual review";
                    hold = true;
                }
                else status = "Waiting for GE collect acknowledgement";
                return true;
            }
            if (collectionWasBuy)
            {
                // A cleared offer slot is NOT proof bought inputs reached the
                // bank. Open the nearest F2P bank to refresh its snapshot.
                if (!ensureFundingSnapshot()) return true;
                long present = (long) transferCount(collectionPendingItemId)
                        + Rs2Inventory.itemQuantity(collectionPendingItemId);
                long balance = (long) transferCount(COINS) + Rs2Inventory.itemQuantity(COINS);
                if (!GePurchaseAccounting.settledBuy(collectionBankBefore, collectionQuantity, present,
                        collectionCoinsBefore, collectionConsideration, balance))
                {
                    if (since >= 25_000L)
                    {
                        status = "GE stock or refund mismatch: review";
                        hold = true;
                    }
                    else status = "Waiting for GE stock and refund";
                    return true;
                }
            }
            if (saleStockName != null)
            {
                if (!ensureFundingSnapshot()) return true;
                long present = (long) transferCount(collectionPendingItemId)
                        + Rs2Inventory.itemQuantity(saleStockName, true);
                if (!GePurchaseAccounting.returnedStock(collectionBankBefore, collectionQuantity,
                        collectionRemaining, present))
                {
                    hold = since >= 30000;
                    status = hold ? "GE sale stock needs review" : "Waiting for sale stock confirmation";
                    return true;
                }
            }
            if (collectionRefreshCoins)
            {
                if (!ensureFundingSnapshot()) return true;
                long balance = (long) transferCount(COINS) + Rs2Inventory.itemQuantity(COINS);
                if (balance < collectionCoinsBefore + collectionBankCoinsBefore + collectionExpectedCoins)
                {
                    if (since > 30_000L)
                    {
                        status = "GE sale proceeds not confirmed; manual review";
                        hold = true;
                    }
                    else status = "Awaiting confirmed sale proceeds";
                    return true;
                }
                long receipts = Math.max(0L, balance - collectionCoinsBefore - collectionBankCoinsBefore);
                if (!GePurchaseAccounting.plausibleReceipt(collectionConsideration, receipts))
                {
                    status = "GE receipt mismatch; check balances";
                    hold = true;
                    return true;
                }
                received += receipts;
                history.collect(GeCollectionJournal.Side.SALE_RECEIPT, collectionPendingItemId,
                        collectionQuantity, collectionRemaining, receipts, collectionBankBefore, collectionConsideration);
                confirmSaleStock(collectionPendingItemId, collectionQuantity);
                collectionRefreshCoins = false;
                collectionCoinsBefore = collectionExpectedCoins = collectionBankCoinsBefore = 0L;
                blockedCapitalRetryAt = 0L;
            }
            if (collectionWasBuy && collectionQuantity > 0)
            {
                long cost = purchaseAccounting.acknowledgeCollection();
                inputLimits.purchase(collectionPendingItemId, collectionQuantity, System.currentTimeMillis());
                history.collect(GeCollectionJournal.Side.BUY, collectionPendingItemId,
                        collectionQuantity, collectionRemaining, cost, collectionBankBefore, cost);
                if (recipeTrip)
                {
                    recipeFunding -= cost;
                    recipeExpectedStock.merge(collectionPendingItemId,
                            (long) collectionQuantity, Long::sum);
                }
            }
            if (collectionQuantity > 0 && config.saveGeHistory() && history.failed())
            {
                hold = true;
                status = "GE history unavailable: review before continuing";
                return true;
            }
            // The marker belongs to this offer, not the entire restock.
            // A restart between ingredients must not flag an already settled slot.
            fundingEpoch = -1;
            guard.clear();
            saleStockName = null;
            collectionPendingAt = 0L;
            collectionPendingItemId = 0;
            collectionSlot = null;
            collectionWasBuy = false;
            collectionBankBefore = collectionQuantity = 0;
            // Do not relist until the old slot is empty and bought items
            // are confirmed in the bank. This prevents duplicate buys.
            if (collectionManualCancel)
            {
                collectionManualCancel = false;
                relistAfterCollection = null;
                status = "GE offer cancelled outside this plugin; manual review";
                hold = true;
                return true;
            }
            if (relistAfterCollection != null)
            {
                preparing = relistAfterCollection;
                relistAfterCollection = null;
                status = "GE relisting remaining quantity at adjusted price";
                return true;
            }
        }
        if (pending != null) return monitorPending(config);
        if (preparing != null && preparing.action == GrandExchangeAction.SELL
                && protectedIds.contains(preparing.itemId))
        {
            preparing = null;
            status = "Retaining queued stock required by the active recipe";
            if (Rs2Bank.isOpen() && Rs2Bank.hasWithdrawAsNote())
            {
                Rs2Bank.setWithdrawAsItem();
                return true;
            }
        }
        if (preparing != null) return prepare(config);
        // Processing output reconciliation belongs to the processing bank phase,
        // not every GE tick (which may see stock mid-transfer).
        if (recipeTrip)
        {
            if (!recipePurchases.isEmpty())
            {
                preparing = recipePurchases.removeFirst();
                return prepare(config);
            }
            if (!ensureFundingSnapshot()) return true;
            for (Map.Entry<Integer, Long> entry : recipeExpectedStock.entrySet())
            {
                long actual = (long) bankCount(entry.getKey()) + Rs2Inventory.itemQuantity(entry.getKey());
                if (actual != entry.getValue())
                {
                    status = "Recipe purchase stock unconfirmed; manual review";
                    hold = true;
                    return true;
                }
            }
            LOG.info("KSP F2P GE recipe restock verified | recipe={} units={}", restockRecipe, restockUnits);
            recipeTrip = false;
            recipeExpectedStock.clear();
            recipeFunding = 0L;
            restockRecipe = null;
            restockUnits = 0;
            return false;
        }

        Sale sale = firstEligibleSale(sales, protectedIds);
        if (sale == null) forceSale = false;
        if (config.geAutoSell() && sale != null)
        {
            long value = 0L;
            boolean unpriced = false;
            for (Sale queued : sales)
            {
                if (protectedIds.contains(queued.itemId)) continue;
                int price = quote(queued.itemId, false);
                if (price <= 0)
                    unpriced = true;
                else
                    value += (long) queued.quantity * price;
            }
            if (unpriced)
            {
                // A partially priced queue is not a reliable valuation,
                // and is never an excuse to submit an invented-price offer.
                status = "GE prices unavailable; sales queued for retry";
                return forceSale;
            }
            long waited = firstSaleQueuedAt == 0L ? 0L
                    : System.currentTimeMillis() - firstSaleQueuedAt;
            if (!forceSale && waited < config.geSellIntervalMinutes() * 60_000L)
            {
                status = "GE sale queued (value " + value + " GP; batching locally)";
                return false;
            }
            int price = quote(sale.itemId, false);
            if (price <= 0)
            {
                // Preserve pending sales, but do not stop gathering for a
                // temporary pricing outage. Forced liquidity for processing
                // remains paused until a verified price is available.
                status = "GE prices unavailable; sales queued for retry";
                return forceSale;
            }
            preparing = new Trade(GrandExchangeAction.SELL, sale.itemId, sale.name, sale.quantity, price);
            return prepare(config);
        }
        return false;
    }

    /**
     * Called before production. When the selected recipe has enough inputs
     * the caller can continue; otherwise GE buys one missing input at a time.
     */
    boolean ensureRecipe(ProcessingProfitMethod recipe, KspF2pGatheringProfitConfig config)
    {
        if (config.stockOnly() || !config.geAutoTrade() || !config.geAutoBuy() || recipe == null || BakedFood.stockOnly(recipe.firstId)) return false;
        if (isBusy()) return true;
        if (!ensureFundingSnapshot()) return true;
        if (restockDisabled(config))
        {
            if (ownedUnits(recipe) > 0) return false;
            status = "Restock disabled by spending or batch limits";
            return true;
        }
        if (config.geAutoSell()) reconcileProcessingOutputs(recipe, config);
        if (restockRecipe != recipe)
        {
            restockRecipe = null;
            restockUnits = 0;
        }
        if (restockRecipe == null && ownedUnits(recipe) > 0) return false;

        if (config.geAutoSell() && firstEligibleSale(sales, protectedInputIds(recipe)) != null)
        {
            forceSale = true;
            status = "Selling existing processing outputs before purchasing inputs";
            return true;
        }
        if (blockedCapitalRecipeId == recipe.outputId
                && blockedCapitalBudget == spendingBudget(config)
                && System.currentTimeMillis() < blockedCapitalRetryAt)
        {
            status = "Insufficient capital: awaiting funds or next evaluation";
            return true;
        }
        status = "Recalculating available capital";
        int affordable = affordableUnits(recipe, config);
        if (config.marketScreen() && affordable >= minimumPurchaseUnits(config))
        {
            Map<Integer, Long> owned = new HashMap<>();
            for (int id : recipe.recipe.requirementsFor(1).keySet()) owned.put(id, ownedQuantity(id));
            affordable = inputLimits.constrain(recipe.recipe, affordable, owned, System.currentTimeMillis());
            if (affordable < minimumPurchaseUnits(config))
            {
                restockRecipe = null;
                restockUnits = 0;
                limitRetry.put(recipe, System.currentTimeMillis() + 300_000L);
                status = "GE input limit unavailable or below minimum";
                return true;
            }
        }
        if (restockRecipe == null)
        {
            restockUnits = affordable;
            if (restockUnits >= minimumPurchaseUnits(config)) restockRecipe = recipe;
        }
        else if (affordable < restockUnits)
        {
            restockUnits = affordable;
        }
        int minimum = minimumPurchaseUnits(config);
        if (restockUnits < minimum)
        {
            long required = recipeCost(recipe, minimum);
            LOG.info("KSP F2P funding rejected | recipe={} capital={} required={} affordableUnits={} minimum={}",
                    recipe.name(), spendingBudget(config), required, affordable, minimum);
            restockRecipe = null;
            restockUnits = 0;
            blockedCapitalRecipeId = recipe.outputId;
            blockedCapitalBudget = spendingBudget(config);
            blockedCapitalRetryAt = System.currentTimeMillis() + 15_000L;
            status = "Insufficient capital: need " + required + " GP for " + minimum + " units";
            return true;
        }
        blockedCapitalRetryAt = 0L;
        blockedCapitalRecipeId = 0;
        blockedCapitalBudget = -1L;
        LOG.info("KSP F2P funding accepted | recipe={} capital={} required={} affordableUnits={} minimum={}",
                recipe.name(), spendingBudget(config), recipeCost(recipe, minimum), affordable, minimum);

        int batch = restockUnits;
        Deque<Trade> plan = new ArrayDeque<>();
        Map<Integer, Long> expected = new HashMap<>();
        long total = (long) recipe.recipe.feePerAttempt() * batch;
        for (Map.Entry<Integer, Long> requirement : recipe.recipe.requirementsFor(batch).entrySet())
        {
            int id = requirement.getKey();
            long owned = ownedQuantity(id);
            long shortfall = Math.max(0L, requirement.getValue() - owned);
            if (shortfall > Integer.MAX_VALUE)
            {
                status = "GE recipe quantity exceeds the order limit";
                restockRecipe = null;
                restockUnits = 0;
                return true;
            }
            int missing = (int) shortfall;
            if (missing == 0) continue;
            int price = quote(id, true);
            if (price <= 0) { status = "GE buy price unavailable, item " + id; return true; }
            long cost = (long) missing * price;
            if (cost > spendingBudget(config) - total)
            {
                status = "GE recipe purchase exceeds available budget";
                restockRecipe = null;
                restockUnits = 0;
                return true;
            }
            String name = Microbot.getRs2ItemManager().getItemComposition(id) == null
                    ? null : Microbot.getRs2ItemManager().getItemComposition(id).getName();
            if (name == null || name.isEmpty())
            {
                status = "GE item name unresolved for ID " + id;
                return true;
            }
            plan.addLast(new Trade(GrandExchangeAction.BUY, id, name, missing, price));
            expected.put(id, owned);
            total += cost;
        }
        if (plan.isEmpty())
        {
            restockRecipe = null;
            restockUnits = 0;
            return false;
        }
        // A single inventory coin stack cannot exceed the signed int limit.
        // Leave the reserve in the bank rather than carrying it to the GE.
        if (total > Integer.MAX_VALUE)
        {
            status = "Recipe funding exceeds inventory coin stack limit";
            restockRecipe = null;
            restockUnits = 0;
            return true;
        }
        recipePurchases.addAll(plan);
        recipeExpectedStock.putAll(expected);
        recipeFunding = total;
        recipeTrip = true;
        preparing = recipePurchases.removeFirst();
        LOG.info("KSP F2P GE recipe purchase plan | recipe={} units={} orders={} total={}",
                recipe.name(), batch, plan.size(), total);
        return true;
    }

    /**
     * Queue an exact, F2P gathering-tool or consumable purchase after the
     * caller confirms its absence from both inventory and an open bank.
     * Returns true if the GE subsystem owns the missing-input situation
     * (including insufficient funds / unavailable prices); never issues a
     * duplicate request while an order is pending.
     */
    boolean ensureGatheringInput(String name, int requiredQuantity,
            KspF2pGatheringProfitConfig config)
    {
        if (!config.geAutoTrade() || !config.geAutoBuy() || name == null
                || name.trim().isEmpty() || requiredQuantity <= 0) return false;
        if (pending != null || preparing != null || collectionPendingAt > 0L || hold)
        {
            status = "GE purchase/collection pending for gathering supplies";
            return true;
        }

        long now = System.currentTimeMillis();
        if (name.equalsIgnoreCase(blockedInputName) && now < blockedInputRetryAt)
        {
            status = blockedInputReason != null
                    ? blockedInputReason : "Waiting to resolve GE input: " + name;
            return true;
        }

        int id = Rs2ItemManager.getItemIdByName(name, false);
        if (id <= 0)
        {
            blockedInputName = name;
            blockedInputRetryAt = now + 60_000L;
            blockedInputReason = "GE item lookup unavailable: " + name;
            status = blockedInputReason;
            return true;
        }

        // Verify the exact name rather than relying on a fuzzy item search.
        net.runelite.api.ItemComposition composition =
                Microbot.getRs2ItemManager().getItemComposition(id);
        if (composition == null || !name.equalsIgnoreCase(composition.getName()))
        {
            blockedInputName = name;
            blockedInputRetryAt = now + 60_000L;
            blockedInputReason = "GE exact item lookup unavailable: " + name;
            status = blockedInputReason;
            return true;
        }

        int available = Rs2Inventory.itemQuantity(id) + bankCount(id);
        int missing = Math.max(0, requiredQuantity - available);
        if (missing == 0)
        {
            blockedInputName = null;
            blockedInputRetryAt = 0L;
            blockedInputReason = null;
            return false;
        }

        if (config.geAutoSell() && !sales.isEmpty())
        {
            forceSale = true;
            status = "Selling all tracked outputs before restocking " + name;
            return true;
        }

        if (!ensureFundingSnapshot()) return true;
        int price = quote(id, true);
        if (price <= 0)
        {
            status = "Waiting for a reliable GE price: " + name;
            return true;
        }

        long total = (long) missing * price;
        if (config.geMaxSpendGp() > 0 && total > config.geMaxSpendGp())
        {
            // A user-configurable spending limit is not a transient price
            // failure. Re-evaluate immediately when the user raises it.
            blockedInputName = null;
            blockedInputRetryAt = 0L;
            blockedInputReason = null;
            status = "GE buy blocked: " + name + " costs " + total
                    + " GP; spending cap " + config.geMaxSpendGp() + " GP";
            return true;
        }
        if (total > spendingBudget(config))
        {
            if (config.geAutoSell() && !sales.isEmpty())
            {
                forceSale = true;
                status = "Selling gathered outputs to fund " + name;
            }
            else
            {
                // Funds may change at any moment. Don't cache a 30-second
                // 'retry' that prevents the next valid purchase.
                blockedInputName = null;
                blockedInputRetryAt = 0L;
                blockedInputReason = null;
                status = "GE buy blocked: " + name + " requires " + total
                        + " GP; available after reserve " + spendingBudget(config) + " GP";
            }
            return true;
        }

        blockedInputName = null;
        blockedInputRetryAt = 0L;
        blockedInputReason = null;
        preparing = new Trade(GrandExchangeAction.BUY, id, name, missing, price);
        status = "Buying missing gathering input: " + missing + " x " + name;
        LOG.info("KSP F2P gathering GE buy planned | item={} qty={} unitPrice={} maxSpend={}",
                name, missing, price, config.geMaxSpendGp());
        return true;
    }

    private boolean prepare(KspF2pGatheringProfitConfig config) throws IOException
    {
        if (preparing == null) return false;
        long now = System.currentTimeMillis();
        if (now < geBankTransitionAt) return true;
        if (now < nextActionAt) return true;
        Trade trade = preparing;

        if (trade.action == GrandExchangeAction.SELL)
        {
            int carried = Rs2Inventory.itemQuantity(trade.name, true);
            if (carried < trade.quantity)
            {
                if (!ensureFundingSnapshot()) return true;
                int inBank = bankCount(trade.itemId);
                if (inBank <= 0)
                {
                    status = "Sale output not in bank: " + trade.name;
                    hold = true; // fail closed; don't sell unrelated inventory
                    return true;
                }
                int quantity = Math.min(trade.quantity - carried, inBank);
                if (!Rs2Bank.hasWithdrawAsNote())
                {
                    Rs2Bank.setWithdrawAsNote();
                    status = "Setting noted sale withdrawal";
                    nextActionAt = now + INTERACT_DELAY_MS;
                    return true;
                }
                withdrawal = new BankTransfer(trade.itemId, carried, quantity, now, Rs2Bank.getBankLiveEpoch(), trade.itemId, inBank);
                Rs2Bank.withdrawX(trade.itemId, quantity);
                status = "Withdrawing noted " + trade.name + " for GE sale";
                nextActionAt = now + INTERACT_DELAY_MS;
                return true;
            }
        }
        else
        {
            long needed = (long) trade.quantity * trade.price;
            if (recipeTrip)
            {
                for (Trade queued : recipePurchases)
                    needed += (long) queued.quantity * queued.price;
                if (needed > recipeFunding)
                {
                    status = "Recipe purchase exceeds reserved funding; manual review";
                    hold = true;
                    return true;
                }
            }
            else if (needed > spendingBudget(config))
            {
                preparing = null;
                status = "GE purchase exceeds the current spendable budget";
                return false;
            }
            if (Rs2Inventory.itemQuantity(COINS) < needed)
            {
                if (recipeTrip && !Rs2Bank.isOpen())
                {
                    status = "Recipe funding unavailable in inventory; manual review";
                    hold = true;
                    return true;
                }
                if (!ensureFundingSnapshot()) return true;
                int heldCoins = Rs2Inventory.itemQuantity(COINS);
                if (heldCoins >= needed) return true;
                long missing = needed - heldCoins;
                int request = (int) Math.min(Integer.MAX_VALUE, missing);
                if (bankCount(COINS) < request)
                {
                    status = "Insufficient coins to fund GE purchase";
                    hold = true;
                    return true;
                }
                withdrawal = new BankTransfer(COINS, heldCoins, request, now, Rs2Bank.getBankLiveEpoch(), COINS, transferCount(COINS));
                Rs2Bank.withdrawX(COINS, request);
                status = "Withdrawing GE purchase coins";
                nextActionAt = now + INTERACT_DELAY_MS;
                geBankTransitionAt = now + GE_BANK_TRANSITION_MS;
                return true;
            }
        }

        if (Rs2Bank.isOpen() && !Rs2Bank.hasWithdrawAsItem())
        {
            Rs2Bank.setWithdrawAsItem();
            status = "Restoring item withdrawal mode";
            nextActionAt = now + INTERACT_DELAY_MS;
            return true;
        }
        if (!ensureExchange()) return true;
        if (Rs2GrandExchange.isOfferScreenOpen())
        {
            Rs2GrandExchange.backToOverview();
            nextActionAt = now + INTERACT_DELAY_MS;
            return true;
        }
        GrandExchangeSlots slot = availableSlot();
        if (slot == null)
        {
            status = "GE slots occupied: manual review (no overwrites)";
            hold = true;
            return true;
        }
        GrandExchangeRequest request = GrandExchangeRequest.builder()
                .slot(slot)
                .action(trade.action)
                .itemName(trade.name)
                .exact(true)
                .quantity(trade.quantity)
                .price(trade.price)
                .closeAfterCompletion(false)
                .build();
        trade.slot = slot;
        trade.startedAt = now;
        long before = (long) transferCount(trade.itemId) + (trade.action == GrandExchangeAction.SELL
                ? Rs2Inventory.itemQuantity(trade.name, true) : Rs2Inventory.itemQuantity(trade.itemId));
        if (before > Integer.MAX_VALUE || (trade.action == GrandExchangeAction.SELL && before < trade.quantity))
        {
            status = "GE stock changed before placement: review";
            hold = true;
            return true;
        }
        trade.bankBefore = (int) before;
        if (trade.action == GrandExchangeAction.BUY)
            trade.openingCoins = (long) transferCount(COINS) + Rs2Inventory.itemQuantity(COINS);
        status = "GE placing " + trade.action + " " + trade.quantity + " x " + trade.name;
        guard.arm(slot.ordinal());
        // Even when processOffer reports failure, the offer may have been
        // accepted by the server before the UI acknowledgement was lost.
        // Never issue a duplicate offer under uncertain state.
        pending = trade;
        preparing = null;
        boolean placed = Rs2GrandExchange.processOffer(request);
        if (!placed)
            LOG.warn("KSP F2P GE placement unconfirmed | action={} item={} slot={}",
                    trade.action, trade.itemId, slot);
        nextActionAt = System.currentTimeMillis() + INTERACT_DELAY_MS;
        return true;
    }

    private boolean openNearestBank()
    {
        if (Rs2GrandExchange.isOpen())
        {
            status = "Closing GE before opening nearest F2P bank";
            Rs2GrandExchange.closeExchange();
            return false;
        }
        return KspF2pProfitBank.open();
    }

    private boolean ensureExchange()
    {
        if (Rs2Bank.isOpen())
        {
            bankBalanceOpenAt = 0L;
            Rs2Bank.closeBank();
            status = "Closing bank for GE";
            geBankTransitionAt = System.currentTimeMillis() + GE_BANK_TRANSITION_MS;
            return false;
        }
        if (Rs2GrandExchange.isOpen()) return true;
        WorldPoint player = Rs2Player.getWorldLocation();
        if (player == null) return false;
        if (player.getPlane() != EXCHANGE.getPlane() || player.distanceTo2D(EXCHANGE) > 8)
        {
            status = "Walking to Grand Exchange";
            if (!Rs2Player.isMoving() && Rs2Walker.getCurrentTarget() == null)
                Rs2Walker.walkTo(EXCHANGE, 3);
            return false;
        }
        status = "Opening Grand Exchange";
        if (!Rs2Player.isMoving()) Rs2GrandExchange.openExchange();
        return Rs2GrandExchange.isOpen();
    }

    /**
     * Read a coherent GE snapshot on the client thread; do not infer an
     * offer's ownership from item names alone. Only pending.slot is managed.
     */
    private OfferSnapshot readOffer(GrandExchangeSlots slot)
    {
        if (slot == null) return null;
        return Microbot.getClientThread().runOnClientThreadOptional(() -> {
            GrandExchangeOffer[] offers = Microbot.getClient().getGrandExchangeOffers();
            if (offers == null || slot.ordinal() >= offers.length) return null;
            GrandExchangeOffer offer = offers[slot.ordinal()];
            return offer == null ? null : new OfferSnapshot(offer);
        }).orElse(null);
    }

    private static boolean isCancelled(GrandExchangeOfferState state)
    {
        return state == GrandExchangeOfferState.CANCELLED_BUY
                || state == GrandExchangeOfferState.CANCELLED_SELL;
    }

    /**
     * The overview Collect button acts on ALL collectable offers. It is
     * permitted only when all other slots are empty. A live order can fill during dispatch.
     */
    private boolean canUseOverviewCollect(GrandExchangeSlots owned)
    {
        return Microbot.getClientThread().runOnClientThreadOptional(() -> {
            GrandExchangeOffer[] offers = Microbot.getClient().getGrandExchangeOffers();
            if (offers == null || owned == null || owned.ordinal() >= offers.length)
                return false;
            for (int i = 0; i < offers.length; i++)
            {
                if (i == owned.ordinal()) continue;
                GrandExchangeOffer offer = offers[i];
                if (offer == null || offer.getState() != GrandExchangeOfferState.EMPTY) return false;
            }
            return true;
        }).orElse(false);
    }

    /**
     * Abort ONLY the offer placed by this running controller, not an offer
     * identified by item name (a player may have another offer for that item).
     * Microbot's high-level cancellation helpers collect ALL slots, so they
     * are intentionally not used for a targeted reprice.
     */
    private boolean cancelOwnedOffer(Trade trade)
    {
        OfferSnapshot offer = readOffer(trade.slot);
        if (offer == null || !matchesSide(trade.action, offer.state)
                || offer.quantitySold < 0 || offer.quantitySold > trade.quantity || offer.itemId != trade.itemId
                || offer.price != trade.price
                || offer.totalQuantity != trade.quantity
                || offer.state != (trade.action == GrandExchangeAction.BUY
                    ? GrandExchangeOfferState.BUYING : GrandExchangeOfferState.SELLING))
            return false;
        if (!ensureExchange()) return false;
        if (Rs2GrandExchange.isOfferScreenOpen())
        {
            Rs2GrandExchange.backToOverview();
            return false;
        }
        // GrandExchangeWidget.getSlot is package-private in Microbot.
        // Its public RuneLite-backed component mapping uses children 7..14.
        Widget slot = Rs2Widget.getWidget(InterfaceID.GE_OFFERS, 7 + trade.slot.ordinal());
        if (slot == null) return false;
        NewMenuEntry entry = new NewMenuEntry()
                .option("Abort offer")
                .target("")
                .identifier(2)
                .type(MenuAction.CC_OP)
                .param0(2)
                .param1(slot.getId())
                .itemId(-1)
                .forceLeftClick(false);
        Rectangle bounds = slot.getBounds() != null
                && Rs2UiHelper.isRectangleWithinCanvas(slot.getBounds())
                ? slot.getBounds() : Rs2UiHelper.getDefaultRectangle();
        Microbot.doInvoke(entry, bounds);
        return true;
    }

    private int adjustedPrice(Trade trade, int remaining,
            KspF2pGatheringProfitConfig config)
    {
        if (remaining <= 0) return 0;
        KspGePrices.Quote live=KspGePrices.marketQuote(trade.itemId,priceSource());
        if (live==null) return 0;
        int high=live.buy, low=live.sell;
        if (low<=0 || high<low) return 0;
        int previous = trade.price;
        int percent = Math.max(1, Math.min(50, config.geRepricePercent()));
        int adjustment = (int) Math.max(1L,
                ((long) previous * percent + 99L) / 100L);
        if (trade.action == GrandExchangeAction.BUY)
        {
            int capPerUnit = config.geMaxSpendGp() == 0 ? Integer.MAX_VALUE : config.geMaxSpendGp() / remaining;
            if (recipeTrip)
            {
                long later = 0L;
                for (Trade queued : recipePurchases)
                    later += (long) queued.quantity * queued.price;
                long free = Math.max(0L, recipeFunding - later);
                // Current offer's filled portion will be charged on collection.
                // Reserve its full filled quantity at the original offer price.
                free = Math.max(0L, free - (long) (trade.quantity - remaining) * trade.price);
                capPerUnit = (int) Math.min(capPerUnit, free / remaining);
            }
            capPerUnit=Math.min(capPerUnit,high);
            if (capPerUnit <= previous || previous > Integer.MAX_VALUE - adjustment)
                return 0;
            return Math.min(previous + adjustment, capPerUnit);
        }
        // Never sell for less than 75% of the original guide quote.
        int minimumSellPrice = Math.max(low, (int) (trade.initialPrice * 0.75));
        if (previous <= minimumSellPrice) return 0;
        return Math.max(minimumSellPrice, previous - adjustment);
    }

    private static final class OfferSnapshot
    {
        final GrandExchangeOfferState state;
        final int itemId;
        final int quantitySold;
        final int totalQuantity;
        final long price;
        final long spent;

        OfferSnapshot(GrandExchangeOffer offer)
        {
            state = offer.getState();
            itemId = offer.getItemId();
            quantitySold = offer.getQuantitySold();
            totalQuantity = offer.getTotalQuantity();
            price = offer.getPrice();
            spent = offer.getSpent();
        }
    }

    private GrandExchangeSlots availableSlot()
    {
        return Microbot.getClientThread().runOnClientThreadOptional(() -> {
            GrandExchangeOffer[] offers = Microbot.getClient().getGrandExchangeOffers();
            if (offers == null) return null;
            // Do not touch another script's offer. Use the first EMPTY
            // free-to-play slot, never abort or collect unrelated offers.
            int max = Math.min(F2P_SLOTS, Math.min(offers.length, GrandExchangeSlots.values().length));
            for (int i = 0; i < max; i++)
            {
                GrandExchangeOffer offer = offers[i];
                if (offer != null && offer.getState() == GrandExchangeOfferState.EMPTY)
                    return GrandExchangeSlots.values()[i];
            }
            return null;
        }).orElse(null);
    }

    private boolean isSlotEmpty(GrandExchangeSlots slot)
    {
        if (slot == null) return false;
        return Microbot.getClientThread().runOnClientThreadOptional(() -> {
            GrandExchangeOffer[] offers = Microbot.getClient().getGrandExchangeOffers();
            if (offers == null || slot.ordinal() >= offers.length) return false;
            GrandExchangeOffer offer = offers[slot.ordinal()];
            return offer != null && offer.getState() == GrandExchangeOfferState.EMPTY;
        }).orElse(false);
    }

    static boolean matchesSide(GrandExchangeAction action, GrandExchangeOfferState state)
    {
        if (action == GrandExchangeAction.BUY)
            return state == GrandExchangeOfferState.BUYING || state == GrandExchangeOfferState.BOUGHT
                    || state == GrandExchangeOfferState.CANCELLED_BUY;
        return action == GrandExchangeAction.SELL && (state == GrandExchangeOfferState.SELLING
                || state == GrandExchangeOfferState.SOLD || state == GrandExchangeOfferState.CANCELLED_SELL);
    }

    private boolean monitorPending(KspF2pGatheringProfitConfig config)
    {
        Trade trade = pending;
        if (trade == null) return false;
        long now = System.currentTimeMillis();
        OfferSnapshot offer = readOffer(trade.slot);

        if (offer == null || !matchesSide(trade.action, offer.state)
                || offer.quantitySold < 0 || offer.quantitySold > trade.quantity || offer.itemId != trade.itemId
                || offer.price != trade.price || offer.totalQuantity != trade.quantity)
        {
            if (now - trade.startedAt > 8_000L)
            {
                status = "GE slot changed or offer unconfirmed; manual review";
                hold = true; // Never adopt or overwrite an unrelated offer.
            }
            else status = "Waiting for GE offer acknowledgement";
            return true;
        }

        if (offer.state == GrandExchangeOfferState.BUYING
                || offer.state == GrandExchangeOfferState.SELLING)
        {
            int remaining = Math.max(0, trade.quantity - offer.quantitySold);
            if (trade.cancelRequestedAt > 0L)
            {
                if (now - trade.cancelRequestedAt > CANCEL_ACK_TIMEOUT_MS)
                {
                    status = "GE cancel not acknowledged; manual review";
                    hold = true;
                }
                else status = "GE repricing: waiting for offer cancellation";
                return true;
            }

            // Reprice a stale, partially or fully unfilled own order, never
            // cancel or alter another player's (or plugin's) slot.
            long interval = Math.max(1, config.geRepriceMinutes()) * 60_000L;
            if (remaining > 0 && now - trade.startedAt >= interval
                    && trade.repriceAttempts < config.geMaxReprices())
            {
                int nextPrice = adjustedPrice(trade, remaining, config);
                if (nextPrice > 0 && nextPrice != trade.price)
                {
                    if (cancelOwnedOffer(trade))
                    {
                        trade.nextPrice = nextPrice;
                        trade.cancelRequestedAt = now;
                        trade.repriceAttempts++;
                        status = "GE repricing " + trade.name + " "
                                + trade.price + " -> " + nextPrice + " GP";
                        LOG.info("KSP F2P GE reprice | item={} action={} filled={} remaining={} oldPrice={} nextPrice={} attempt={}",
                                trade.name, trade.action, offer.quantitySold,
                                remaining, trade.price, nextPrice, trade.repriceAttempts);
                    }
                    else status = "Waiting for GE overview to reprice " + trade.name;
                    return true;
                }
                status = trade.action == GrandExchangeAction.BUY
                        ? "GE buy price increase blocked by spending cap"
                        : "GE sell price at minimum allowed level";
            }
            else status = "GE waiting: " + trade.name + " "
                    + offer.quantitySold + "/" + trade.quantity
                    + " @ " + offer.price + " GP";

            if (now - trade.startedAt >= OFFER_TIMEOUT_MS)
            {
                status = "GE offer unfilled after 10m: manual review";
                hold = true;
            }
            return true;
        }

        boolean completed = offer.state == GrandExchangeOfferState.BOUGHT
                || offer.state == GrandExchangeOfferState.SOLD;
        boolean cancelled = isCancelled(offer.state);
        if (!completed && !cancelled)
        {
            if (now - trade.startedAt > 8_000L)
            {
                status = "Unexpected GE offer state; manual review";
                hold = true;
            }
            else status = "Waiting for GE offer state";
            return true;
        }

        if (!GePurchaseAccounting.validFill(trade.quantity, offer.quantitySold, trade.price, offer.spent,
                trade.action == GrandExchangeAction.BUY, completed))
        {
            status = "GE fill amount inconsistent; manual review";
            hold = true;
            return true;
        }

        if (!ensureExchange()) return true;
        if (Rs2GrandExchange.isOfferScreenOpen())
        {
            Rs2GrandExchange.backToOverview();
            nextActionAt = now + INTERACT_DELAY_MS;
            return true;
        }
        if (now < nextActionAt) return true;

        // Prefer the visible overview Collect button when it will touch ONLY
        // this owned offer. Otherwise collect via this precise slot so the
        // user's other active/completed offers remain untouched.
        boolean overview = canUseOverviewCollect(trade.slot);
        status = "GE collecting " + trade.name
                + (overview ? " with Collect button" : " from owned slot");
        long inventoryCoinsBeforeCollect = Rs2Inventory.itemQuantity(COINS);
        long bankCoinsBeforeCollect = transferCount(COINS);
        // Arm verification before dispatch. A false result or exception can
        // follow an accepted click, so retrying the click is unsafe.
        int filled = Math.max(0, Math.min(trade.quantity, offer.quantitySold));
        if (trade.action == GrandExchangeAction.SELL)
        {
            collectionCoinsBefore = inventoryCoinsBeforeCollect;
            collectionBankCoinsBefore = bankCoinsBeforeCollect;
            // Capture both balances before issuing collection. The API may
            // synchronously acknowledge an inventory or bank deposit.
            // GE reports executed consideration rather than the limit price.
            // Confirm observable net coin growth; do not assume gross proceeds.
            collectionConsideration = offer.spent;
            collectionExpectedCoins = offer.spent - offer.spent / 50L;
        }
        if (trade.action == GrandExchangeAction.BUY && filled > 0)
            purchaseAccounting.stage(Math.max(0L, offer.spent));

        relistAfterCollection = null;
        collectionManualCancel = cancelled && trade.cancelRequestedAt == 0L;
        if (cancelled && trade.cancelRequestedAt > 0L
                && filled < trade.quantity && trade.nextPrice > 0)
        {
            int remainder = trade.quantity - filled;
            Trade retry = new Trade(trade.action, trade.itemId,
                    trade.name, remainder, trade.nextPrice);
            retry.initialPrice = trade.initialPrice;
            retry.repriceAttempts = trade.repriceAttempts;
            relistAfterCollection = retry;
        }

        LOG.info("KSP F2P GE collection prepared | action={} item={} filled={} ordered={} slot={} viaOverview={} cancelled={} relist={}",
                trade.action, trade.itemId, filled, trade.quantity,
                trade.slot, overview, cancelled, relistAfterCollection != null);
        pending = null;
        collectionPendingItemId = trade.itemId;
        collectionWasBuy = trade.action == GrandExchangeAction.BUY;
        if (collectionWasBuy)
        {
            collectionCoinsBefore = trade.openingCoins;
            collectionConsideration = offer.spent;
        }
        collectionRefreshCoins = trade.action == GrandExchangeAction.SELL && filled > 0;
        collectionBankBefore = trade.bankBefore;
        collectionRemaining = trade.quantity - filled;
        saleStockName = trade.action == GrandExchangeAction.SELL
                ? trade.name : null;
        collectionQuantity = filled; // partial fills are not full orders
        collectionSlot = trade.slot;
        bankBalanceOpenAt = 0L;
        fundingEpoch = Rs2Bank.getBankLiveEpoch();
        collectionPendingAt = System.currentTimeMillis();
        nextActionAt = now + INTERACT_DELAY_MS;
        boolean issued = overview
                ? Rs2GrandExchange.collectAll(true)
                : Rs2GrandExchange.collectOffer(trade.slot, true);
        if (!issued) status = "Checking unconfirmed GE collection";
        return true;
    }

    private void confirmSaleStock(int itemId, int filled)
    {
        for (var iterator = sales.iterator(); iterator.hasNext(); )
        {
            Sale sale = iterator.next();
            if (sale.itemId != itemId) continue;
            sale.quantity = Math.max(0, sale.quantity - filled);
            if (sale.quantity == 0) iterator.remove();
            break;
        }
        if (sales.isEmpty())
        {
            firstSaleQueuedAt = 0L;
            forceSale = false;
        }
    }

    static final class Sale
    {
        final int itemId;
        final String name;
        int quantity;
        Sale(int itemId, String name, int quantity)
        {
            this.itemId = itemId;
            this.name = name;
            this.quantity = quantity;
        }
    }

    private static final class Trade
    {
        final GrandExchangeAction action;
        final int itemId;
        final String name;
        final int quantity;
        final int price;
        GrandExchangeSlots slot;
        long startedAt;
        int bankBefore;
        long openingCoins;
        int initialPrice;
        int repriceAttempts;
        int nextPrice;
        long cancelRequestedAt;
        Trade(GrandExchangeAction action, int itemId, String name, int quantity, int price)
        {
            this.action = action;
            this.itemId = itemId;
            this.name = name;
            this.quantity = quantity;
            this.price = price;
            this.initialPrice = price;
        }
    }
}
