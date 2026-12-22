package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import net.runelite.api.Player;
import net.runelite.api.NPCComposition;
import net.runelite.api.ObjectID;
import net.runelite.api.Experience;
import net.runelite.api.Skill;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.kspsupport.KspBreakAwareScript;
import net.runelite.client.plugins.microbot.api.npc.models.Rs2NpcModel;
import net.runelite.client.plugins.microbot.api.tileobject.models.Rs2TileObjectModel;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.depositbox.DepositBoxLocation;
import net.runelite.client.plugins.microbot.util.depositbox.Rs2DepositBox;
import net.runelite.client.plugins.microbot.util.equipment.Rs2Equipment;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.inventory.Rs2ItemModel;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.security.Login;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;

import java.util.Arrays;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class KspF2pGatheringProfitScript extends KspBreakAwareScript
{
    private static final Logger LOG = LoggerFactory.getLogger(KspF2pGatheringProfitScript.class);
    public enum EscapeState { SAFE, THREAT, RETREATING, HOPPING, COOLDOWN }

    private static final WorldPoint PORT_SARIM_DOCK = new WorldPoint(3029, 3217, 0);
    private static final WorldPoint KARAMJA_DOCK = new WorldPoint(2956, 3146, 0);
    private static final String[] KARAMJA_SAILORS = {"Seaman Lorris", "Seaman Thresnor", "Captain Tobias"};
    private static final Set<Integer> COPPER_ROCK_IDS = new HashSet<>(Arrays.asList(
            ObjectID.COPPER_ROCKS, ObjectID.COPPER_ROCKS_10943,
            ObjectID.COPPER_ROCKS_11161, ObjectID.COPPER_ROCKS_37944));
    private static final Set<Integer> TIN_ROCK_IDS = new HashSet<>(Arrays.asList(
            ObjectID.TIN_ROCKS, ObjectID.TIN_ROCKS_11360,
            ObjectID.TIN_ROCKS_11361, ObjectID.TIN_ROCKS_37945));
    private static final String COINS = "Coins";
    private static final int KARAMJA_MIN_DEPARTURE_COINS = 60;
    private static final int KARAMJA_MIN_RETURN_COINS = 30;
    private static final int KARAMJA_COIN_TARGET = 1_000;
    private static final int FEATHER_RESTOCK_THRESHOLD = 100;

    private static final ToolTier[] MINING_TOOLS = {
            new ToolTier("Rune pickaxe", 41), new ToolTier("Adamant pickaxe", 31),
            new ToolTier("Mithril pickaxe", 21), new ToolTier("Black pickaxe", 11),
            new ToolTier("Steel pickaxe", 6), new ToolTier("Iron pickaxe", 1),
            new ToolTier("Bronze pickaxe", 1)
    };
    private static final ToolTier[] WOODCUTTING_TOOLS = {
            new ToolTier("Rune axe", 41), new ToolTier("Adamant axe", 31),
            new ToolTier("Mithril axe", 21), new ToolTier("Black axe", 11),
            new ToolTier("Steel axe", 6), new ToolTier("Iron axe", 1),
            new ToolTier("Bronze axe", 1)
    };

    private KspF2pGatheringProfitConfig config;
    private final KspF2pCombatController combatController = new KspF2pCombatController();
    private final KspF2pProcessingController processingController = new KspF2pProcessingController();
    private final KspF2pProfitGe geController = new KspF2pProfitGe();
    private final Map<Integer, Integer> gatherDepositPending = new HashMap<>();
    private final Map<Integer, String> gatherDepositNames = new HashMap<>();
    private volatile KspF2pGatheringProfitConfig.SkillMode effectiveMode;
    private long lastAutoDecisionAt, bankAuditStartedAt;
    // Observational telemetry only: never feeds input timing or decisions.
    private final Map<String, Long> activityMillis = new HashMap<>();
    private long activitySampleAt;
    private String previousActivity;
    private volatile String observedActivity = "Starting";
    private volatile long observedActivityMillis, observedSessionMillis;
    private boolean initialBankAuditComplete;
    private int cookingStartXp, craftingStartXp, smithingStartXp;
    private int attackStartXp, strengthStartXp, defenceStartXp, rangedStartXp,
            magicStartXp, hitpointsStartXp, prayerStartXp;
    private volatile long lastCombatXpSampleAt;
    private volatile int cachedCombatXpGained;
    private long skillProgressSampleAt;
    private KspF2pGatheringProfitConfig.SkillMode skillProgressMode;
    private List<SkillProgress> cachedSkillProgress = Collections.emptyList();
    private volatile GatheringMethod method;
    private volatile GatheringMethod preparedMethod;
    private volatile WorldPoint location;
    private volatile String status = "Starting";
    private volatile EscapeState escape = EscapeState.SAFE;
    private volatile int gpHour, xpHour, realGpHour, failures, hops, gathered;
    private volatile boolean halted;

    private String gatheringSite;
    private int siteUnits;
    private long siteStart;
    private long gatheredValue;

    private long lastEval, start, noNodeSince, lastHop, lastGatherClick;
    private long lastFishingActionDiagnosticAt;
    private int miningStartXp, woodcuttingStartXp, fishingStartXp, lastInventoryQuantity, lastUnitValue;

    public boolean run(KspF2pGatheringProfitConfig config)
    {
        this.config = config;
        gatheredValue = 0;
        gatheringSite = null;
        method = null;
        preparedMethod = null;
        location = null;
        status = "Starting";
        escape = EscapeState.SAFE;
        gpHour = xpHour = realGpHour = failures = hops = gathered = 0;
        halted = false;
        lastEval = noNodeSince = lastHop = lastGatherClick = lastFishingActionDiagnosticAt = 0L;
        start = System.currentTimeMillis();
        activityMillis.clear();
        activitySampleAt = 0L;
        previousActivity = null;
        observedActivity = "Starting";
        observedActivityMillis = observedSessionMillis = 0L;
        miningStartXp = skillXp(Skill.MINING);
        woodcuttingStartXp = skillXp(Skill.WOODCUTTING);
        fishingStartXp = skillXp(Skill.FISHING);
        attackStartXp = skillXp(Skill.ATTACK);
        strengthStartXp = skillXp(Skill.STRENGTH);
        defenceStartXp = skillXp(Skill.DEFENCE);
        rangedStartXp = skillXp(Skill.RANGED);
        magicStartXp = skillXp(Skill.MAGIC);
        hitpointsStartXp = skillXp(Skill.HITPOINTS);
        prayerStartXp = skillXp(Skill.PRAYER);
        KspF2pProfitBank.reset();
        geController.configurePrices(config);
        geController.start();
        combatController.start(config, geController);
        processingController.start(geController);
        gatherDepositPending.clear();
        gatherDepositNames.clear();
        effectiveMode = config.skillMode() == KspF2pGatheringProfitConfig.SkillMode.AUTO ? null : config.skillMode();
        lastAutoDecisionAt = bankAuditStartedAt = 0L;
        initialBankAuditComplete = false;
        cookingStartXp = skillXp(Skill.COOKING);
        craftingStartXp = skillXp(Skill.CRAFTING);
        smithingStartXp = skillXp(Skill.SMITHING);
        lastCombatXpSampleAt = 0L;
        coinsSampleAt = sampledCoins = 0L;
        goals = null;
        skillProgressSampleAt = 0L;
        skillProgressMode = null;
        cachedSkillProgress = Collections.emptyList();
        cachedCombatXpGained = 0;
        lastInventoryQuantity = 0;
        lastUnitValue = 0;
        mainScheduledFuture = scheduledExecutorService.scheduleWithFixedDelay(this::loop, 0, 600, TimeUnit.MILLISECONDS);
        return true;
    }

    private void loop()
    {
        try
        {
            if (!super.run() || !Microbot.isLoggedIn() || halted)
            {
                activitySampleAt = 0L;
                previousActivity = null;
                return;
            }
            geController.history.configure(config.saveGeHistory());
            sampleActivity();
            long sampleTime = System.currentTimeMillis();
            if (sampleTime - coinsSampleAt >= 1_000L)
            {
                sampledCoins = geController.availableCoins();
                coinsSampleAt = sampleTime;
                goals = Microbot.getClientThread().runOnClientThreadOptional(() ->
                        SkillGoals.progress(config, Microbot.getClient()::getSkillExperience)).orElse(null);
            }
            if (config.stopIfMembersWorld() && Rs2Player.isInMemberWorld())
            {
                halt("F2P world required");
                return;
            }

            // Sell only gathered items that were actually deposited, including
            // mixed catches (shrimps/anchovies, trout/salmon, tuna/swordfish).
            for (Map.Entry<Integer, Integer> entry :
                    new HashMap<>(gatherDepositPending).entrySet())
            {
                int id = entry.getKey();
                int remaining = Rs2Inventory.itemQuantity(id);
                if (remaining < entry.getValue())
                {
                    int deposited = entry.getValue() - remaining;
                    if (config.geAutoTrade() && config.geAutoSell())
                        geController.recordSale(id, gatherDepositNames.get(id), deposited);
                    gatherDepositPending.remove(id);
                    gatherDepositNames.remove(id);
                }
            }
            combatController.flushConfirmedDeposits();
            refreshQueuedSales();
            processingController.pollHistory(config);
            // GE owns the scheduler while placing/monitoring/collecting an
            // offer, preventing competing bank and production clicks.
            boolean processingAction = isProcessingMode() && processingController.awaitingAction();
            if (geController.tick(config, isProcessingMode() ? processingController.method() : null, processingAction)) return;
            if (processingAction)
            {
                processingController.tick(config);
                return;
            }

            KspF2pGatheringProfitConfig.SkillMode selected = config.skillMode();
            if (selected == KspF2pGatheringProfitConfig.SkillMode.AUTO)
            {
                SkillGoals.Progress progress = goals;
                if (config.autoScope() == KspF2pGatheringProfitConfig.AutoScope.SKILL_GOALS_ONLY
                        && effectiveMode == null && !processingController.awaitingDeposit() && progress != null
                        && (progress.finished() || progress.configured == 0))
                {
                    status = progress.finished() ? "All skill goals reached" : "Set a skill goal";
                    return;
                }
                // Pick from current inventory before scheduling any initial
                // bank audit. If a valid selected method can already run,
                // opening a bank adds no value and can interrupt gathering.
                if (!initialBankAuditComplete && effectiveMode == null
                        && !Rs2Bank.isOpen() && Rs2Bank.getBankLiveEpoch() <= 0
                        && !Rs2Player.isMoving()
                        && Rs2Walker.getCurrentTarget() == null)
                {
                    evaluateAutoProfit();
                    if (methodCanStartFromInventory())
                    {
                        initialBankAuditComplete = true;
                        LOG.info("KSP F2P AUTO bank audit deferred | method={} inventory inputs sufficient",
                                getMethodName());
                    }
                }
                if (!auditProcessingBank()) return;
                if (Rs2Bank.isOpen() && SkillGoals.includeProcessing(config)
                        && processingController.method() == null
                        && processingController.selectBest(config, null) == null
                        && processingController.needsFunding()
                        && geController.recoverCapital(null, config)) return;
                long now = System.currentTimeMillis();
                long decisionInterval = Math.max(1, config.reevaluateMinutes()) * 60_000L;
                if (effectiveMode == null || now - lastAutoDecisionAt >= decisionInterval
                        || isProcessingSkill(effectiveMode) && processingController.method() == null)
                {
                    if ((!isProcessingSkill(effectiveMode) || !processingController.awaitingDeposit())
                            && !Rs2Player.isInCombat() && !Rs2Player.isInteracting()
                            && !Rs2Player.isAnimating() && !Rs2Player.isMoving()
                            && Rs2Walker.getCurrentTarget() == null)
                        evaluateAutoProfit();
                }
                selected = effectiveMode;
                if (selected == null)
                {
                    status = config.autoScope() == KspF2pGatheringProfitConfig.AutoScope.SKILL_GOALS_ONLY
                            ? "No eligible unfinished skill goal" : "No unlocked, stocked profitable method; retrying";
                    return;
                }
            }
            else effectiveMode = selected;

            if (isProcessingSkill(selected) || selected == KspF2pGatheringProfitConfig.SkillMode.COMBAT)
                gatheringSite = null;
            if (selected == KspF2pGatheringProfitConfig.SkillMode.COMBAT)
            {
                combatController.tick();
                return;
            }
            if (isProcessingSkill(selected))
            {
                if (!auditProcessingBank()) return;
                processingController.tick(config);
                return;
            }

            trackYield();
            if (method != null && method.wilderness() && wildernessSafety()) return;
            if (method != null && SkillGoals.reached(config, method.skill, Rs2Player.getRealSkillLevel(method.skill)))
            {
                if (config.skillMode() == KspF2pGatheringProfitConfig.SkillMode.AUTO)
                {
                    effectiveMode = null;
                    method = null;
                }
                status = "Skill goal reached";
                return;
            }
            if (method == null || (config.skillMode() != KspF2pGatheringProfitConfig.SkillMode.AUTO
                    && System.currentTimeMillis() - lastEval >= config.reevaluateMinutes() * 60_000L)) evaluate();
            if (method == null)
            {
                halt("No unlocked method for selected skill/target (Mining "
                        + Rs2Player.getRealSkillLevel(Skill.MINING)
                        + ", Woodcutting " + Rs2Player.getRealSkillLevel(Skill.WOODCUTTING)
                        + ", Fishing " + Rs2Player.getRealSkillLevel(Skill.FISHING) + ")");
                return;
            }

            if (!ensureMethodLoadout()) return;

            if (method.karamjaFishing())
            {
                handleKaramjaFishing();
                return;
            }

            if (Rs2Inventory.isFull())
            {
                if (config.bankWhenFull() || config.geAutoTrade() && config.geAutoSell()) bank();
                else Rs2Inventory.dropAll(item -> item != null && isMethodProduct(item.getName()));
                return;
            }

            WorldPoint player = Rs2Player.getWorldLocation();
            if (location == null) location = chooseLocation(method, player);
            if (player == null || player.distanceTo(location) > 18)
            {
                status = "Walking: " + method.name();
                Rs2Walker.walkTo(location, 4);
                return;
            }

            gather();
        }
        catch (Exception ex)
        {
            recover(ex.getClass().getSimpleName());
            Microbot.log("KSP F2P Gathering Profit: " + ex.getMessage());
        }
    }

    private static boolean isProcessingSkill(KspF2pGatheringProfitConfig.SkillMode mode)
    {
        return mode == KspF2pGatheringProfitConfig.SkillMode.COOKING
                || mode == KspF2pGatheringProfitConfig.SkillMode.CRAFTING
                || mode == KspF2pGatheringProfitConfig.SkillMode.SMITHING;
    }

    /**
     * A single initial bank audit is necessary before stock-based processing
     * prices can compete with gathering and combat. An inaccessible bank never
     * blocks the other modes forever.
     */
    private boolean methodCanStartFromInventory()
    {
        if (isProcessingSkill(effectiveMode))
            return processingController.hasInventoryInputs(processingController.method());
        if (effectiveMode == KspF2pGatheringProfitConfig.SkillMode.MINING
                || effectiveMode == KspF2pGatheringProfitConfig.SkillMode.WOODCUTTING
                || effectiveMode == KspF2pGatheringProfitConfig.SkillMode.FISHING)
            return method != null && loadoutReady();
        return false;
    }

    private boolean auditProcessingBank()
    {
        boolean processingEnabled = SkillGoals.includeProcessing(config)
                || isProcessingSkill(config.skillMode());
        if (!processingEnabled || initialBankAuditComplete) return true;
        // A selected processing recipe can start directly with inventory
        // inputs. Manual processing modes also get this fast path.
        if (isProcessingSkill(config.skillMode())
                && processingController.method() == null)
        {
            ProcessingProfitMethod ready = processingController.selectBest(
                    config, KspF2pProcessingController.skillForMode(config.skillMode()));
            if (processingController.hasInventoryInputs(ready))
                processingController.choose(ready);
        }
        if (methodCanStartFromInventory())
        {
            initialBankAuditComplete = true;
            return true;
        }
        if (Rs2Bank.isOpen() && Rs2Bank.getBankLiveEpoch() > 0)
        {
            initialBankAuditComplete = true;
            // Keep the bank open until the profit decision completes. The
            // selected controller owns the next close/withdraw action.
            return true;
        }
        if (Rs2Bank.getBankLiveEpoch() > 0)
        {
            initialBankAuditComplete = true;
            return true;
        }
        long now = System.currentTimeMillis();
        if (bankAuditStartedAt == 0L) bankAuditStartedAt = now;
        if (now - bankAuditStartedAt > 45_000L)
        {
            initialBankAuditComplete = true;
            status = "Bank audit timed out; using available methods";
            return true;
        }
        // A bank walk is asynchronous. Do not issue another bank request
        // while walking or while the previous attempt is in flight.
        status = "Auditing bank inputs for profitable processing";
        if (!Rs2Player.isMoving() && Rs2Walker.getCurrentTarget() == null)
            KspF2pProfitBank.open();
        return false;
    }

    /**
     * Cross-skill profit planner. Prices, stock and level requirements must
     * support a candidate; guide estimates and XP heuristics are not net
     * realized income. It only switches while safe to do so.
     */
    private void evaluateAutoProfit()
    {
        evaluate();
        KspF2pGatheringProfitConfig.SkillMode winner = method == null ? null : toMode(method.skill);
        double best = method == null ? Double.NEGATIVE_INFINITY : score(gpHour, xpHour);
        String chosen = method == null ? "none" : method.name();
        int comparableGp = method == null ? 0 : gpHour;

        boolean priority = method != null && SkillGoals.preferred(config, method.skill);
        if (config.autoScope() == KspF2pGatheringProfitConfig.AutoScope.CONFIGURED && config.autoIncludeCombat())
        {
            CombatProfitMethod combat = combatController.previewAutoCandidate();
            if (combat != null)
            {
                int combatGp = combatController.projectedProfitPerHour(combat);
                double rating = score(combatGp, combatController.estimatedXpPerHour(combat));
                if (!priority && rating > best)
                {
                    best = rating;
                    comparableGp = combatGp;
                    winner = KspF2pGatheringProfitConfig.SkillMode.COMBAT;
                    chosen = combat.name();
                }
            }
        }

        ProcessingProfitMethod processing = SkillGoals.includeProcessing(config)
                ? processingController.selectBest(config, null) : null;
        if (processing != null)
        {
            int processingGp = processingController.projectedProfitPerHour(processing);
            int estimatedXp = processingController.projectedXpPerHour(processing);
            double rating = processingController.selectionScore(config, processing, processingGp, estimatedXp);
            if (SkillGoals.better(SkillGoals.preferred(config, processing.skill), rating, priority, best))
            {
                best = rating;
                comparableGp = processingGp;
                winner = toMode(processing.skill);
                chosen = processing.name();
            }
        }

        if (winner != null && isProcessingSkill(winner))
            processingController.choose(processing);
        else if (Rs2Bank.isOpen())
        {
            // Only close after the winning method has been determined.
            Rs2Bank.closeBank();
        }
        if (winner != effectiveMode)
        {
            LOG.info("KSP F2P AUTO method selected | skill={} method={} projectedGpHour={} objective={}",
                    winner, chosen, comparableGp, config.objective());
        }
        effectiveMode = winner;
        status = winner == null ? "No profitable method" : "AUTO: " + chosen;
        lastAutoDecisionAt = System.currentTimeMillis();
    }

    private static KspF2pGatheringProfitConfig.SkillMode toMode(Skill skill)
    {
        switch (skill)
        {
            case MINING: return KspF2pGatheringProfitConfig.SkillMode.MINING;
            case WOODCUTTING: return KspF2pGatheringProfitConfig.SkillMode.WOODCUTTING;
            case FISHING: return KspF2pGatheringProfitConfig.SkillMode.FISHING;
            case COOKING: return KspF2pGatheringProfitConfig.SkillMode.COOKING;
            case CRAFTING: return KspF2pGatheringProfitConfig.SkillMode.CRAFTING;
            case SMITHING: return KspF2pGatheringProfitConfig.SkillMode.SMITHING;
            default: throw new IllegalArgumentException("Unsupported profit skill " + skill);
        }
    }

    private void evaluate()
    {
        GatheringMethod best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        boolean priority = false;
        WorldPoint from = Rs2Player.getWorldLocation();

        for (GatheringMethod candidate : GatheringMethod.values())
        {
            int current = Rs2Player.getRealSkillLevel(candidate.skill);
            int level = config.progressive() ? current : startingLevel(candidate.skill);

            if (!SkillGoals.allows(config, candidate.skill) || !allowed(candidate)
                    || SkillGoals.reached(config, candidate.skill, current)
                    || (candidate.wilderness() && config.avoidWilderness())
                    || level < candidate.level)
            {
                continue;
            }

            double factor = gatheringFactor(candidate, chooseLocation(candidate, from));
            int gp = (int) Math.round(estimate(candidate) * factor);
            double candidateScore = score(gp, (int) Math.round(candidate.xpHour * factor));
            boolean preferred = SkillGoals.preferred(config, candidate.skill);
            if (SkillGoals.better(preferred, candidateScore, priority, bestScore))
            {
                priority = preferred;
                best = candidate;
                bestScore = candidateScore;
            }
        }

        boolean changed = best != method;
        method = best;
        if (changed) preparedMethod = null;

        if (best != null)
        {
            location = chooseLocation(best, from);
            double factor = gatheringFactor(best, location);
            gpHour = (int) Math.round(estimate(best) * factor);
            xpHour = (int) Math.round(best.xpHour * factor);
            lastUnitValue = unitValue(best);
            lastInventoryQuantity = productQuantity(best);
            failures = 0;
            status = (changed && config.progressive() ? "Progressed/selected: " : "Selected: ") + best.name();
        }

        lastEval = System.currentTimeMillis();
    }

    private WorldPoint chooseLocation(GatheringMethod candidate, WorldPoint from)
    {
        if (!config.autoLocation()) return candidate.locations[0];
        return config.adaptivePace()
                ? geController.history.performance().choose(candidate, from, System.currentTimeMillis())
                : candidate.closest(from);
    }

    private double gatheringFactor(GatheringMethod candidate, WorldPoint point)
    {
        return config.adaptivePace() ? geController.history.performance().factor(
                PerformanceHistory.site(candidate, point), candidate.unitsHour, System.currentTimeMillis()) : 1;
    }

    int startingXp(Skill skill)
    {
        switch (skill)
        {
            case MINING: return miningStartXp;
            case WOODCUTTING: return woodcuttingStartXp;
            case FISHING: return fishingStartXp;
            case COOKING: return cookingStartXp;
            case CRAFTING: return craftingStartXp;
            case SMITHING: return smithingStartXp;
            default: return -1;
        }
    }

    long sessionMillis() { return Math.max(0L, System.currentTimeMillis() - start); }

    private int startingLevel(Skill skill)
    {
        int xp = startingXp(skill);
        return xp < 0 ? Rs2Player.getRealSkillLevel(skill) : Experience.getLevelForXp(xp);
    }

    private boolean allowed(GatheringMethod candidate)
    {
        if (config.skillMode() == KspF2pGatheringProfitConfig.SkillMode.MINING && candidate.skill != Skill.MINING) return false;
        if (config.skillMode() == KspF2pGatheringProfitConfig.SkillMode.WOODCUTTING && candidate.skill != Skill.WOODCUTTING) return false;
        if (config.skillMode() == KspF2pGatheringProfitConfig.SkillMode.FISHING && candidate.skill != Skill.FISHING) return false;

        if (candidate.skill == Skill.MINING && config.miningTarget() != KspF2pGatheringProfitConfig.MiningTarget.AUTO)
            return candidate.name().equals(config.miningTarget().name());
        if (candidate.skill == Skill.WOODCUTTING && config.woodcuttingTarget() != KspF2pGatheringProfitConfig.WoodcuttingTarget.AUTO)
            return candidate.name().equals(config.woodcuttingTarget().name());
        if (candidate.skill == Skill.FISHING && config.fishingTarget() != KspF2pGatheringProfitConfig.FishingTarget.AUTO)
            return candidate.name().equals(config.fishingTarget().name());

        return true;
    }

    private double score(int gp, int xp)
    {
        return TrainingObjectiveScore.score(config.objective(), gp, xp, config.gpWeight(), config.xpWeight());
    }

    private int unitValue(GatheringMethod candidate)
    {
        int sell = geController.conservativeValue(candidate.productId);
        return sell - sell / 50;
    }

    private int estimate(GatheringMethod candidate)
    {
        return (int) Math.min(Integer.MAX_VALUE, (long) unitValue(candidate) * candidate.unitsHour);
    }

    private void refreshQueuedSales()
    {
        Map<Integer, Integer> carried = new HashMap<>();
        if (effectiveMode == KspF2pGatheringProfitConfig.SkillMode.MINING
                || effectiveMode == KspF2pGatheringProfitConfig.SkillMode.WOODCUTTING
                || effectiveMode == KspF2pGatheringProfitConfig.SkillMode.FISHING)
        {
            for (Rs2ItemModel item : Rs2Inventory.all())
                if (item != null && isMethodProduct(item.getName()))
                    carried.put(item.getId(), Rs2Inventory.itemQuantity(item.getId()));
        }
        processingController.appendCarriedSales(carried);
        combatController.appendCarriedSales(carried);
        geController.updateQueuedSaleValue(carried, config);
    }

    private void trackYield()
    {
        if (method == null) return;

        int quantity = productQuantity(method);
        int gained = Math.max(0, quantity - lastInventoryQuantity);
        gathered += gained;
        gatheredValue += (long) gained * lastUnitValue;
        if (location != null)
        {
            String site = PerformanceHistory.site(method, location);
            if (!site.equals(gatheringSite))
            {
                gatheringSite = site;
                siteStart = observedSessionMillis;
                siteUnits = 0;
            }
            siteUnits += gained;
            long duration = observedSessionMillis - siteStart;
            if (duration >= 60_000L && siteUnits > 0)
            {
                geController.history.pace(site, siteUnits, duration, System.currentTimeMillis());
                siteStart = observedSessionMillis;
                siteUnits = 0;
            }
        }
        lastInventoryQuantity = quantity;

        long elapsed = Math.max(1L, System.currentTimeMillis() - start);
        realGpHour = (int) Math.min(Integer.MAX_VALUE, gatheredValue * 3_600_000.0 / elapsed);
    }

    private int productQuantity(GatheringMethod candidate)
    {
        if (candidate == GatheringMethod.SHRIMPS_ANCHOVIES)
            return Rs2Inventory.count("Raw shrimps") + Rs2Inventory.count("Raw anchovies");
        if (candidate == GatheringMethod.TROUT_SALMON)
            return Rs2Inventory.count("Raw trout") + Rs2Inventory.count("Raw salmon");
        if (candidate == GatheringMethod.TUNA_SWORDFISH)
            return Rs2Inventory.count("Raw tuna") + Rs2Inventory.count("Raw swordfish");
        return Rs2Inventory.itemQuantity(candidate.productName);
    }

    private boolean isMethodProduct(String name)
    {
        if (name == null || method == null) return false;
        if (method == GatheringMethod.SHRIMPS_ANCHOVIES)
            return name.equalsIgnoreCase("Raw shrimps") || name.equalsIgnoreCase("Raw anchovies");
        if (method == GatheringMethod.TROUT_SALMON)
            return name.equalsIgnoreCase("Raw trout") || name.equalsIgnoreCase("Raw salmon");
        if (method == GatheringMethod.TUNA_SWORDFISH)
            return name.equalsIgnoreCase("Raw tuna") || name.equalsIgnoreCase("Raw swordfish");
        return method.productName.equalsIgnoreCase(name);
    }

    private boolean ensureMethodLoadout()
    {
        // AUTO may choose a new method while its required tool is already in
        // inventory. Do not visit a bank just because preparedMethod differs.
        if (loadoutReady())
        {
            preparedMethod = method;
            failures = 0;
            return true;
        }

        if (method.karamjaFishing() && isKaramja())
        {
            if (loadoutReady())
            {
                preparedMethod = method;
                return true;
            }

            if (coinCount() < KARAMJA_MIN_RETURN_COINS)
            {
                halt("Missing inputs on Karamja and no return fare");
                return false;
            }

            status = "Returning to bank for inputs";
            returnToPortSarim();
            return false;
        }

        return prepareMethodLoadoutAtBank();
    }

    private boolean loadoutReady()
    {
        if (method == null) return false;

        if (method.skill == Skill.MINING)
            return hasUsableTool(MINING_TOOLS, Rs2Player.getRealSkillLevel(Skill.MINING));

        if (method.skill == Skill.WOODCUTTING)
            return hasUsableTool(WOODCUTTING_TOOLS, Rs2Player.getRealSkillLevel(Skill.WOODCUTTING));

        if (method.tool != null && !hasTool(method.tool)) return false;
        if (method == GatheringMethod.TROUT_SALMON && Rs2Inventory.itemQuantity("Feather") <= 0) return false;

        if (method.karamjaFishing())
        {
            int minimum = isKaramja() ? KARAMJA_MIN_RETURN_COINS : KARAMJA_MIN_DEPARTURE_COINS;
            return coinCount() >= minimum;
        }

        return true;
    }

    private boolean prepareMethodLoadoutAtBank()
    {
        status = "Banking for " + method.name() + " inputs";
        if (!KspF2pProfitBank.open())
        {
            // Moving to a bank, opening its booth and waiting for the bank UI
            // are asynchronous normal states. They are NOT failed attempts.
            // In v0.0.15 this called recover() each scheduler tick, exhausting
            // the failure limit before the character could reach Draynor bank.
            status = "Travelling to nearest F2P bank for " + method.name() + " tool";
            return false;
        }

        depositUnneededAtOpenBank();

        if (!ensureRequiredToolAtOpenBank())
        {
            // GE buying takes over the next scheduler tick. Leave the bank
            // open while the purchase is queued or a quote is unavailable;
            // closing here made the next tick reopen it immediately.
            return false;
        }

        // A better tool may just have been withdrawn. Run the keep-filter again so
        // lower-tier duplicate tools are banked while the best usable one is kept.
        depositUnneededAtOpenBank();

        if (!ensureConsumablesAtOpenBank())
        {
            // The input-purchase controller owns the next bank/GE action.
            // Never close/reopen the bank on each missing-input check.
            return false;
        }

        Rs2Bank.closeBank();

        if (!loadoutReady())
        {
            halt("Could not prepare " + missingInputDescription());
            return false;
        }

        preparedMethod = method;
        failures = 0;
        status = "Inputs ready: " + method.name();
        return true;
    }

    private boolean ensureRequiredToolAtOpenBank()
    {
        if (method.skill == Skill.MINING)
            return ensureBestUsableToolAtOpenBank(MINING_TOOLS, Rs2Player.getRealSkillLevel(Skill.MINING));

        if (method.skill == Skill.WOODCUTTING)
            return ensureBestUsableToolAtOpenBank(WOODCUTTING_TOOLS, Rs2Player.getRealSkillLevel(Skill.WOODCUTTING));

        if (method.tool == null || hasTool(method.tool)) return true;

        if (!Rs2Bank.hasItem(method.tool))
        {
            if (requestMissingGatheringInput(method.tool, 1)) return false;
            halt("Missing " + method.tool);
            return false;
        }

        status = "Withdrawing " + method.tool;
        boolean started = Rs2Bank.withdrawX(method.tool, 1, true);
        return started && sleepUntil(() -> Rs2Inventory.hasItem(method.tool), 2_500);
    }

    private boolean ensureBestUsableToolAtOpenBank(ToolTier[] tools, int skillLevel)
    {
        for (ToolTier tool : tools)
        {
            if (skillLevel < tool.level) continue;

            if (hasTool(tool.name))
            {
                status = "Using " + tool.name;
                return true;
            }

            if (!Rs2Bank.hasItem(tool.name)) continue;

            status = "Withdrawing " + tool.name;
            boolean started = Rs2Bank.withdrawX(tool.name, 1, true);
            if (started && sleepUntil(() -> Rs2Inventory.hasItem(tool.name), 2_500)) return true;
        }

        // No banked usable tool: buy an affordable starter tool rather
        // than permanently stopping or trying to buy an expensive upgrade.
        String starter = tools == MINING_TOOLS ? "Bronze pickaxe" : "Bronze axe";
        if (requestMissingGatheringInput(starter, 1)) return false;
        halt("No suitable " + (tools == MINING_TOOLS ? "pickaxe" : "axe") + " available");
        return false;
    }

    private boolean ensureConsumablesAtOpenBank()
    {
        if (method == GatheringMethod.TROUT_SALMON)
        {
            int feathers = Rs2Inventory.itemQuantity("Feather");
            if (feathers < FEATHER_RESTOCK_THRESHOLD && Rs2Bank.hasItem("Feather"))
            {
                status = "Withdrawing feathers";
                int before = feathers;
                Rs2Bank.withdrawAll("Feather");
                sleepUntil(() -> Rs2Inventory.itemQuantity("Feather") > before, 2_500);
            }

            if (Rs2Inventory.itemQuantity("Feather") <= 0)
            {
                // A minimum batch of 1 suffices to restart. Respect the
                // configured GE batch count and per-purchase spending cap.
                if (requestMissingGatheringInput("Feather",
                        Math.max(1, Math.min(FEATHER_RESTOCK_THRESHOLD, config.geBatchUnits()))))
                    return false;
                halt("Missing Feather");
                return false;
            }
        }

        if (method.karamjaFishing())
        {
            int coins = coinCount();
            if (coins < KARAMJA_COIN_TARGET && Rs2Bank.hasItem(COINS))
            {
                status = "Withdrawing Karamja ferry coins";
                int request = Math.max(1, KARAMJA_COIN_TARGET - coins);
                Rs2Bank.withdrawX(COINS, request, true);
                sleepUntil(() -> coinCount() > coins, 2_500);
            }

            if (coinCount() < KARAMJA_MIN_DEPARTURE_COINS)
            {
                halt("Need at least 60 coins for Karamja ferry");
                return false;
            }
        }

        return true;
    }

    private boolean requestMissingGatheringInput(String name, int amount)
    {
        if (geController.ensureGatheringInput(name, amount, config))
        {
            // Leave all GE transactions to its own single-offer controller
            // on the next loop. Do not mark an unfilled purchase as ready.
            status = geController.status();
            return true;
        }
        return false;
    }

    private void depositUnneededAtOpenBank()
    {
        Set<Integer> keep = new HashSet<>();
        boolean hasUnneededItems = false;
        for (Rs2ItemModel item : Rs2Inventory.all())
        {
            if (item == null || item.getQuantity() <= 0) continue;
            String name = item.getName();
            if (name != null && shouldKeepForMethod(name))
                keep.add(item.getId());
            else
                hasUnneededItems = true;
        }

        // Reopening the loadout step while waiting for a blocked GE buy
        // must not click Deposit Inventory (or wait 1.2s) every 600ms.
        if (!hasUnneededItems) return;

        if (keep.isEmpty()) Rs2Bank.depositAll();
        else Rs2Bank.depositAllExcept(keep.toArray(new Integer[0]));
        Rs2Inventory.waitForInventoryChanges(1_200);
    }

    private boolean shouldKeepForMethod(String itemName)
    {
        if (method == null || itemName == null) return false;
        String name = itemName.toLowerCase(Locale.ROOT);

        if (method.skill == Skill.MINING)
        {
            String bestHeld = bestHeldToolName(MINING_TOOLS, Rs2Player.getRealSkillLevel(Skill.MINING));
            return bestHeld != null && name.equals(bestHeld.toLowerCase(Locale.ROOT));
        }

        if (method.skill == Skill.WOODCUTTING)
        {
            String bestHeld = bestHeldToolName(WOODCUTTING_TOOLS, Rs2Player.getRealSkillLevel(Skill.WOODCUTTING));
            return bestHeld != null && name.equals(bestHeld.toLowerCase(Locale.ROOT));
        }

        if (method.tool != null && name.equals(method.tool.toLowerCase(Locale.ROOT))) return true;
        if (method == GatheringMethod.TROUT_SALMON && name.equals("feather")) return true;
        return method.karamjaFishing() && name.equals("coins");
    }

    private String bestHeldToolName(ToolTier[] tools, int skillLevel)
    {
        for (ToolTier tool : tools)
            if (skillLevel >= tool.level && hasTool(tool.name)) return tool.name;
        return null;
    }

    private boolean hasUsableTool(ToolTier[] tools, int skillLevel) { return bestHeldToolName(tools, skillLevel) != null; }

    private boolean hasTool(String name) { return Rs2Inventory.hasItem(name) || Rs2Equipment.isWearing(name); }

    private String missingInputDescription()
    {
        if (method == null) return "inputs";
        if (method.skill == Skill.MINING) return "pickaxe";
        if (method.skill == Skill.WOODCUTTING) return "axe";
        if (method.tool != null && !hasTool(method.tool)) return method.tool;
        if (method == GatheringMethod.TROUT_SALMON && Rs2Inventory.itemQuantity("Feather") <= 0) return "Feather";
        if (method.karamjaFishing() && coinCount() < KARAMJA_MIN_DEPARTURE_COINS) return "Karamja ferry coins";
        return "inputs";
    }

    private void gather()
    {
        if (Rs2Player.isMoving() || Rs2Player.isAnimating() || Rs2Player.isInteracting()) return;
        if (System.currentTimeMillis() - lastGatherClick < 1_200L) return;

        status = "Gathering: " + method.name();
        boolean clicked;

        if (method.skill == Skill.FISHING)
        {
            // Different fishing spots share the name "Fishing spot" but
            // expose different menu options. Query the actual RuneLite NPC
            // definition before choosing a spot; Microbot's click(action)
            // requires an EXACT action match, not a shortened alias.
            final String requiredAction = method.action;
            Rs2NpcModel spot = Microbot.getRs2NpcCache().query()
                    .withName(method.nodeName)
                    .where(npc -> {
                        NPCComposition definition = Microbot.getClient().getNpcDefinition(npc.getId());
                        if (definition == null || definition.getActions() == null) return false;
                        for (String action : definition.getActions())
                            if (requiredAction.equalsIgnoreCase(action)) return true;
                        return false;
                    })
                    .nearestOnClientThread(20);
            if (spot == null)
            {
                status = "No fishing spot exposing " + requiredAction + " in range";
                long now = System.currentTimeMillis();
                if (now - lastFishingActionDiagnosticAt >= 15_000L)
                {
                    LOG.warn("KSP F2P fishing action unavailable | method={} requiredAction={} player={} (NPC definitions checked)",
                            method.name(), requiredAction, Rs2Player.getWorldLocation());
                    lastFishingActionDiagnosticAt = now;
                }
                // Do not feed mismatched actions to the NPC click API
                // every scheduler tick or hop due to the wrong spot type.
                lastGatherClick = now;
                return;
            }
            clicked = spot.click(requiredAction);
        }
        else
        {
            // Low-level copper and tin rocks are both named "Rocks".
            // Identify them by the exact OSRS rock object IDs rather than
            // clicking a nearby iron rock or the wrong ore.
            Rs2TileObjectModel node = (method == GatheringMethod.COPPER || method == GatheringMethod.TIN)
                    ? Microbot.getRs2TileObjectCache().query()
                        .where(rock -> (method == GatheringMethod.COPPER
                                ? COPPER_ROCK_IDS : TIN_ROCK_IDS).contains(rock.getId()))
                        .nearestOnClientThread(20)
                    : Microbot.getRs2TileObjectCache().query()
                        .withName(method.nodeName)
                        .nearestOnClientThread(20);
            clicked = node != null && node.click(method.action);
        }

        if (!clicked)
        {
            handleMissingNode();
            return;
        }

        lastGatherClick = System.currentTimeMillis();
        noNodeSince = 0L;
        failures = 0;
        Rs2Player.waitForXpDrop(method.skill, 12_000, true);
    }

    private void handleMissingNode()
    {
        if (noNodeSince == 0L) noNodeSince = System.currentTimeMillis();

        long waited = (System.currentTimeMillis() - noNodeSince) / 1_000L;
        int grace = method.skill == Skill.MINING ? config.respawnGraceSeconds() : config.competitionSeconds();
        int nearby = nearbyPlayers(config.playerCompetitionRadius());

        status = "Waiting respawn " + waited + "s; players=" + nearby;

        if (config.worldHop() && waited >= grace && nearby > 0) hop("Competition");
        else if (config.worldHop() && waited >= Math.max(grace, config.competitionSeconds()) * 2L) hop("Depleted");
    }

    private int nearbyPlayers(int radius)
    {
        return Microbot.getClientThread().runOnClientThreadOptional(() -> {
            if (Microbot.getClient() == null
                    || Microbot.getClient().getLocalPlayer() == null
                    || Microbot.getClient().getTopLevelWorldView() == null)
            {
                return 0;
            }

            Player localPlayer = Microbot.getClient().getLocalPlayer();
            WorldPoint local = localPlayer.getWorldLocation();
            if (local == null) return 0;

            return (int) Microbot.getClient().getTopLevelWorldView().players().stream()
                    .filter(Objects::nonNull)
                    .filter(player -> player != localPlayer && player.getWorldLocation() != null)
                    .filter(player -> player.getWorldLocation().getPlane() == local.getPlane())
                    .filter(player -> player.getWorldLocation().distanceTo(local) <= radius)
                    .count();
        }).orElse(0);
    }

    private boolean wildernessSafety()
    {
        int hp = Rs2Player.getBoostedSkillLevel(Skill.HITPOINTS);
        int max = Rs2Player.getRealSkillLevel(Skill.HITPOINTS);
        int percent = max <= 0 ? 100 : hp * 100 / max;
        int threats = nearbyPlayers(config.wildernessThreatRadius());

        if (threats <= 0 && percent > config.wildernessEscapeHp())
        {
            if (escape != EscapeState.SAFE && System.currentTimeMillis() - lastHop > 8_000L)
                escape = EscapeState.SAFE;
            return false;
        }

        escape = EscapeState.THREAT;
        status = "Wilderness threat: " + threats + " player(s), HP " + percent + "%";

        WorldPoint player = Rs2Player.getWorldLocation();
        if (player != null && player.getY() > 3520)
        {
            escape = EscapeState.RETREATING;
            Rs2Walker.walkTo(new WorldPoint(player.getX(), 3520, player.getPlane()), 4);
            return true;
        }

        escape = EscapeState.HOPPING;
        hop("Wilderness safety");
        return true;
    }

    private void hop(String reason)
    {
        if (!config.worldHop() || System.currentTimeMillis() - lastHop < 12_000L) return;

        int world = Login.getRandomWorld(false);
        if (world <= 0)
        {
            recover("No F2P world available");
            return;
        }

        status = "World hop: " + reason + " -> " + world;
        if (method != null && method.wilderness()) escape = EscapeState.HOPPING;

        if (!Microbot.hopToWorld(world))
        {
            recover("World hop failed");
            return;
        }

        hops++;
        lastHop = System.currentTimeMillis();
        noNodeSince = 0L;
        failures = 0;
        sleepUntil(() -> !Microbot.isHopping(), 10_000);

        if (method != null) location = chooseLocation(method, Rs2Player.getWorldLocation());
        escape = EscapeState.COOLDOWN;
    }

    private void bank()
    {
        status = "Banking gathered resources";
        if (!KspF2pProfitBank.open())
        {
            // Moving and opening the bank are asynchronous. Repeatedly
            // counting them as failures can terminate a healthy banking trip.
            return;
        }

        if (method != null)
        {
            for (Rs2ItemModel item : Rs2Inventory.all())
            {
                if (item != null && isMethodProduct(item.getName()) && item.getQuantity() > 0)
                {
                    gatherDepositPending.put(item.getId(), Rs2Inventory.itemQuantity(item.getId()));
                    gatherDepositNames.put(item.getId(), item.getName());
                }
            }
        }
        depositUnneededAtOpenBank();
        if (!ensureConsumablesAtOpenBank())
        {
            // Missing bait may have queued a GE BUY. The purchase controller
            // decides when the bank is closed; never flicker it here.
            return;
        }

        Rs2Bank.closeBank();
        lastInventoryQuantity = 0;
        failures = 0;
        status = "Banked; returning to " + method.name();
    }

    private void handleKaramjaFishing()
    {
        if (Rs2DepositBox.isOpen())
        {
            depositKaramjaFish();
            return;
        }

        if (Rs2Inventory.isFull())
        {
            if (!config.bankWhenFull())
            {
                Rs2Inventory.dropAll(item -> item != null && isKaramjaFish(item.getName()));
            }
            else if (isKaramja())
            {
                returnToPortSarim();
            }
            else
            {
                usePortSarimDepositBox();
            }
            return;
        }

        if (isKaramja())
        {
            WorldPoint player = Rs2Player.getWorldLocation();
            if (player == null || player.distanceTo(location) > 18)
            {
                status = "Walking: " + method.name();
                Rs2Walker.walkTo(location, 4);
            }
            else
            {
                gather();
            }
            return;
        }

        if (coinCount() < KARAMJA_MIN_DEPARTURE_COINS)
        {
            preparedMethod = null;
            prepareMethodLoadoutAtBank();
            return;
        }

        if (isPortSarim()) travelToMusaPoint();
        else
        {
            status = "Walking to Port Sarim";
            Rs2Walker.walkTo(PORT_SARIM_DOCK, 4);
        }
    }

    private void travelToMusaPoint()
    {
        if (coinCount() < KARAMJA_MIN_DEPARTURE_COINS)
        {
            preparedMethod = null;
            prepareMethodLoadoutAtBank();
            return;
        }

        Rs2NpcModel sailor = findNpc(KARAMJA_SAILORS);
        if (sailor == null)
        {
            status = "Walking to Karamja sailors";
            Rs2Walker.walkTo(PORT_SARIM_DOCK, 4);
            return;
        }

        status = "Travelling to Musa Point";
        if (clickAny(sailor, "Musa Point", "Travel", "Pay-fare", "Pay-Fare"))
            sleepUntil(this::isKaramja, 15_000);
    }

    private void returnToPortSarim()
    {
        if (coinCount() < KARAMJA_MIN_RETURN_COINS)
        {
            halt("Need 30 coins to return from Karamja");
            return;
        }

        WorldPoint player = Rs2Player.getWorldLocation();
        if (player == null || player.distanceTo(KARAMJA_DOCK) > 12)
        {
            status = "Walking to Customs officer";
            Rs2Walker.walkTo(KARAMJA_DOCK, 4);
            return;
        }

        Rs2NpcModel officer = findNpc("Customs officer");
        if (officer == null)
        {
            status = "Finding Customs officer";
            return;
        }

        status = "Travelling to Port Sarim";
        if (clickAny(officer, "Port Sarim", "Travel", "Pay-fare", "Pay-Fare"))
            sleepUntil(this::isPortSarim, 15_000);
    }

    private void usePortSarimDepositBox()
    {
        status = "Walking to Port Sarim deposit box";
        Rs2DepositBox.walkToAndUseDepositBox(DepositBoxLocation.PORT_SARIM);
    }

    private void depositKaramjaFish()
    {
        status = "Depositing fish";

        if (method == GatheringMethod.LOBSTER)
            Rs2DepositBox.depositAllExcept("Lobster pot", "Coins");
        else
            Rs2DepositBox.depositAllExcept("Harpoon", "Coins");

        sleepUntil(() -> karamjaFishCount() == 0, 3_000);
        Rs2DepositBox.closeDepositBox();
        lastInventoryQuantity = 0;
        failures = 0;
        status = "Returning to Musa Point";
    }

    private int karamjaFishCount()
    {
        return Rs2Inventory.count("Raw lobster")
                + Rs2Inventory.count("Raw tuna")
                + Rs2Inventory.count("Raw swordfish");
    }

    private boolean isKaramjaFish(String name)
    {
        return name != null && (name.equalsIgnoreCase("Raw lobster")
                || name.equalsIgnoreCase("Raw tuna")
                || name.equalsIgnoreCase("Raw swordfish"));
    }

    private Rs2NpcModel findNpc(String... names)
    {
        return Microbot.getRs2NpcCache().query()
                .where(npc -> npc.getName() != null
                        && Arrays.stream(names).anyMatch(name -> name.equalsIgnoreCase(npc.getName())))
                .nearestOnClientThread();
    }

    private boolean clickAny(Rs2NpcModel npc, String... actions)
    {
        for (String action : actions)
            if (npc.click(action)) return true;
        return false;
    }

    private int coinCount()
    {
        Rs2ItemModel coins = Rs2Inventory.get(COINS);
        return coins == null ? 0 : coins.getQuantity();
    }

    private boolean isKaramja()
    {
        WorldPoint point = Rs2Player.getWorldLocation();
        return point != null && point.getX() < 3000 && point.getY() >= 3100 && point.getY() < 3250;
    }

    private boolean isPortSarim()
    {
        WorldPoint point = Rs2Player.getWorldLocation();
        return point != null && point.getX() >= 3000 && point.getX() < 3075
                && point.getY() >= 3180 && point.getY() < 3260;
    }

    private int skillXp(Skill skill)
    {
        return Microbot.getClientThread().runOnClientThreadOptional(() ->
                Microbot.getClient() == null ? 0 : Microbot.getClient().getSkillExperience(skill)).orElse(0);
    }

    private void recover(String reason)
    {
        failures++;
        status = "Recovery " + failures + "/" + config.failureLimit() + ": " + reason;
        if (failures >= config.failureLimit()) halt(reason);
    }

    private void halt(String reason)
    {
        halted = true;
        status = "Stopped: " + reason;
    }

    /**
     * Immutable real-level progress snapshot. Combat level is not a single XP
     * skill, so combat displays the trained primary combat skill and HP.
     */
    public static final class SkillProgress
    {
        public final Skill skill;
        public final int level;
        public final int currentXp;
        public final int xpToNext;
        public final int xpIntoLevel;
        public final int levelXpSpan;
        public final int percentage;

        private SkillProgress(Skill skill, int level, int xp)
        {
            this.skill = skill;
            this.level = Math.max(1, Math.min(99, level));
            this.currentXp = Math.max(0, xp);
            if (this.level >= 99)
            {
                xpToNext = 0;
                xpIntoLevel = 1;
                levelXpSpan = 1;
                percentage = 100;
            }
            else
            {
                int levelStart = Experience.getXpForLevel(this.level);
                int nextLevel = Experience.getXpForLevel(this.level + 1);
                levelXpSpan = Math.max(1, nextLevel - levelStart);
                xpIntoLevel = Math.max(0, Math.min(levelXpSpan, currentXp - levelStart));
                xpToNext = Math.max(0, nextLevel - currentXp);
                percentage = (int) Math.min(100L, 100L * xpIntoLevel / levelXpSpan);
            }
        }
    }

    /**
     * One client-thread snapshot per second, reused by the overlay. Sampling
     * real levels/XP together avoids mixed level and XP values on level-up.
     */
    public synchronized List<SkillProgress> getSkillProgress()
    {
        KspF2pGatheringProfitConfig.SkillMode mode = effectiveMode;
        if (mode == null) return Collections.emptyList();
        long now = System.currentTimeMillis();
        if (mode == skillProgressMode && now - skillProgressSampleAt < 1_000L)
            return cachedSkillProgress;

        final Skill primary;
        final Skill secondary;
        if (mode == KspF2pGatheringProfitConfig.SkillMode.COMBAT)
        {
            // Use the combat skill with the largest recorded gain this
            // session. Otherwise choose the configured weapon style.
            Skill[] candidates = {Skill.ATTACK, Skill.STRENGTH, Skill.DEFENCE,
                    Skill.RANGED, Skill.MAGIC, Skill.PRAYER};
            int[] baseline = {attackStartXp, strengthStartXp, defenceStartXp,
                    rangedStartXp, magicStartXp, prayerStartXp};
            int[] combatXp = Microbot.getClientThread().runOnClientThreadOptional(() -> {
                if (Microbot.getClient() == null) return null;
                int[] values = new int[candidates.length];
                for (int i = 0; i < candidates.length; i++)
                    values[i] = Microbot.getClient().getSkillExperience(candidates[i]);
                return values;
            }).orElse(null);
            Skill chosen = config != null
                    && config.combatStyle() == KspF2pGatheringProfitConfig.CombatStyle.RANGED
                    ? Skill.RANGED : Skill.ATTACK;
            int highest = 0;
            if (combatXp != null)
                for (int i = 0; i < candidates.length; i++)
                {
                    int gained = combatXp[i] - baseline[i];
                    if (gained > highest)
                    {
                        highest = gained;
                        chosen = candidates[i];
                    }
                }
            primary = chosen;
            secondary = Skill.HITPOINTS;
        }
        else
        {
            switch (mode)
            {
                case MINING: primary = Skill.MINING; break;
                case WOODCUTTING: primary = Skill.WOODCUTTING; break;
                case FISHING: primary = Skill.FISHING; break;
                case COOKING: primary = Skill.COOKING; break;
                case CRAFTING: primary = Skill.CRAFTING; break;
                case SMITHING: primary = Skill.SMITHING; break;
                default: return Collections.emptyList();
            }
            secondary = null;
        }

        int[] values = Microbot.getClientThread().runOnClientThreadOptional(() -> {
            if (Microbot.getClient() == null) return null;
            if (secondary == null)
                return new int[]{Microbot.getClient().getRealSkillLevel(primary),
                        Microbot.getClient().getSkillExperience(primary)};
            return new int[]{Microbot.getClient().getRealSkillLevel(primary),
                    Microbot.getClient().getSkillExperience(primary),
                    Microbot.getClient().getRealSkillLevel(secondary),
                    Microbot.getClient().getSkillExperience(secondary)};
        }).orElse(null);
        if (values == null) return cachedSkillProgress;

        List<SkillProgress> result = new ArrayList<>(secondary == null ? 1 : 2);
        result.add(new SkillProgress(primary, values[0], values[1]));
        if (secondary != null)
            result.add(new SkillProgress(secondary, values[2], values[3]));
        cachedSkillProgress = Collections.unmodifiableList(result);
        skillProgressMode = mode;
        skillProgressSampleAt = now;
        return cachedSkillProgress;
    }

    private void sampleActivity()
    {
        long now = System.nanoTime() / 1_000_000L;
        String activity = geController.isBusy() ? geController.activity()
                : Rs2Bank.isOpen() ? "Banking"
                : Rs2Player.isMoving() || Rs2Walker.getCurrentTarget() != null ? "Travel"
                : effectiveMode == null ? "Selecting" : effectiveMode.name();
        geController.history.sample(config.sessionTrends(), previousActivity,
                now - activitySampleAt, getGpHour());
        if (previousActivity != null && activitySampleAt > 0L)
        {
            // Do not attribute long scheduler gaps to continuous activity.
            long elapsed = now - activitySampleAt;
            if (elapsed > 0L && elapsed <= 2_500L)
            {
                activityMillis.merge(previousActivity, elapsed, Long::sum);
                observedSessionMillis += elapsed;
            }
        }
        activitySampleAt = now;
        previousActivity = activity;
        observedActivityMillis = activityMillis.getOrDefault(activity, 0L);
        observedActivity = activity;
    }

    public String getObservedActivity() { return observedActivity; }
    public long getObservedActivityMillis() { return observedActivityMillis; }
    public long getObservedSessionMillis() { return observedSessionMillis; }

    public String getGeStatus() { return geController.status(); }
    public long getGeQueuedValue() { return geController.queuedSaleValue(); }
    public long getAvailableCapital() { return geController.spendingBudget(config); }
    private volatile long sampledCoins;
    private volatile SkillGoals.Progress goals;
    SkillGoals.Progress goals() { return goals; }
    private long coinsSampleAt;
    long observedCoins() { return sampledCoins; }
    long buySeconds() { return processingController.buySeconds(); }
    long saleSeconds() { return processingController.saleSeconds(); }
    MarketHistory.Summary currentMarket() { return processingController.currentMarket(); }
    ProcessingProfitMethod currentProduction() { return processingController.method(); }
    int batchAttempts() { return processingController.batchAttempts(); }
    long yieldSamples() { return processingController.yieldSamples(); }
    boolean estimatedBurns() { return processingController.estimatedBurns(); }
    int plannedBatch() { return processingController.plannedBatch(); }
    long estimatedInputs() { return processingController.estimatedInputs(); }
    GeHistory history() { return geController.history; }
    public long getGeSpent() { return geController.spent(); }
    public long getGeReceived() { return geController.received(); }

    public boolean isCombatMode()
    {
        return effectiveMode == KspF2pGatheringProfitConfig.SkillMode.COMBAT;
    }

    public boolean isProcessingMode() { return isProcessingSkill(effectiveMode); }
    public String getActiveSkill() { return effectiveMode == null ? "Selecting" : effectiveMode.name(); }
    public String getStatus()
    {
        return isCombatMode() ? combatController.status()
                : isProcessingMode() ? processingController.status() : status;
    }
    public GatheringMethod getMethod() { return method; }
    public String getMethodName()
    {
        return isCombatMode() ? combatController.methodName()
                : isProcessingMode() ? processingController.method() == null ? "-"
                        : processingController.method().name()
                : method == null ? "-" : method.name();
    }
    public String getLocation()
    {
        return isCombatMode() ? combatController.location()
                : isProcessingMode() ? productionLocation()
                : KspF2pProfitLocationNames.gathering(location, method);
    }
    private String productionLocation()
    {
        ProcessingProfitMethod active = processingController.method();
        if (active == null || active.recipe.station() == ProductionRecipe.Station.NONE) return "Bank";
        return "Bank / " + active.recipe.station().name().toLowerCase(java.util.Locale.ROOT).replace('_', ' ');
    }
    public String getGearHint() { return isCombatMode() ? combatController.gearHint() : "-"; }
    public EscapeState getEscape() { return escape; }
    public int getGpHour()
    {
        return isCombatMode() ? combatController.guideGpHour()
                : isProcessingMode() ? processingController.estimatedGpHour() : gpHour;
    }
    public int getRealGpHour()
    {
        return isCombatMode() ? combatController.measuredLootGpHour() : isProcessingMode()
                ? 0 : realGpHour;
    }
    public long getCombatLootGp()
    {
        return isProcessingMode() ? processingController.grossOutputValue() : combatController.grossLootGp();
    }
    public long getProcessingMargin() { return processingController.estimatedMargin(); }
    public int getXpHour() { return isCombatMode() || isProcessingMode() ? 0 : xpHour; }
    public int getFailures() { return isCombatMode() ? combatController.failures()
            : isProcessingMode() ? processingController.failures() : failures; }
    public int getHops() { return hops; }
    public int getGathered()
    {
        return isCombatMode() ? combatController.lootedItems()
                : isProcessingMode() ? processingController.itemsMade() : gathered;
    }

    public int getXpGained()
    {
        if (isCombatMode()) return combatXpGained();
        if (isProcessingMode())
        {
            return Math.max(0, skillXp(Skill.COOKING) - cookingStartXp)
                    + Math.max(0, skillXp(Skill.CRAFTING) - craftingStartXp)
                    + Math.max(0, skillXp(Skill.SMITHING) - smithingStartXp);
        }
        return Math.max(0, skillXp(Skill.MINING) - miningStartXp)
                + Math.max(0, skillXp(Skill.WOODCUTTING) - woodcuttingStartXp)
                + Math.max(0, skillXp(Skill.FISHING) - fishingStartXp);
    }

    private synchronized int combatXpGained()
    {
        long now = System.currentTimeMillis();
        if (lastCombatXpSampleAt > 0L && now - lastCombatXpSampleAt < 1_000L)
            return cachedCombatXpGained;

        // Sample all seven combat skills in a single client-thread callback.
        int[] xp = Microbot.getClientThread().runOnClientThreadOptional(() -> {
            if (Microbot.getClient() == null) return null;
            return new int[] {
                Microbot.getClient().getSkillExperience(Skill.ATTACK),
                Microbot.getClient().getSkillExperience(Skill.STRENGTH),
                Microbot.getClient().getSkillExperience(Skill.DEFENCE),
                Microbot.getClient().getSkillExperience(Skill.RANGED),
                Microbot.getClient().getSkillExperience(Skill.MAGIC),
                Microbot.getClient().getSkillExperience(Skill.HITPOINTS),
                Microbot.getClient().getSkillExperience(Skill.PRAYER)
            };
        }).orElse(null);
        if (xp != null)
        {
            cachedCombatXpGained = Math.max(0, xp[0] - attackStartXp)
                    + Math.max(0, xp[1] - strengthStartXp)
                    + Math.max(0, xp[2] - defenceStartXp)
                    + Math.max(0, xp[3] - rangedStartXp)
                    + Math.max(0, xp[4] - magicStartXp)
                    + Math.max(0, xp[5] - hitpointsStartXp)
                    + Math.max(0, xp[6] - prayerStartXp);
            lastCombatXpSampleAt = now;
        }
        return cachedCombatXpGained;
    }

    public int getActualXpHour()
    {
        long elapsed = Math.max(1L, System.currentTimeMillis() - start);
        return (int) (getXpGained() * 3_600_000L / elapsed);
    }

    @Override
    public void shutdown()
    {
        combatController.reset();
        processingController.reset();
        geController.reset();
        effectiveMode = null;
        coinsSampleAt = sampledCoins = 0L;
        goals = null;
        skillProgressSampleAt = 0L;
        skillProgressMode = null;
        cachedSkillProgress = Collections.emptyList();
        method = null;
        preparedMethod = null;
        location = null;
        status = "Stopped";
        gpHour = xpHour = realGpHour = failures = hops = gathered = 0;
        halted = false;
        escape = EscapeState.SAFE;
        super.shutdown();
    }

    private static final class ToolTier
    {
        private final String name;
        private final int level;

        private ToolTier(String name, int level)
        {
            this.name = name;
            this.level = level;
        }
    }
}
