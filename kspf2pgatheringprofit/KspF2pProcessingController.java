package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import java.util.HashMap;
import java.util.Map;
import net.runelite.api.Skill;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.api.tileobject.models.Rs2TileObjectModel;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.inventory.Rs2ItemModel;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;
import net.runelite.client.plugins.microbot.util.camera.Rs2Camera;
import net.runelite.client.plugins.microbot.util.widget.Rs2Widget;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Selects production work and coordinates inventory, station and bank actions.
 * The GE controller owns funding checks and trade dispatch.
 */
final class KspF2pProcessingController
{
    private static final Logger LOG = LoggerFactory.getLogger(KspF2pProcessingController.class);
    private static final WorldPoint F2P_FURNACE = new WorldPoint(3273, 3186, 0);
    private static final long ACTION_GAP_MS = 1_350L;
    private static final long NO_PROGRESS_MS = 12_000L;
    private static final long BANK_RETRY_MS = 8_000L;
    private final Map<Integer, Integer> lastConsumableCounts = new HashMap<>();
    private KspF2pProfitGe ge;
    private int unsoldProduced;
    private long productionClickAt, lastConfirmedProductionAt;
    private boolean productionStarted, awaitingProductionWidget, jewelleryMakeAll;
    private boolean awaitingAnvilQuantity;
    private boolean productionBlocked, bankActionBlocked;
    private BankTransfer transfer;
    private int pendingOutputBeforeDeposit, pendingOutputDepositId;
    private String pendingOutputDepositName;
    private boolean sellPendingDeposit;
    private long nextActionAt, lastProgressAt, lastPickAt;
    private long bankAttemptAt, nextBankDiagnosticAt;
    private int lastBurnt, startBurnt, batchLevel;
    private final RangeYield yieldModel = new RangeYield();
    private volatile long yieldSamples;

    long yieldSamples() { return yieldSamples; }
    private BatchProgress progress;
    private java.util.UUID batchId;
    private int savedAttempts, savedOutputs, savedThread;
    private int sampledAttempts, sampledOutputs, sampledBurns;
    private GeCollectionJournal batchJournal;
    private int firstBefore, secondBefore, threadBefore, outputBefore;
    private int recordedAttempts, recordedOutputs, recordedThread;

    private void closeInventory()
    {
        if (batchJournal != null && ge != null && batchJournal == ge.history.journal()
                && method != null && recordedAttempts > 0)
            ge.history.batch(batchId, method, false, recordedAttempts, recordedOutputs, recordedThread,
                    firstBefore, secondBefore, threadBefore, outputBefore);
        batchJournal = null;
        recordedAttempts = recordedOutputs = recordedThread = 0;
    }

    private int lastOutputCount, lastInputCount, failures;
    private volatile long lastProjectedGpHour;
    private volatile ProcessingProfitMethod method;
    private volatile String status = "Waiting for processing recipe";
    private volatile long grossOutputValue, inputCost;
    private final MarketHistory marketHistory = new MarketHistory();
    private boolean screen, allowBurns;
    private int tanningCoins;
    private boolean feePending;
    private int bankEpoch = -1;
    private volatile int cookingLevel;

    boolean estimatedBurns()
    {
        ProcessingProfitMethod active = method;
        return active != null && RangeChance.estimated(active, cookingLevel);
    }

    private double success(ProcessingProfitMethod recipe)
    {
        return recipe.productionType == ProcessingProfitMethod.ProductionType.COOKING
                ? yieldModel.estimate(recipe, cookingLevel, allowBurns) : recipe.recipe.successProbability();
    }

    int projectedXpPerHour(ProcessingProfitMethod recipe)
    {
        return recipe.recipe.estimatedXpPerHour(success(recipe));
    }

    private volatile MarketHistory.Summary currentMarket;
    private volatile long buySeconds = -1, saleSeconds = -1;
    private long marketSampleAt;

    long buySeconds() { return buySeconds; }
    long saleSeconds() { return saleSeconds; }

    private void sampleMarket(ProcessingProfitMethod active)
    {
        long now = System.currentTimeMillis();
        if (now < marketSampleAt) return;
        marketSampleAt = now + 5000;
        int units = plannedBatch > 0 ? plannedBatch : ProductionBatchCalculator.units(
                active.recipe, id -> 100, id -> 0, 28, 28, active.extraSlotsPerAttempt);
        if (units <= 0) return;
        saleSeconds = currentMarket.marketSeconds(
                (long) Math.ceil(units * active.outputQuantity * success(active)), false);
        long total = 0;
        for (var input : active.recipe.requirementsFor(units).entrySet())
        {
            int id = input.getKey();
            long missing = input.getValue() - available(id);
            if (missing <= 0) continue;
            MarketHistory.Summary data = BakedFood.stockOnly(id) ? null : marketHistory.lookup(id);
            long seconds = data == null ? -1 : data.marketSeconds(missing, true);
            if (seconds < 0)
            {
                total = -1;
                break;
            }
            total += seconds;
        }
        buySeconds = total;
    }

    void pollHistory(KspF2pGatheringProfitConfig config)
    {
        boolean enabled = config.marketScreen();
        allowBurns = config.allowRangeBurns();
        cookingLevel = Rs2Player.getRealSkillLevel(Skill.COOKING);
        screen = enabled;
        marketHistory.poll(enabled);
        ProcessingProfitMethod active = method;
        yieldSamples = active == null ? 0 : yieldModel.samples(active, cookingLevel);
        currentMarket = enabled && active != null ? marketHistory.lookup(active.outputId) : null;
        if (currentMarket != null) sampleMarket(active);
        else buySeconds = saleSeconds = -1;
    }

    MarketHistory.Summary currentMarket() { return currentMarket; }

    private ProductionPolicy policy = new ProductionPolicy();
    private long departedAt;
    private boolean inventoryApproved;

    private volatile int made, plannedBatch, batchAttempts;
    int plannedBatch() { return plannedBatch; }
    int batchAttempts() { return batchAttempts; }
    long estimatedInputs() { return inputCost; }
    int failures() { return failures; }

    void start(KspF2pProfitGe ge)
    {
        batchJournal = null;
        yieldModel.clear();
        yieldSamples = 0;
        batchLevel = 0;
        recordedAttempts = recordedOutputs = recordedThread = 0;
        this.ge = ge;
        screen = false;
        marketHistory.clear();
        currentMarket = null;
        policy = new ProductionPolicy();
        unsoldProduced = 0;
        productionClickAt = lastConfirmedProductionAt = 0L;
        productionStarted = awaitingProductionWidget = jewelleryMakeAll = awaitingAnvilQuantity = false;
        productionBlocked = bankActionBlocked = feePending = false;
        bankEpoch = -1;
        transfer = null;
        pendingOutputBeforeDeposit = pendingOutputDepositId = 0;
        pendingOutputDepositName = null;
        method = null;
        plannedBatch = batchAttempts = 0;
        buySeconds = saleSeconds = -1;
        marketSampleAt = 0L;
        inventoryApproved = false;
        departedAt = 0L;
        lastConsumableCounts.clear();
        nextActionAt = lastProgressAt = lastPickAt = 0L;
        bankAttemptAt = nextBankDiagnosticAt = 0L;
        failures = made = 0;
        lastProjectedGpHour = 0L;
        grossOutputValue = inputCost = 0L;
        status = "Waiting for processing recipe";
    }

    void reset()
    {
        method = null;
        ge = null;
        marketHistory.clear();
        currentMarket = null;
        status = "Stopped";
    }

    ProcessingProfitMethod method() { return method; }
    String status() { return status; }
    int itemsMade() { return made; }
    long grossOutputValue() { return grossOutputValue; }
    long estimatedMargin() { return grossOutputValue - inputCost; }
    int estimatedGpHour() { return (int) lastProjectedGpHour; }

    /** Profit per hour AFTER GE sale tax and input prices, before travel. */
    int projectedProfitPerHour(ProcessingProfitMethod recipe)
    {
        return recipe == null ? 0 : projectedMargin(recipe).orElse(0);
    }

    private java.util.OptionalInt projectedMargin(ProcessingProfitMethod recipe)
    {
        int output = unitPrice(recipe.outputId);
        if (screen)
        {
            MarketHistory.Summary history = marketHistory.lookup(recipe.outputId);
            if (history == null || history.hourlyVolume <= 0) return java.util.OptionalInt.empty();
            output = history.conservativePrice(output);
        }
        return recipe.recipe.estimatedProfitPerHour(this::projectedInput, output, success(recipe));
    }

    private int unitPrice(int id) { return ge == null ? 0 : ge.quote(id, false); }

    private int projectedInput(int id)
    {
        if (!screen || ge == null) return inputPrice(id);
        return BakedFood.cost(id, item -> {
            MarketHistory.Summary data = marketHistory.lookup(item);
            return data == null ? 0 : data.conservativeInput(ge.quote(item, true));
        });
    }

    private int inputPrice(int id)
    {
        return ge == null ? 0 : BakedFood.cost(id, item -> ge.quote(item, true));
    }

    /**
     * The inventory alone can support a batch. Checking the bank to
     * evaluate unrelated recipes is unnecessary in this case.
     */
    boolean hasInventoryInputs(ProcessingProfitMethod recipe)
    {
        if (recipe == null) return false;
        return recipe.recipe.hasRequirements(Rs2Inventory::itemQuantity);
    }

    boolean hasStock(ProcessingProfitMethod recipe)
    {
        return recipe != null && recipe.recipe.hasRequirements(this::available);
    }

    private int available(int itemId)
    {
        if (itemId <= 0) return Integer.MAX_VALUE;
        int inInventory = Rs2Inventory.itemQuantity(itemId);
        int inBank = 0;
        if (Rs2Bank.getBankLiveEpoch() > 0)
        {
            try
            {
                inBank = Rs2Bank.bankItems().stream()
                        .filter(item -> item.getId() == itemId)
                        .mapToInt(item -> item.getQuantity()).sum();
            }
            catch (RuntimeException ex)
            {
                LOG.debug("KSP processing bank snapshot unavailable for {}", itemId);
            }
        }
        return combinedStock(inInventory, inBank);
    }

    static int combinedStock(int held, int banked)
    {
        return (int) Math.min(Integer.MAX_VALUE, (long) Math.max(0, held) + Math.max(0, banked));
    }

    private boolean eligible(KspF2pGatheringProfitConfig config, ProcessingProfitMethod candidate, int gp)
    {
        int units = gp < 0 ? Math.min(28, candidate.recipe.ownedUnits(this::available)) : 0;
        return policy.permits(config, gp, projectedXpPerHour(candidate),
                candidate.unitsHour, units, units > 0);
    }

    private double paceFactor(KspF2pGatheringProfitConfig config, ProcessingProfitMethod candidate)
    {
        double factor = !config.adaptivePace() || ge == null ? 1
                : ge.history.performance().factor(candidate.name(), candidate.unitsHour, System.currentTimeMillis());
        if (!screen) return factor;
        MarketHistory.Summary history = marketHistory.lookup(candidate.outputId);
        return history == null ? 0 : Math.min(factor, history.capacity(
                candidate.unitsHour * success(candidate) * candidate.outputQuantity));
    }

    double selectionScore(KspF2pGatheringProfitConfig config, ProcessingProfitMethod candidate,
                          int gp, int xp)
    {
        long cost = 0;
        if (config.objective() == KspF2pGatheringProfitConfig.Objective.CAPITAL_GROWTH)
        {
            int units = ProductionBatchCalculator.units(candidate.recipe, id -> Integer.MAX_VALUE,
                    id -> 0, 28, 28, candidate.extraSlotsPerAttempt);
            if (units <= 0) return Double.NEGATIVE_INFINITY;
            cost = candidate.recipe.acquisitionCost(units,
                    id -> candidate.recipe.reusableTools().contains(id) ? available(id) : 0, this::inputPrice);
        }
        return TrainingObjectiveScore.productionScore(config.objective(), gp, xp,
                config.gpWeight(), config.xpWeight(), cost) * paceFactor(config, candidate);
    }

    private boolean needsFunding;
    boolean needsFunding() { return needsFunding; }

    ProcessingProfitMethod selectBest(KspF2pGatheringProfitConfig config, Skill filter)
    {
        needsFunding = false;
        ProcessingProfitMethod best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        boolean priority = false;
        // Keep these caches local. Banking and trading must always read fresh quantities.
        Map<Skill, Integer> levels = new java.util.EnumMap<>(Skill.class);
        levels.put(Skill.COOKING, cookingLevel);
        Map<Integer, Integer> counts = new HashMap<>();
        java.util.function.IntUnaryOperator stock = id -> counts.computeIfAbsent(id, this::available);
        var target = config.processingTarget();
        boolean manual = target != KspF2pGatheringProfitConfig.ProcessingTarget.AUTO;
        boolean stockOnly = config.stockOnly();
        for (ProcessingProfitMethod candidate : ProcessingProfitMethod.values())
        {
            if (filter != null && candidate.skill != filter) continue;
            if (!SkillGoals.allows(config, candidate.skill)) continue;
            // New fee-bearing activities require explicit selection.
            if (!manual && candidate.recipe.station() == ProductionRecipe.Station.TANNER) continue;
            if (manual && !candidate.name().equals(target.name())) continue;
            int level = levels.computeIfAbsent(candidate.skill, skill -> Rs2Player.getRealSkillLevel(skill));
            if (!RangeChance.eligible(candidate, level, manual, stockOnly)) continue;
            if (RangeChance.success(candidate, level, allowBurns) <= 0 || SkillGoals.reached(config, candidate.skill, level)) continue;
            boolean requiresStock = stockOnly || BakedFood.stockOnly(candidate.firstId);
            boolean needsInputs = (requiresStock || !manual) && !candidate.recipe.hasRequirements(stock);
            if (requiresStock && needsInputs) continue;
            if (needsInputs && config.marketScreen() && ge != null && ge.waitingForLimit(candidate)) continue;
            boolean unfunded = needsInputs && (ge == null || !ge.canFund(candidate, config));
            if (unfunded && (!config.geAutoTrade() || !config.geAutoBuy() || !config.geAutoSell()
                    || !Rs2Bank.isOpen() || needsFunding)) continue;

            java.util.OptionalInt projection = projectedMargin(candidate);
            if (projection.isEmpty()) continue;
            int value = projection.getAsInt();
            int xp = projectedXpPerHour(candidate);
            if (!eligible(config, candidate, value)) continue;
            if (unfunded)
            {
                needsFunding = true;
                continue;
            }
            if (manual) return candidate;
            double score = selectionScore(config, candidate, value, xp);
            boolean preferred = SkillGoals.preferred(config, candidate.skill);
            if (SkillGoals.better(preferred, score, priority, bestScore))
            {
                priority = preferred;
                best = candidate;
                bestScore = score;
            }
        }
        return best;
    }

    void choose(ProcessingProfitMethod next)
    {
        if (next == method) return;
        closeInventory();
        confirmDepositedOutputs();
        if (method != null && unsoldProduced > 0 && ge != null)
            LOG.info("KSP processing method change | previous={} unbankedOutputs={}", method, unsoldProduced);
        method = next;
        batchLevel = 0;
        yieldSamples = 0;
        plannedBatch = batchAttempts = 0;
        buySeconds = saleSeconds = -1;
        marketSampleAt = 0L;
        inventoryApproved = false;
        departedAt = 0L;
        lastConsumableCounts.clear();
        nextActionAt = lastProgressAt = bankAttemptAt = 0L;
        lastBurnt = next == null || BakedFood.burntId(next.firstId) == 0 ? 0
                : Rs2Inventory.itemQuantity(BakedFood.burntId(next.firstId));
        lastOutputCount = next == null ? 0 : Rs2Inventory.itemQuantity(next.outputId);
        lastInputCount = next == null ? 0 : Rs2Inventory.itemQuantity(next.firstId);
        unsoldProduced = 0;
        productionClickAt = lastConfirmedProductionAt = 0L;
        productionStarted = awaitingProductionWidget = jewelleryMakeAll = awaitingAnvilQuantity = false;
        productionBlocked = bankActionBlocked = feePending = false;
        bankEpoch = -1;
        if (next == null)
        {
            status = "No affordable processing recipe";
            lastProjectedGpHour = 0L;
            return;
        }
        lastProjectedGpHour = projectedProfitPerHour(next);
        status = "Selected " + next.outputName;
        LOG.info("KSP F2P processing selected | skill={} recipe={} marginGpHour={}",
                next.skill, next.name(), lastProjectedGpHour);
    }

    void tick(KspF2pGatheringProfitConfig config)
    {
        if (productionBlocked || bankActionBlocked)
        {
            return;
        }
        ProcessingProfitMethod recipe = method;
        if (recipe == null)
        {
            if (System.currentTimeMillis() - lastPickAt >= 15_000L)
            {
                lastPickAt = System.currentTimeMillis();
                Skill filter = skillForMode(config.skillMode());
                var target = config.processingTarget();
                if (target != KspF2pGatheringProfitConfig.ProcessingTarget.AUTO)
                {
                    ProcessingProfitMethod requested = ProcessingProfitMethod.valueOf(target.name());
                    if (!RangeChance.eligible(requested, cookingLevel, true, config.stockOnly()) && allowBurns)
                    {
                        status = "Estimated burns need stock-only mode";
                        return;
                    }
                    if (requested.productionType == ProcessingProfitMethod.ProductionType.COOKING
                            && success(requested) <= 0)
                    {
                        int required = RangeChance.success(requested, requested.level, allowBurns) > 0
                                ? requested.level : requested.minimumSelectionLevel;
                        status = "Requires Cooking " + required + " for selected range settings";
                        return;
                    }
                }
                ProcessingProfitMethod next = selectBest(config, filter);
                if (next == null && filter != null && SkillGoals.reached(config, filter, Rs2Player.getRealSkillLevel(filter)))
                {
                    status = filter + " goal reached";
                    return;
                }
                if (next == null && needsFunding && ge != null && ge.recoverCapital(null, config))
                {
                    status = ge.status();
                    return;
                }
                choose(next);
                if (next == null && config.stockOnly()) status = "No eligible recipe with owned inputs";
                else if (screen && next == null) status = "No eligible recipe with fresh market history";
            }
            return;
        }

        long now = System.currentTimeMillis();
        boolean spinning = recipe.recipe.station() == ProductionRecipe.Station.SPINNING_WHEEL;
        boolean rangeCooking = recipe.recipe.station() == ProductionRecipe.Station.RANGE;
        boolean tanning = recipe.recipe.station() == ProductionRecipe.Station.TANNER;
        int fee = recipe.recipe.feePerAttempt();
        var preferredBank = tanning ? TanningProduction.BANK : spinning ? WoolSpinningProduction.BANK : rangeCooking ? FishRangeProduction.BANK : null;
        if (transfer != null)
        {
            BankTransfer.Result result = transfer.observe(Rs2Inventory.itemQuantity(transfer.item), now,
                    Rs2Bank.getBankLiveEpoch(), ge.transferCount(transfer.bankItem));
            if (result != BankTransfer.Result.COMPLETE)
            {
                bankActionBlocked = result == BankTransfer.Result.REVIEW;
                status = bankActionBlocked ? "Check bank transfer for " + transfer.item
                        : "Waiting for bank inventory acknowledgement";
                return;
            }
            transfer = null;
        }
        confirmDepositedOutputs();
        int burntId = BakedFood.burntId(recipe.firstId);
        int burnt = rangeCooking ? RangeYield.burntCount(recipe, id -> Rs2Inventory.itemQuantity(id),
                name -> Rs2Inventory.itemQuantity(name, true)) : 0;
        boolean unexpectedBurn = burnt > lastBurnt && lastProgressAt > 0 && !Rs2Bank.isOpen();
        lastBurnt = burnt;
        int produced = Rs2Inventory.itemQuantity(recipe.outputId);
        int remaining = Rs2Inventory.itemQuantity(recipe.firstId);
        if (tanning && feePending)
        {
            if (Rs2Bank.isOpen())
            {
                productionBlocked = true;
                status = "Bank opened during tanning: review";
                return;
            }
            int spent = tanningCoins - Rs2Inventory.itemQuantity(TanningProduction.COINS);
            int consumed = lastInputCount - remaining;
            int gained = produced - lastOutputCount;
            if (!TanningProduction.complete(lastInputCount, consumed, gained, spent, fee))
            {
                productionBlocked = now - productionClickAt >= NO_PROGRESS_MS;
                status = productionBlocked ? "Tan All unconfirmed: review" : "Verifying tanning fee and output";
                return;
            }
            feePending = false;
        }
        for (ProcessingProfitMethod.Ingredient consumable : recipe.recipe.consumables())
        {
            int id = consumable.itemId;
            int quantity = Rs2Inventory.itemQuantity(id);
            Integer previous = lastConsumableCounts.put(id, quantity);
            if (previous != null && lastProgressAt > 0L && !Rs2Bank.isOpen() && previous > quantity)
            {
                recordedThread += previous - quantity;
                inputCost += (long) (previous - quantity) * inputPrice(id);
            }
        }
        if (lastProgressAt > 0L && !Rs2Bank.isOpen() && (produced > lastOutputCount || remaining < lastInputCount))
        {
            int gain = Math.max(0, produced - lastOutputCount);
            made += gain;
            unsoldProduced += gain;
            grossOutputValue += gain * (long) unitPrice(recipe.outputId);
            int attempts = progress.newAttempts(remaining, recordedAttempts);
            batchAttempts += attempts;
            recordedAttempts += attempts;
            recordedOutputs += gain;
            inputCost += attempts * ((long) recipe.firstAmount * inputPrice(recipe.firstId)
                    + (long) recipe.secondAmount * inputPrice(recipe.secondId) + recipe.recipe.feePerAttempt());
            lastProgressAt = now;
            lastConfirmedProductionAt = now;
            productionStarted = true;
            if (recipe.recipe.station() == ProductionRecipe.Station.NONE
                    && recipe.productionType != ProcessingProfitMethod.ProductionType.LEATHER_CRAFTING)
                productionClickAt = 0L;
            failures = 0;
        }
        lastOutputCount = produced;
        lastInputCount = remaining;
        int secondary = recipe.secondId > 0 ? Rs2Inventory.itemQuantity(recipe.secondId) : 0;
        boolean balanced = inventoryApproved && progress.settled(remaining, secondary, recordedAttempts,
                recordedOutputs, burnt - startBurnt, rangeCooking);
        if (balanced && recordedAttempts > 0 && !Rs2Bank.isOpen())
        {
            if (batchLevel > 0 && recordedAttempts > sampledAttempts)
            {
                yieldModel.observe(recipe, batchLevel, cookingLevel, recordedAttempts - sampledAttempts,
                        recordedOutputs - sampledOutputs, burnt - startBurnt - sampledBurns);
                batchLevel = cookingLevel;
                sampledAttempts = recordedAttempts;
                sampledOutputs = recordedOutputs;
                sampledBurns = burnt - startBurnt;
            }
            // Never checkpoint a possible delayed output as a failed iron smelt.
            if (batchJournal != null && batchJournal == ge.history.journal()
                    && (rangeCooking || recipe.recipe.successProbability() == 1 || recordedOutputs == recordedAttempts)
                    && (savedAttempts != recordedAttempts || savedOutputs != recordedOutputs || savedThread != recordedThread))
            {
                ge.history.batch(batchId, recipe, true, recordedAttempts, recordedOutputs, recordedThread,
                        firstBefore, secondBefore, threadBefore, outputBefore);
                savedAttempts = recordedAttempts;
                savedOutputs = recordedOutputs;
                savedThread = recordedThread;
            }
        }
        if (unexpectedBurn && config.pauseOnBurn() && cookingLevel >= recipe.minimumSelectionLevel)
        {
            productionBlocked = true;
            status = "Unexpected burn: check Cooking level";
            return;
        }

        if (now < nextActionAt) return;
        if (Rs2Player.isAnimating())
        {
            status = "Processing " + recipe.outputName;
            productionStarted = true;
            lastConfirmedProductionAt = now;
            return;
        }

        // A bank trip ends each batch; prefer the selected recipe while stock
        // remains, and return to AUTO selection when its inputs are exhausted.
        if (tanning && !inventoryApproved && !config.processingTarget().name().equals(recipe.name()))
        {
            choose(null);
            status = "Tanning needs a fixed recipe";
            return;
        }
        if (!inventoryApproved && !RangeChance.eligible(recipe, cookingLevel,
                config.processingTarget().name().equals(recipe.name()), config.stockOnly()))
        {
            choose(null);
            status = "Early estimate needs fixed stock-only recipe";
            return;
        }
        if (Rs2Bank.isOpen() || !hasInventoryInputs(recipe)
                || (tanning && !inventoryApproved && departedAt == 0)
                || (tanning && Rs2Inventory.itemQuantity(TanningProduction.COINS) < remaining * fee)
                || (recipe == ProcessingProfitMethod.BAKE_CAKE && remaining > Rs2Inventory.emptySlotCount())
                || (recipe.productionType == ProcessingProfitMethod.ProductionType.ANVIL_SMITHING
                && AnvilProduction.hasMixedBars(recipe.firstId, Rs2Inventory::itemQuantity)))
        {
            if (inventoryApproved && !balanced)
            {
                productionBlocked = Rs2Bank.isOpen() || now - lastProgressAt >= NO_PROGRESS_MS;
                status = productionBlocked ? "Batch counts disagree: review" : "Waiting for final batch counts";
                return;
            }
            // Bank travel and withdrawal are not processing stalls. Restart
            // the production watchdog only after the next actual click.
            batchLevel = 0;
            closeInventory();
            productionClickAt = lastConfirmedProductionAt = 0;
            awaitingProductionWidget = productionStarted = awaitingAnvilQuantity = jewelleryMakeAll = false;
            lastProgressAt = 0L;
            inventoryApproved = false;
            failures = 0;
            if (!Rs2Bank.isOpen())
            {
                // A previous bank route can still be active after the
                // initiating call returns. Never override it with another
                // bank command or a destination walk every scheduler tick.
                if (bankEpoch < 0) bankEpoch = Rs2Bank.getBankLiveEpoch();
                status = "Opening bank for " + recipe.outputName;
                if (Rs2Player.isMoving() || Rs2Walker.getCurrentTarget() != null)
                {
                    if (now >= nextBankDiagnosticAt)
                    {
                        LOG.info("KSP F2P processing bank travel pending | recipe={} player={} walkerTarget={}",
                                recipe.name(), Rs2Player.getWorldLocation(), Rs2Walker.getCurrentTarget());
                        nextBankDiagnosticAt = now + 15_000L;
                    }
                    KspF2pProfitBank.open(preferredBank);
                    return;
                }
                if (bankAttemptAt > 0L && now - bankAttemptAt < BANK_RETRY_MS)
                    return;
                bankAttemptAt = now;
                LOG.info("KSP F2P processing opening bank | recipe={} firstInv={} secondInv={} outputInv={}",
                        recipe.name(), remaining,
                        recipe.secondId == 0 ? 0 : Rs2Inventory.itemQuantity(recipe.secondId), produced);
                KspF2pProfitBank.open(preferredBank);
                nextActionAt = System.currentTimeMillis() + ACTION_GAP_MS;
                return;
            }
            if (!Rs2Bank.verifyBankMirrorAfterOpen(bankEpoch < 0, bankEpoch))
            {
                if (bankAttemptAt == 0) bankAttemptAt = now;
                bankActionBlocked = now - bankAttemptAt >= 15000;
                status = bankActionBlocked ? "Bank contents stale: review" : "Waiting for bank contents";
                return;
            }
            bankEpoch = -1;
            bankAttemptAt = 0L;

            var keep = new java.util.HashSet<>(recipe.recipe.requirementsFor(1).keySet());
            if (tanning) keep.add(TanningProduction.COINS);
            int unwantedId = -1;
            for (Rs2ItemModel item : Rs2Inventory.all())
            {
                int id = item.getId();
                if (!keep.contains(id))
                {
                    unwantedId = id;
                    break;
                }
            }
            if (unwantedId > 0)
            {
                status = "Depositing items not needed for " + recipe.outputName;
                if (unsoldProduced > 0 && produced > 0 && ge != null)
                {
                    pendingOutputDepositId = recipe.outputId;
                    pendingOutputBeforeDeposit = produced;
                    pendingOutputDepositName = recipe.outputName;
                    sellPendingDeposit = config.geAutoTrade() && config.geAutoSell();
                }
                trackBankAction(pendingOutputDepositId > 0 ? pendingOutputDepositId : unwantedId, 0);
                // Only move the stack whose bank delta is being verified.
                Rs2Bank.depositAll(transfer.item);
                nextActionAt = now + ACTION_GAP_MS;
                return;
            }

            if (SkillGoals.reached(config, recipe.skill, Rs2Player.getRealSkillLevel(recipe.skill)))
            {
                choose(null);
                status = recipe.skill + " goal reached";
                Rs2Bank.closeBank();
                return;
            }

            java.util.OptionalInt projection = projectedMargin(recipe);
            if (projection.isEmpty() || !eligible(config, recipe, projection.getAsInt()))
            {
                choose(null);
                status = "Restock paused: margin or training limit";
                return;
            }
            if (projection.getAsInt() >= 0 && ge != null && ge.ensureRecipe(recipe, config))
            {
                status = ge.status();
                if ((status.startsWith("Insufficient capital") || config.marketScreen() && ge.waitingForLimit(recipe))
                        && config.processingTarget() == KspF2pGatheringProfitConfig.ProcessingTarget.AUTO)
                    choose(null);
                return;
            }
            if (!hasStock(recipe))
            {
                status = "Out of inputs: " + recipe.outputName;
                choose(null);
                Rs2Bank.closeBank();
                nextActionAt = now + 15_000L;
                return;
            }
            if (!Rs2Bank.hasWithdrawAsItem())
            {
                status = "Setting item withdrawal for " + recipe.outputName;
                Rs2Bank.setWithdrawAsItem();
                nextActionAt = now + ACTION_GAP_MS;
                return;
            }
            if (recipe.toolId > 0 && !Rs2Inventory.hasItem(recipe.toolId))
            {
                status = "Withdrawing " + recipe.toolName;
                trackBankAction(recipe.toolId, 1);
                Rs2Bank.withdrawOne(recipe.toolId);
                nextActionAt = now + ACTION_GAP_MS;
                return;
            }
            if (recipe == ProcessingProfitMethod.BAKE_CAKE && remaining > Rs2Inventory.emptySlotCount())
            {
                status = "Making room for returned cake tins";
                trackBankAction(recipe.firstId, 0);
                Rs2Bank.depositAll(recipe.firstId);
                nextActionAt = now + ACTION_GAP_MS;
                return;
            }
            int secondHeld = recipe.secondId == 0 ? 0 : Rs2Inventory.itemQuantity(recipe.secondId);
            int units = ProductionBatchCalculator.units(recipe.recipe, this::available,
                    Rs2Inventory::itemQuantity, Rs2Inventory.emptySlotCount(), 28, recipe.extraSlotsPerAttempt);
            if (tanning)
            {
                if (Rs2Bank.getBankLiveEpoch() <= 0 || ge == null)
                {
                    status = "Waiting for live tanning funds";
                    return;
                }
                int coins = Rs2Inventory.itemQuantity(TanningProduction.COINS);
                units = TanningProduction.plannedUnits(units, remaining, coins, Rs2Inventory.emptySlotCount(),
                        ge.spendingBudget(config), fee);
                if (units == 0)
                {
                    status = "Tanning paused: check fee reserve";
                    return;
                }
                if (remaining > units)
                {
                    status = "Adjusting cowhides for tanning fees";
                    trackBankAction(recipe.firstId, 0);
                    Rs2Bank.depositAll(recipe.firstId);
                    nextActionAt = now + ACTION_GAP_MS;
                    return;
                }
                if (coins < units * fee)
                {
                    status = "Withdrawing tanning fees";
                    trackBankAction(TanningProduction.COINS, units * fee - coins);
                    Rs2Bank.withdrawX(TanningProduction.COINS, units * fee - coins);
                    nextActionAt = now + ACTION_GAP_MS;
                    return;
                }
            }
            plannedBatch = units;
            if (units == 0)
            {
                int excessId = remaining > recipe.firstAmount ? recipe.firstId
                        : secondHeld > recipe.secondAmount ? recipe.secondId : 0;
                if (excessId == 0)
                {
                    status = "Not enough inventory space for " + recipe.outputName;
                    nextActionAt = now + 5_000L;
                    return;
                }
                status = "Rebalancing leftover recipe ingredients";
                trackBankAction(excessId, 0);
                Rs2Bank.depositAll(excessId);
                nextActionAt = now + ACTION_GAP_MS;
                return;
            }
            for (Map.Entry<Integer, Long> requirement : recipe.recipe.requirementsFor(units).entrySet())
            {
                int id = requirement.getKey();
                int missing = (int) (requirement.getValue() - Rs2Inventory.itemQuantity(id));
                if (missing <= 0) continue;
                status = "Withdrawing input " + id + " for " + recipe.outputName;
                trackBankAction(id, missing);
                Rs2Bank.withdrawX(id, missing);
                nextActionAt = now + ACTION_GAP_MS;
                return;
            }
            if (departedAt > 0 && ge != null)
            {
                ge.history.pace(recipe.name(), batchAttempts, now - departedAt, now);
            }
            batchAttempts = 0;
            departedAt = now;
            Rs2Bank.closeBank();
            nextActionAt = now + ACTION_GAP_MS;
            return;
        }

        bankAttemptAt = 0L;

        if (!inventoryApproved)
        {
            java.util.OptionalInt projection = projectedMargin(recipe);
            int held = remaining / recipe.firstAmount;
            if (recipe.secondId > 0)
                held = Math.min(held, Rs2Inventory.itemQuantity(recipe.secondId) / recipe.secondAmount);
            if (projection.isEmpty() || !policy.permits(config, projection.getAsInt(),
                    projectedXpPerHour(recipe), recipe.unitsHour, held, held > 0))
            {
                choose(null);
                status = "Production paused: margin or training limit";
                return;
            }
            policy.commit(projection.getAsInt(), recipe.unitsHour, held);
            progress = new BatchProgress(recipe, remaining,
                    recipe.secondId > 0 ? Rs2Inventory.itemQuantity(recipe.secondId) : 0);
            inventoryApproved = true;
            batchLevel = estimatedBurns() ? cookingLevel : 0;
            startBurnt = burnt;
            batchId = java.util.UUID.randomUUID();
            savedAttempts = savedOutputs = savedThread = 0;
            sampledAttempts = sampledOutputs = sampledBurns = 0;
            batchJournal = ge == null ? null : ge.history.journal();
            if (batchJournal != null)
            {
                firstBefore = available(recipe.firstId);
                secondBefore = recipe.secondId == 0 ? 0 : available(recipe.secondId);
                threadBefore = recipe.recipe.consumables().isEmpty() ? 0 : available(1734);
                outputBefore = available(recipe.outputId);
            }
            lastProjectedGpHour = Math.round(projection.getAsInt() * paceFactor(config, recipe));
        }

        // A furnace/combine click only opens the production widget. Acknowledge
        // that transition once, then select Make-All a single time.
        boolean jewellery = recipe.recipe.interaction() == ProductionRecipe.Interface.GOLD_JEWELLERY;
        boolean anvil = recipe.recipe.station() == ProductionRecipe.Station.ANVIL;
        boolean stationRequired = recipe.recipe.station() != ProductionRecipe.Station.NONE;
        boolean stationWidgetOpen = stationRequired && (tanning ? TanningProduction.open(recipe.outputId) : anvil ? AnvilProduction.isOpen()
                : jewellery ? GoldJewelleryProduction.isOpen()
                : spinning ? WoolSpinningProduction.isOpen(Rs2Player.getWorldLocation())
                : rangeCooking ? FishRangeProduction.isOpen(Rs2Player.getWorldLocation())
                : Rs2Widget.isSmithingWidgetOpen() || Rs2Widget.isProductionWidgetOpen());
        if (!stationWidgetOpen) jewelleryMakeAll = awaitingAnvilQuantity = false;
        if (awaitingAnvilQuantity && anvil && stationWidgetOpen
                && !AnvilProduction.needsQuantityChange(remaining / recipe.firstAmount))
        {
            awaitingAnvilQuantity = false;
            productionClickAt = 0L;
        }
        boolean inventoryWidget = !stationRequired && Rs2Widget.isProductionWidgetOpen();
        if (awaitingProductionWidget && (stationWidgetOpen || inventoryWidget))
        {
            awaitingProductionWidget = false;
            productionClickAt = 0L;
        }
        // A running batch may pause briefly between bars. No re-click until
        // a full no-progress window or exhausted inputs.
        if (productionClickAt > 0L)
        {
            long anchor = Math.max(productionClickAt, lastConfirmedProductionAt);
            if (now - anchor < NO_PROGRESS_MS)
            {
                status = productionStarted ? "Processing batch (awaiting next output)"
                        : "Waiting for production acknowledgement";
                return;
            }
            failures++;
            productionClickAt = 0L;
            productionStarted = false;
            if (failures >= 3)
            {
                productionBlocked = true;
                status = "Production stalled after 3 attempts; manual review";
                return;
            }
            LOG.warn("KSP processing no progress | recipe={} attempts={} invInput={} invOutput={}",
                    recipe, failures, remaining, produced);
        }

        if (tanning)
        {
            if (stationWidgetOpen)
            {
                tanningCoins = Rs2Inventory.itemQuantity(TanningProduction.COINS);
                feePending = TanningProduction.tanAll(recipe.outputId);
                status = feePending ? "Tanning " + recipe.outputName
                        : "Tan All unavailable for " + recipe.outputName;
            }
            else if (!TanningProduction.ellisLoaded())
            {
                status = "Walking to Ellis in Al Kharid";
                if (Rs2Player.isMoving() || Rs2Walker.getCurrentTarget() != null) return;
                Rs2Walker.walkTo(F2P_FURNACE, 2);
            }
            else
            {
                status = "Trading with Ellis";
                awaitingProductionWidget = TanningProduction.trade();
            }
            productionClickAt = now;
        }
        else if (!stationRequired)
        {
            InventoryProduction.Action action = InventoryProduction.action(recipe, inventoryWidget);
            boolean dispatched = InventoryProduction.dispatch(recipe, action);
            awaitingProductionWidget = dispatched && !inventoryWidget;
            productionClickAt = now;
            status = !dispatched ? "Inventory action unconfirmed: " + recipe.outputName
                    : inventoryWidget ? "Selecting production quantity" : "Combining inputs for " + recipe.outputName;
        }
        else
        {
            WorldPoint current = Rs2Player.getWorldLocation();
            if (current == null) return;
            WorldPoint approach = spinning ? WoolSpinningProduction.WHEEL
                    : rangeCooking ? FishRangeProduction.APPROACH : anvil ? AnvilProduction.APPROACH : F2P_FURNACE;
            String stationName = spinning ? "Spinning wheel" : rangeCooking ? "Edgeville stove"
                    : anvil ? "Anvil" : "Furnace";
            var stations = Microbot.getRs2TileObjectCache().query();
            if (!rangeCooking) stations = stations.withName(stationName);
            Rs2TileObjectModel station = stations
                    .within(approach, spinning ? 1 : rangeCooking || anvil ? 5 : 8)
                    .where(object -> !rangeCooking || object.getId() == FishRangeProduction.STOVE_ID)
                    .where(object -> object.isReachable() && object.getLocalLocation() != null
                            && (spinning || rangeCooking || Rs2Camera.isTileOnScreen(object.getLocalLocation())))
                    .nearestOnClientThread();
            if (station != null && Rs2Walker.getCurrentTarget() != null)
                Rs2Walker.setTarget(null);
            if (station == null && !stationWidgetOpen)
            {
                status = spinning ? "Walking to Lumbridge Castle spinning wheel"
                        : rangeCooking ? "Walking to Edgeville stove"
                        : anvil ? "Walking to Varrock West anvil" : "Walking to Al Kharid furnace";
                if (!Rs2Player.isMoving() && Rs2Walker.getCurrentTarget() == null)
                    Rs2Walker.walkTo(approach, 1);
                nextActionAt = now + ACTION_GAP_MS;
                return;
            }
            if (stationWidgetOpen && spinning)
            {
                status = WoolSpinningProduction.spinAll(recipe.outputName)
                        ? "Spinning wool" : "Wool spinning product unavailable";
                productionClickAt = now;
            }
            else if (stationWidgetOpen && rangeCooking)
            {
                status = FishRangeProduction.cookAll(recipe.outputName)
                        ? "Cooking " + recipe.outputName : "Cooking product unavailable: " + recipe.outputName;
                productionClickAt = now;
            }
            else if (stationWidgetOpen && anvil)
            {
                status = "Smithing " + recipe.outputName;
                int products = remaining / recipe.firstAmount;
                if (AnvilProduction.needsQuantityChange(products))
                {
                    awaitingAnvilQuantity = AnvilProduction.selectAll();
                    productionClickAt = now;
                    if (!awaitingAnvilQuantity) status = "Anvil Make All control unavailable";
                }
                else
                {
                    if (!AnvilProduction.selectProduct(recipe.anvilProductChild))
                        status = "Anvil product unavailable: " + recipe.outputName;
                    productionClickAt = now;
                }
            }
            else if (stationWidgetOpen && jewellery)
            {
                status = "Selecting " + recipe.outputName;
                if (!jewelleryMakeAll)
                {
                    jewelleryMakeAll = Rs2Widget.clickWidget("All", true);
                    if (!jewelleryMakeAll)
                    {
                        status = "Jewellery Make All control unavailable";
                        productionClickAt = now;
                    }
                }
                else
                {
                    if (!GoldJewelleryProduction.selectOutput(recipe.outputId))
                        status = "Jewellery output unavailable: " + recipe.outputName;
                    productionClickAt = now;
                }
            }
            else if (stationWidgetOpen)
            {
                status = "Smelting " + recipe.outputName;
                Rs2Widget.enableQuantityOption("All");
                boolean clicked = Rs2Widget.handleProcessingInterface(recipe.outputName);
                if (!clicked) clicked = Rs2Widget.clickWidget(recipe.outputName, true);
                if (!clicked) status = "Smelting selection unconfirmed";
                productionClickAt = now;
            }
            else
            {
                status = "Opening " + stationName;
                if (station != null && station.isReachable() && station.getLocalLocation() != null)
                {
                    if (!Rs2Camera.isTileOnScreen(station.getLocalLocation()))
                    {
                        Rs2Camera.turnTo(station);
                        nextActionAt = now + ACTION_GAP_MS;
                        return;
                    }
                    if (burntId != 0 && Rs2Inventory.get(recipe.firstId) == null) return;
                    boolean dispatched = burntId != 0
                            ? Rs2Inventory.useUnNotedItemOnObject(Rs2Inventory.get(recipe.firstId).getName(), station)
                            : jewellery
                            ? Rs2Inventory.useUnNotedItemOnObject("Gold bar", station)
                            : station.click(spinning ? "Spin" : rangeCooking ? "Cook" : anvil ? "Smith" : "Smelt");
                    productionClickAt = now;
                    awaitingProductionWidget = dispatched;
                }
                else status = "Waiting for reachable " + stationName;
            }
        }
        if (lastProgressAt == 0L) lastProgressAt = now;
        nextActionAt = now + ACTION_GAP_MS;
    }

    private void trackBankAction(int itemId, int withdrawal)
    {
        Rs2ItemModel carried = withdrawal == 0 ? Rs2Inventory.get(itemId) : null;
        int bankItem = carried != null && carried.isNoted() ? carried.getUnNotedId() : itemId;
        transfer = new BankTransfer(itemId, Rs2Inventory.itemQuantity(itemId), withdrawal,
                System.currentTimeMillis(), Rs2Bank.getBankLiveEpoch(), bankItem, ge.transferCount(bankItem));
    }

    boolean awaitingAction()
    {
        return transfer != null || feePending || productionClickAt > 0 || inventoryApproved;
    }

    void appendCarriedSales(Map<Integer, Integer> carried)
    {
        ProcessingProfitMethod recipe = method;
        if (recipe != null)
            carried.merge(recipe.outputId, Math.max(0, unsoldProduced), Math::max);
    }

    boolean awaitingDeposit()
    {
        return unsoldProduced > 0 || pendingOutputDepositId > 0 || awaitingAction();
    }

    static int depositedProducts(int made, int before, int left)
    {
        return Math.max(0, Math.min(made, before - Math.max(0, left)));
    }

    private void confirmDepositedOutputs()
    {
        if (pendingOutputDepositId <= 0 || ge == null) return;
        int left = Rs2Inventory.itemQuantity(pendingOutputDepositId);
        if (left >= pendingOutputBeforeDeposit) return;
        int toSell = depositedProducts(unsoldProduced, pendingOutputBeforeDeposit, left);
        if (toSell > 0)
        {
            // A later bank reconciliation replaces absolute quantities. Stock-only
            // recipes and baked foods can complete without such a scan.
            if (sellPendingDeposit)
                ge.recordSale(pendingOutputDepositId, pendingOutputDepositName, toSell);
            unsoldProduced -= toSell;
        }
        pendingOutputDepositId = pendingOutputBeforeDeposit = 0;
        pendingOutputDepositName = null;
    }

    static Skill skillForMode(KspF2pGatheringProfitConfig.SkillMode mode)
    {
        switch (mode)
        {
            case COOKING: return Skill.COOKING;
            case CRAFTING: return Skill.CRAFTING;
            case SMITHING: return Skill.SMITHING;
            default: return null;
        }
    }
}
