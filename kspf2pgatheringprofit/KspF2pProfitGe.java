package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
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
    private static final long PRICE_REFRESH_MS = 2L * 60L * 1000L;
    private static final long PRICE_MAX_AGE_MS = 10L * 60L * 1000L;
    private static final long PRICE_RETRY_BASE_MS = 2L * 60L * 1000L;
    private static final long PRICE_RETRY_MAX_MS = 15L * 60L * 1000L;

    private final Deque<Sale> sales = new ArrayDeque<>();
    // Delays repeated unfulfillable purchase plans without locking the GE sale queue.
    private long blockedCapitalRetryAt;
    private int blockedCapitalRecipeId;
    private long blockedCapitalBudget = -1L;
    // Per-item positive/negative caching shields the shared Microbot price
    // utility from calls every 600ms while the Wiki API returns bad JSON.
    private final Map<Integer, PriceRecord> priceRecords = new HashMap<>();
    private ProcessingProfitMethod restockRecipe;
    private int restockUnits;
    private final Deque<Trade> recipePurchases = new ArrayDeque<>();
    private final Map<Integer, Long> recipeExpectedStock = new HashMap<>();
    private long recipeFunding;
    private boolean recipeTrip;
    private Trade pending;
    private Trade preparing;
    private long nextActionAt;
    private boolean hold, forceSale;
    private boolean collectionRefreshCoins;
    private long collectionCoinsBefore;
    private long collectionExpectedCoins;
    private long collectionBankCoinsBefore;
    private long bankBalanceOpenAt;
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
    private volatile long spent, received, queuedSaleValue;

    void start()
    {
        sales.clear();
        priceRecords.clear();
        pending = preparing = null;
        restockRecipe = null;
        restockUnits = 0;
        recipePurchases.clear();
        recipeExpectedStock.clear();
        recipeFunding = 0L;
        recipeTrip = false;
        nextActionAt = spent = received = queuedSaleValue = 0L;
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

    void reset()
    {
        sales.clear();
        priceRecords.clear();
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
    boolean isBusy() { return pending != null || preparing != null || collectionPendingAt > 0L || recipeTrip || hold; }
    boolean isPurchasing() { return pending != null && pending.action == GrandExchangeAction.BUY
            || preparing != null && preparing.action == GrandExchangeAction.BUY; }
    long spent() { return spent; }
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

    private int quote(int itemId, boolean buying)
    {
        if (itemId <= 0) return 0;
        long now = System.currentTimeMillis();
        PriceRecord record = priceRecords.computeIfAbsent(itemId, ignored -> new PriceRecord());

        // Re-use a successful recent market observation instead of calling
        // the HTTP-backed utility on each scheduler tick.
        if (record.observedAt > 0L && now - record.observedAt < PRICE_REFRESH_MS)
            return buying ? record.buy : record.sell;

        if (now >= record.nextRequestAt)
        {
            // Reserve a retry window before network access, ensuring that
            // exceptions cannot cause immediate repeated requests.
            record.nextRequestAt = now + PRICE_RETRY_BASE_MS;
            WikiPrice market = null;
            try
            {
                market = Rs2GrandExchange.getRealTimePrices(itemId);
            }
            catch (RuntimeException ex)
            {
                // Microbot already logs malformed JSON itself. Avoid
                // producing another stack trace for the same response.
                LOG.debug("KSP F2P GE price lookup failed | item={} error={}",
                        itemId, ex.toString());
            }

            if (market != null && market.buyPrice > 0 && market.sellPrice > 0)
            {
                record.buy = market.buyPrice;
                record.sell = market.sellPrice;
                record.observedAt = now;
                record.nextRequestAt = now + PRICE_REFRESH_MS;
                record.failures = 0;
            }
            else
            {
                record.failures = Math.min(5, record.failures + 1);
                long backoff = Math.min(PRICE_RETRY_MAX_MS,
                        PRICE_RETRY_BASE_MS * (1L << (record.failures - 1)));
                record.nextRequestAt = System.currentTimeMillis() + backoff;
                if (record.failures == 1)
                    LOG.warn("KSP F2P GE price temporarily unavailable | item={} retryAfterSeconds={}; activity continues",
                            itemId, backoff / 1_000L);
            }
        }

        // Do not place an offer using an outdated market observation.
        if (record.observedAt == 0L || now - record.observedAt > PRICE_MAX_AGE_MS)
            return 0;
        return buying ? record.buy : record.sell;
    }

    private static final class PriceRecord
    {
        int buy;
        int sell;
        int failures;
        long observedAt;
        long nextRequestAt;
    }

    int bankCount(int id)
    {
        if (id <= 0) return 0;
        if (!Rs2Bank.isOpen() && Rs2Bank.getBankLiveEpoch() <= 0) return 0;
        try
        {
            return Rs2Bank.bankItems().stream()
                    .filter(item -> item.getId() == id)
                    .mapToInt(item -> item.getQuantity()).sum();
        }
        catch (RuntimeException ex)
        {
            return 0;
        }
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
            status = "Opening bank to verify total available coins";
            openNearestBank();
            return false;
        }
        long now = System.currentTimeMillis();
        if (bankBalanceOpenAt == 0L) bankBalanceOpenAt = now;
        if (now - bankBalanceOpenAt < 1_200L || Rs2Bank.getBankLiveEpoch() <= 0)
        {
            status = "Waiting for live bank balance";
            return false;
        }
        return true;
    }

    long spendingBudget(KspF2pGatheringProfitConfig config)
    {
        long inventory = Rs2Inventory.itemQuantity(COINS);
        long bank = bankCount(COINS);
        long total = inventory + bank;
        long spendable = Math.max(0L, total - reserve(config, total));
        long budget = config.geMaxSpendGp() == 0 ? spendable
                : Math.min(spendable, config.geMaxSpendGp());
        if (Rs2Bank.isOpen() && (budget != lastLoggedBudget || total != lastLoggedTotal))
        {
            LOG.info("KSP F2P GE funds | inventory={} bank={} total={} reserve={} cap={} budget={}",
                    inventory, bank, total, config.geCoinReserve(), config.geMaxSpendGp(), budget);
            lastLoggedBudget = budget;
            lastLoggedTotal = total;
        }
        return budget;
    }

    private long reserve(KspF2pGatheringProfitConfig config, long total)
    {
        return Math.max(config.geCoinReserve(), total * Math.max(0, Math.min(100, config.geCoinReservePercent())) / 100L);
    }

    private long recipeCost(ProcessingProfitMethod recipe, int batches)
    {
        int[] ids = {recipe.toolId, recipe.firstId, recipe.secondId};
        int[] required = {1, batches * recipe.firstAmount, batches * recipe.secondAmount};
        long cost = 0L;
        for (int i = 0; i < ids.length; i++)
        {
            if (ids[i] <= 0) continue;
            long missing = Math.max(0L, (long) required[i] - Rs2Inventory.itemQuantity(ids[i]) - bankCount(ids[i]));
            if (missing == 0) continue;
            int price = quote(ids[i], true);
            if (price <= 0) return Long.MAX_VALUE;
            long ingredientCost = missing * price;
            if (Long.MAX_VALUE - cost < ingredientCost) return Long.MAX_VALUE;
            cost += ingredientCost;
        }
        return cost;
    }

    private int ownedUnits(ProcessingProfitMethod recipe)
    {
        if (recipe == null) return 0;
        long first = ((long) Rs2Inventory.itemQuantity(recipe.firstId) + bankCount(recipe.firstId)) / recipe.firstAmount;
        long second = recipe.secondId <= 0 ? Integer.MAX_VALUE
                : ((long) Rs2Inventory.itemQuantity(recipe.secondId) + bankCount(recipe.secondId)) / recipe.secondAmount;
        long tools = recipe.toolId <= 0 || (long) Rs2Inventory.itemQuantity(recipe.toolId) + bankCount(recipe.toolId) > 0
                ? Integer.MAX_VALUE : 0;
        return (int) Math.min(Integer.MAX_VALUE, Math.min(first, Math.min(second, tools)));
    }

    private int minimumPurchaseUnits(KspF2pGatheringProfitConfig config)
    {
        return Math.max(2, config.geMinProcessingBatchUnits());
    }

    private int affordableUnits(ProcessingProfitMethod recipe, KspF2pGatheringProfitConfig config)
    {
        long budget = Math.min((long) Integer.MAX_VALUE, spendingBudget(config));
        // At least one primary ingredient is consumed per unit. Even at
        // one GP per ingredient, owned primary stock plus the budget is an
        // upper bound. Bound both ingredient quantities to the int API.
        long primaryStock = (long) Rs2Inventory.itemQuantity(recipe.firstId)
                + bankCount(recipe.firstId);
        long upper = (primaryStock + budget) / recipe.firstAmount;
        int maxRatio = Math.max(recipe.firstAmount, recipe.secondAmount);
        int low = 0, high = (int) Math.min(upper, Integer.MAX_VALUE / maxRatio);
        while (low < high)
        {
            int mid = low + (int) (((long) high - low + 1) / 2);
            if (recipeCost(recipe, mid) <= budget) low = mid;
            else high = mid - 1;
        }
        return low;
    }

    boolean recoverCapital(ProcessingProfitMethod active, KspF2pGatheringProfitConfig config)
    {
        if (!config.geAutoTrade() || !config.geAutoSell() || isBusy()) return false;
        if (!ensureFundingSnapshot()) return true;
        reconcileProcessingOutputs(active, config);
        if (sales.isEmpty()) return false;
        forceSale = true;
        status = "Selling existing outputs to recover capital";
        return true;
    }

    boolean canFund(ProcessingProfitMethod recipe, KspF2pGatheringProfitConfig config)
    {
        if (recipe == null) return false;
        if (ownedUnits(recipe) > 0) return true;
        return config.geAutoTrade() && config.geAutoBuy()
                && affordableUnits(recipe, config) >= minimumPurchaseUnits(config)
                && recipeCost(recipe, minimumPurchaseUnits(config)) > 0L;
    }

    /** Scan only declared processing outputs; unrelated bank contents are never liquidated. */
    private void reconcileProcessingOutputs(ProcessingProfitMethod active, KspF2pGatheringProfitConfig config)
    {
        if (!Rs2Bank.isOpen() || Rs2Bank.getBankLiveEpoch() <= 0) return;
        for (ProcessingProfitMethod method : ProcessingProfitMethod.values())
        {
            // Retain intermediates needed by the active recipe; never sell them
            // merely because they are another recipe's output.
            if (active != null && (method.outputId == active.firstId
                    || method.outputId == active.secondId || method.outputId == active.toolId))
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
    boolean tick(KspF2pGatheringProfitConfig config)
    {
        if (!config.geAutoTrade()) return false;
        if (hold)
        {
            status = "GE action paused: manual review required";
            return true;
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
            if (collectionWasBuy && !recipeTrip)
            {
                // A cleared offer slot is NOT proof bought inputs reached the
                // bank. Open the nearest F2P bank to refresh its snapshot.
                if (!Rs2Bank.isOpen())
                {
                    status = "Verifying bought inputs at nearest bank";
                    openNearestBank();
                    return true;
                }
                long present = (long) bankCount(collectionPendingItemId)
                        + Rs2Inventory.itemQuantity(collectionPendingItemId);
                if (present < (long) collectionBankBefore + collectionQuantity)
                {
                    if (since >= 25_000L)
                    {
                        status = "GE buy collected but bank stock unconfirmed; manual review";
                        hold = true;
                    }
                    else status = "Waiting for purchased items in bank";
                    return true;
                }
            }
            if (collectionRefreshCoins)
            {
                if (!ensureFundingSnapshot()) return true;
                if (availableCoins() < collectionCoinsBefore + collectionBankCoinsBefore + collectionExpectedCoins)
                {
                    if (since > 30_000L)
                    {
                        status = "GE sale proceeds not confirmed; manual review";
                        hold = true;
                    }
                    else status = "Awaiting confirmed sale proceeds";
                    return true;
                }
                received += Math.max(0L, availableCoins() - collectionCoinsBefore - collectionBankCoinsBefore);
                collectionRefreshCoins = false;
                collectionCoinsBefore = collectionExpectedCoins = collectionBankCoinsBefore = 0L;
                blockedCapitalRetryAt = 0L;
            }
            if (recipeTrip && collectionWasBuy)
            {
                recipeExpectedStock.merge(collectionPendingItemId,
                        (long) collectionQuantity, Long::sum);
            }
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
                if (actual < entry.getValue())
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

        if (config.geAutoSell() && !sales.isEmpty())
        {
            long value = 0L;
            boolean unpriced = false;
            for (Sale queued : sales)
            {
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
            Sale sale = sales.peekFirst();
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
        if (!config.geAutoTrade() || !config.geAutoBuy() || recipe == null) return false;
        if (isBusy()) return true;
        if (!ensureFundingSnapshot()) return true;
        if (config.geAutoSell()) reconcileProcessingOutputs(recipe, config);
        if (restockRecipe != recipe)
        {
            restockRecipe = null;
            restockUnits = 0;
        }
        if (restockRecipe == null && ownedUnits(recipe) > 0) return false;

        if (config.geAutoSell() && !sales.isEmpty())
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
        int[] ids = {recipe.toolId, recipe.firstId, recipe.secondId};
        int[] required = {1, batch * recipe.firstAmount, batch * recipe.secondAmount};
        Deque<Trade> plan = new ArrayDeque<>();
        Map<Integer, Long> expected = new HashMap<>();
        long total = 0L;
        for (int i = 0; i < ids.length; i++)
        {
            int id = ids[i];
            if (id <= 0) continue;
            long owned = (long) Rs2Inventory.itemQuantity(id) + bankCount(id);
            int missing = (int) Math.max(0L, required[i] - owned);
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
        if (total + config.geCoinReserve() > availableCoins())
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
                status = "GE buy blocked: " + name + " requires "
                        + (total + config.geCoinReserve()) + " coins incl. reserve; "
                        + availableCoins() + " available";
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

    private boolean prepare(KspF2pGatheringProfitConfig config)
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
                if (!openNearestBank())
                {
                    status = "Banking to withdraw sale output " + trade.name;
                    return true;
                }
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
            else needed += config.geCoinReserve();
            if (Rs2Inventory.itemQuantity(COINS) < needed)
            {
                if (recipeTrip && !Rs2Bank.isOpen())
                {
                    status = "Recipe funding unavailable in inventory; manual review";
                    hold = true;
                    return true;
                }
                if (!openNearestBank())
                {
                    status = "Banking for GE purchase coins";
                    return true;
                }
                long missing = needed - Rs2Inventory.itemQuantity(COINS);
                int request = (int) Math.min(Integer.MAX_VALUE, missing);
                if (bankCount(COINS) < request)
                {
                    status = "Insufficient coins to fund GE purchase";
                    hold = true;
                    return true;
                }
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
        trade.bankBefore = bankCount(trade.itemId) + (trade.action == GrandExchangeAction.SELL
                ? Rs2Inventory.itemQuantity(trade.name, true) : Rs2Inventory.itemQuantity(trade.itemId));
        status = "GE placing " + trade.action + " " + trade.quantity + " x " + trade.name;
        boolean placed = Rs2GrandExchange.processOffer(request);
        // Even when processOffer reports failure, the offer may have been
        // accepted by the server before the UI acknowledgement was lost.
        // Never issue a duplicate offer under uncertain state.
        pending = trade;
        preparing = null;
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
     * permitted only when no other slot has collected value or refunds.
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
                if (offer == null || offer.getState() == GrandExchangeOfferState.EMPTY) continue;
                GrandExchangeOfferState state = offer.getState();
                if (state == GrandExchangeOfferState.BOUGHT
                        || state == GrandExchangeOfferState.SOLD
                        || isCancelled(state)
                        || offer.getQuantitySold() > 0) return false;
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
        if (offer == null || offer.itemId != trade.itemId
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
            if (capPerUnit <= previous || previous > Integer.MAX_VALUE - adjustment)
                return 0;
            return Math.min(previous + adjustment, capPerUnit);
        }
        // Never sell for less than 75% of the original guide quote.
        int minimumSellPrice = Math.max(1, (int) (trade.initialPrice * 0.75));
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
                if (offer == null || offer.getState() == GrandExchangeOfferState.EMPTY)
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
            return offer == null || offer.getState() == GrandExchangeOfferState.EMPTY;
        }).orElse(false);
    }

    private boolean monitorPending(KspF2pGatheringProfitConfig config)
    {
        Trade trade = pending;
        if (trade == null) return false;
        long now = System.currentTimeMillis();
        OfferSnapshot offer = readOffer(trade.slot);

        if (offer == null || offer.itemId != trade.itemId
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
        long bankCoinsBeforeCollect = bankCount(COINS);
        boolean issued = overview
                ? Rs2GrandExchange.collectAll(true)
                : Rs2GrandExchange.collectOffer(trade.slot, true);
        if (!issued)
        {
            nextActionAt = now + INTERACT_DELAY_MS;
            return true;
        }

        int filled = Math.max(0, Math.min(trade.quantity, offer.quantitySold));
        if (trade.action == GrandExchangeAction.SELL)
        {
            collectionCoinsBefore = inventoryCoinsBeforeCollect;
            collectionBankCoinsBefore = bankCoinsBeforeCollect;
            // Capture both balances before issuing collection. The API may
            // synchronously acknowledge an inventory or bank deposit.
            // GE reports executed consideration rather than the limit price.
            // Confirm observable net coin growth; do not assume gross proceeds.
            collectionExpectedCoins = filled > 0 ? 1L : 0L;
        }
        if (trade.action == GrandExchangeAction.BUY)
        {
            spent += Math.max(0, offer.spent); // live GE fill amount
            if (recipeTrip) recipeFunding -= Math.max(0L, offer.spent);
        }
        else
        {
            // Record actual observed coin growth after collection is acknowledged.
            Sale sale = sales.peekFirst();
            if (sale != null && sale.itemId == trade.itemId)
            {
                sale.quantity = Math.max(0, sale.quantity - filled);
                if (sale.quantity == 0) sales.removeFirst();
                if (sales.isEmpty())
                {
                    firstSaleQueuedAt = 0L;
                    forceSale = false;
                }
            }
        }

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

        LOG.info("KSP F2P GE collection issued | action={} item={} filled={} ordered={} slot={} viaOverview={} cancelled={} relist={}",
                trade.action, trade.itemId, filled, trade.quantity,
                trade.slot, overview, cancelled, relistAfterCollection != null);
        pending = null;
        collectionPendingItemId = trade.itemId;
        collectionWasBuy = trade.action == GrandExchangeAction.BUY && filled > 0;
        collectionRefreshCoins = trade.action == GrandExchangeAction.SELL && filled > 0;
        collectionBankBefore = trade.bankBefore;
        collectionQuantity = filled; // partial fills are not full orders
        collectionSlot = trade.slot;
        collectionPendingAt = System.currentTimeMillis();
        nextActionAt = now + INTERACT_DELAY_MS;
        return true;
    }

    private static final class Sale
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
