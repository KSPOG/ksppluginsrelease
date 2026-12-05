package net.runelite.client.plugins.microbot.kspaccountbuilder.tasks.skilling.combat.melee.meleescript;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;

import net.runelite.client.plugins.microbot.kspaccountbuilder.KspAccountBuilderPauseGate;
import net.runelite.client.plugins.microbot.kspaccountbuilder.KspManagedScript;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import javax.inject.Singleton;
import net.runelite.api.Actor;
import net.runelite.api.Player;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import net.runelite.api.TileObject;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.widgets.WidgetInfo;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.Script;
import net.runelite.client.plugins.microbot.api.npc.models.Rs2NpcModel;
import net.runelite.client.plugins.microbot.api.tileitem.models.Rs2TileItemModel;
import net.runelite.client.plugins.microbot.globval.enums.InterfaceTab;
import net.runelite.client.plugins.microbot.kspaccountbuilder.KspBankMode;
import net.runelite.client.plugins.microbot.kspaccountbuilder.KspTaskDebug;
import net.runelite.client.plugins.microbot.kspaccountbuilder.ksputil.KspLiveScene;

import net.runelite.client.plugins.microbot.kspaccountbuilder.ksputil.KspBankWidgetHelper;
import net.runelite.client.plugins.microbot.kspaccountbuilder.tasks.skilling.combat.melee.areas.CombatAreas;
import net.runelite.client.plugins.microbot.kspaccountbuilder.tasks.skilling.combat.melee.equipment.weapon.Weapons;
import net.runelite.client.plugins.microbot.kspaccountbuilder.tasks.skilling.combat.melee.food.Food;
import net.runelite.client.plugins.microbot.kspaccountbuilder.tasks.skilling.combat.melee.loot.alkharidwarriotloot.WarriorLoot;
import net.runelite.client.plugins.microbot.kspaccountbuilder.tasks.skilling.combat.melee.loot.cowloot.CowLoot;
import net.runelite.client.plugins.microbot.kspaccountbuilder.tasks.skilling.combat.melee.loot.hillgiantloot.HillGiantLoot;
import net.runelite.client.plugins.microbot.kspaccountbuilder.tasks.skilling.combat.melee.loot.mossgiantloot.MossGiantLoot;
import net.runelite.client.plugins.microbot.kspaccountbuilder.tasks.skilling.combat.melee.npc.NPC;
import net.runelite.client.plugins.microbot.kspaccountbuilder.tasks.skilling.selling.buyscript.Buy;
import net.runelite.client.plugins.microbot.kspaccountbuilder.tasks.skilling.selling.sell.SellList;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.combat.Rs2Combat;
import net.runelite.client.plugins.microbot.util.equipment.Rs2Equipment;
import net.runelite.client.plugins.microbot.api.tileobject.models.Rs2TileObjectModel;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.inventory.Rs2ItemModel;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.tabs.Rs2Tab;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Singleton
public class MeleeScript extends KspManagedScript {
    private static final Logger log = LoggerFactory.getLogger(MeleeScript.class);
    private static final int LOOP_DELAY_MS = 100;
    private static final int WEB_WALK_COOLDOWN_MS = 1_000;
    private static final int TARGET_FOOD_COUNT = Buy.MELEE_TARGET_FOOD_COUNT;
    private static final int CHICKEN_TARGET_COMBAT_STAT_LEVEL = 15;
    private static final int LOOT_RADIUS = 12;
    private static final long ACTION_DISPATCH_TIMEOUT_MS = 1_500L;
    private static final long EQUIPMENT_RETRY_DELAY_MS = 1_500L;
    private static final int EQUIPMENT_MAX_RETRIES = 3;
    private static final long LOOT_PICKUP_RECOVERY_MS = 900L;
    private static final long BONE_BURY_RECOVERY_MS = 1_200L;
    private static final WorldPoint CHICKEN_WALK_TARGET = new WorldPoint(3177, 3298, 0);
    private static final WorldPoint CHICKEN_GATE_EAST = new WorldPoint(3262, 3321, 0);
    private static final WorldPoint CHICKEN_GATE_WEST = new WorldPoint(3261, 3321, 0);
    private static final int CHICKEN_GATE_EAST_ID = 1560;
    private static final int CHICKEN_GATE_WEST_ID = 1558;
    private static final int CHICKEN_GATE_INTERACTION_DISTANCE = 12;
    private static final int CHICKEN_COMBAT_RADIUS = 6;
    private static final int PASSIVE_ATTACKER_MAX_DISTANCE = 3;
    private static final String[] CHICKEN_LOOT_NAMES = {"Bones", "Feather", "Raw chicken"};
    private static final List<String> IGNORED_COMBAT_NPC_NAMES = Arrays.asList("skeleton", "hobgoblin");
    private static final WorldPoint EDGEVILLE_TRAPDOOR = new WorldPoint(3096, 3468, 0);
    private static final int EDGEVILLE_TRAPDOOR_CLOSED_ID = 1579;
    private static final int EDGEVILLE_TRAPDOOR_OPEN_ID = 1581;
    private static final int EDGEVILLE_TRAPDOOR_INTERACTION_DISTANCE = 4;
    private static final WorldPoint HILL_GIANT_WALK_TARGET = new WorldPoint(3112, 9847, 0);

    private String status = "Idle";
    private CombatState state = CombatState.PREPARING;
    private boolean debugLogging;
    private long lastWebWalkAtMs;
    private WorldPoint lastWalkTarget;
    private CombatAreas forcedCombatArea;
    private long lastConfirmedFoodAtMs;
    private long pendingAttackAtMs;
    private int pendingAttackNpcIndex = -1;
    private long pendingWorldActionAtMs;
    private String pendingWorldAction;
    private long pendingBankActionAtMs;
    private int pendingBankInventoryCount = -1;
    private String pendingBankItem;
    private int pendingBankItemBefore = -1;
    private String pendingEquipItem;
    private long pendingEquipAtMs;
    private int pendingEquipAttempts;
    private String equipFailureItem;
    private int pendingLootId = -1;
    private int pendingLootSceneX = -1;
    private int pendingLootSceneY = -1;
    private int pendingLootWorldViewId = -1;
    private long pendingLootUntilMs;
    private int pendingBuryBoneId = -1;
    private int pendingBuryBoneCount = -1;
    private long pendingBuryAtMs;
    private volatile boolean pendingSellHandoff;
    // One bank gear inspection per melee run; missing gear is optional.
    private boolean gearCheckedAtBank;
    private boolean bankingInventoryPrepared;
    private volatile long runGeneration;
    private long lastWarriorCombatXpAtMs;
    private int lastWarriorCombatXp = -1;

    public void setDebugLogging(boolean debugLogging) {
        this.debugLogging = debugLogging;
    }

    public boolean run() {
        return this.run(null);
    }

    public boolean run(CombatAreas forcedCombatArea) {
        this.shutdown();
        long generation = ++this.runGeneration;
        this.pendingSellHandoff = false;
        this.gearCheckedAtBank = false;
        this.bankingInventoryPrepared = false;
        this.pendingEquipItem = null;
        this.pendingEquipAtMs = 0L;
        this.pendingEquipAttempts = 0;
        this.equipFailureItem = null;
        this.pendingBankItem = null;
        this.lastWarriorCombatXpAtMs = 0L;
        this.lastWarriorCombatXp = -1;
        this.forcedCombatArea = forcedCombatArea;
        this.lastConfirmedFoodAtMs = System.currentTimeMillis();
        this.setStatus("Starting melee training");
        this.state = CombatState.PREPARING;
        this.mainScheduledFuture = this.scheduledExecutorService.scheduleWithFixedDelay(() -> {
            if (generation != this.runGeneration) return;
            try {
                if (generation != this.runGeneration || KspAccountBuilderPauseGate.isPaused() || !super.run() || !Microbot.isLoggedIn()) {
                    return;
                }

                TrainingStage stage = this.resolveTrainingStage();
                updateWarriorCombatXp(stage);
                // Successful combat satisfies optional gear inspection for this run.
                // Temporary loss of combat detection must not trigger a distant bank trip.
                this.gearCheckedAtBank = MeleeBankPolicy.inspectionSatisfied(
                        this.gearCheckedAtBank, this.isActivelyFighting(stage));
                KspTaskDebug.throttled(log, this.debugLogging, "Melee", "loop", 5_000L,
                        "loop | state={} status={} area={} npc={} player={} moving={} animating={} interacting={} inCombat={} hp={}/{} bankOpen={}",
                        this.state,
                        this.status,
                        stage.area.getDisplayName(),
                        stage.primaryNpc.getDisplayName(),
                        Rs2Player.getWorldLocation(),
                        Rs2Player.isMoving(),
                        Rs2Player.isAnimating(),
                        Rs2Player.isInteracting(),
                        this.isActivelyFighting(stage),
                        Microbot.getClient().getBoostedSkillLevel(Skill.HITPOINTS),
                        Microbot.getClient().getRealSkillLevel(Skill.HITPOINTS),
                        Rs2Bank.isOpen());

                if (MeleeBankPolicy.shouldInspectOptionalGear(this.gearCheckedAtBank, this.isActivelyFighting(stage))) {
                    // Startup equipment inspection is OPTIONAL. The previous
                    // unconditional bank visit removed an already equipped
                    // player from the combat area on every fresh Melee run.
                    if (this.shouldVisitBankForMissingWeapon()) {
                        this.state = CombatState.BANKING;
                        this.debug("Banking for known missing usable weapon | area={} hp={}",
                                stage.area.getDisplayName(),
                                Microbot.getClient().getBoostedSkillLevel(Skill.HITPOINTS));
                        this.handleBanking(stage);
                        return;
                    }
                    this.gearCheckedAtBank = true;
                    this.debug("Skipping optional startup gear bank | area={} usableWeapon={}",
                            stage.area.getDisplayName(), this.hasCurrentTaskWeaponEquippedOrInInventory());
                }
                if (this.needsWarriorFoodRestock(stage)) {
                    this.state = CombatState.BANKING;
                    this.handleBanking(stage);
                    return;
                }
                if (this.handleHealing()) {
                    this.state = CombatState.PREPARING;
                    return;
                }

                // Emergency safety takes priority over loot, equipment changes and new attacks.
                // An actively fighting player must not wait for combat to end before retreating
                // when food is exhausted and HP is already dangerously low.
                if (requiresCombatFood(stage) && this.getFoodCountInInventory() <= 0) {
                    int currentHp = Microbot.getClient().getBoostedSkillLevel(Skill.HITPOINTS);
                    int maxHp = Microbot.getClient().getRealSkillLevel(Skill.HITPOINTS);
                    if (currentHp > 0 && maxHp > 0
                            && (long) currentHp * 3L <= (long) maxHp * 2L) {
                        this.state = CombatState.BANKING;
                        this.setStatus("Emergency retreat: low HP and no food");
                        this.handleBanking(stage);
                        return;
                    }
                }

                // Ground loot is time-sensitive. Pick owned drops before inventory cleanup so
                // burying a previous bone can never delay a fresh owned drop.
                boolean looted = this.lootOwnDrops(stage);
                if (looted || this.shouldBlockAttackForLoot(stage)) {
                    this.state = CombatState.LOOTING;
                    if (!looted) this.setStatus("Checking drops");
                    return;
                }

                if (this.buryBonesInInventory(stage)) {
                    this.state = CombatState.PREPARING;
                    return;
                }
                if (this.shouldBank(stage)) {
                    this.state = CombatState.BANKING;
                    this.handleBanking(stage);
                    return;
                }
                if (this.equipInventoryUpgrades()) {
                    this.state = CombatState.EQUIPPING;
                    return;
                }
                // Missing weapons are not fatal. Continue unarmed when no
                // supported weapon is owned, rather than polling the bank forever.
                if (this.ensureBalancedAttackStyle()) {
                    this.state = CombatState.PREPARING;
                    return;
                }
                if (!this.ensureInTargetArea(stage.area)) {
                    this.state = CombatState.WALKING_TO_AREA;
                    return;
                }

                // Recheck immediately after the walker is released. A drop can become visible
                // while walking into the area and should beat target acquisition.
                if (this.hasLootNearby(stage)) {
                    this.state = CombatState.LOOTING;
                    this.lootOwnDrops(stage);
                    return;
                }
                if (this.isActivelyFighting(stage)) {
                    this.state = CombatState.FIGHTING;
                    this.handleHealing();
                    this.ensureBalancedAttackStyle();
                    if (this.isActivelyFighting(stage)) {
                        this.setStatus("Fighting " + stage.primaryNpc.getDisplayName());
                    }
                    return;
                }
                if (this.ensureBalancedAttackStyle()) {
                    this.state = CombatState.PREPARING;
                    return;
                }

                this.state = CombatState.FIGHTING;
                this.attackTarget(stage);
            }
            catch (Exception ex) {
                if (generation != this.runGeneration || isExpectedCancellation(ex)) {
                    return;
                }
                Microbot.logStackTrace(this.getClass().getSimpleName(), ex);
            }
        }, 0L, LOOP_DELAY_MS, TimeUnit.MILLISECONDS);
        return true;
    }

    private TrainingStage resolveTrainingStage() {
        if (this.forcedCombatArea != null) {
            if (this.forcedCombatArea == CombatAreas.COWPEN) {
                return new TrainingStage(CombatAreas.COWPEN, NPC.COW, NPC.COW_CALF,
                        Arrays.stream(CowLoot.values()).map(CowLoot::getDisplayName).toArray(String[]::new));
            }
            if (this.forcedCombatArea == CombatAreas.CHICKENS) {
                return new TrainingStage(CombatAreas.CHICKENS, NPC.CHICKEN, null, CHICKEN_LOOT_NAMES);
            }
            if (this.forcedCombatArea == CombatAreas.AL_KHARID_WARRIOR) {
                return new TrainingStage(CombatAreas.AL_KHARID_WARRIOR, NPC.AL_KHARID_WARRIOR, null,
                        Arrays.stream(WarriorLoot.values()).map(WarriorLoot::getDisplayName).toArray(String[]::new));
            }
            if (this.forcedCombatArea == CombatAreas.HILL_GIANTS
                    || this.forcedCombatArea == CombatAreas.HILL_GIANTS_SOUTH) {
                return new TrainingStage(this.forcedCombatArea, NPC.HILL_GIANT, null,
                        Arrays.stream(HillGiantLoot.values()).map(HillGiantLoot::getDisplayName).toArray(String[]::new));
            }
            return new TrainingStage(CombatAreas.MOSS_GIANTS, NPC.MOSS_GIANT, null,
                    Arrays.stream(MossGiantLoot.values()).map(MossGiantLoot::getDisplayName).toArray(String[]::new));
        }

        int attackLevel = this.getSkillLevel(Skill.ATTACK);
        int strengthLevel = this.getSkillLevel(Skill.STRENGTH);
        int defenceLevel = this.getSkillLevel(Skill.DEFENCE);
        if (attackLevel < CHICKEN_TARGET_COMBAT_STAT_LEVEL
                || strengthLevel < CHICKEN_TARGET_COMBAT_STAT_LEVEL
                || defenceLevel < CHICKEN_TARGET_COMBAT_STAT_LEVEL) {
            return new TrainingStage(CombatAreas.CHICKENS, NPC.CHICKEN, null, CHICKEN_LOOT_NAMES);
        }
        if (attackLevel < 30 || strengthLevel < 30 || defenceLevel < 30) {
            return new TrainingStage(CombatAreas.AL_KHARID_WARRIOR, NPC.AL_KHARID_WARRIOR, null,
                    Arrays.stream(WarriorLoot.values()).map(WarriorLoot::getDisplayName).toArray(String[]::new));
        }
        if (attackLevel < 40 || strengthLevel < 40 || defenceLevel < 40) {
            return new TrainingStage(CombatAreas.HILL_GIANTS, NPC.HILL_GIANT, null,
                    Arrays.stream(HillGiantLoot.values()).map(HillGiantLoot::getDisplayName).toArray(String[]::new));
        }
        return new TrainingStage(CombatAreas.MOSS_GIANTS, NPC.MOSS_GIANT, null,
                Arrays.stream(MossGiantLoot.values()).map(MossGiantLoot::getDisplayName).toArray(String[]::new));
    }

    private boolean handleHealing() {
        Food food = getBestFoodInInventory();
        if (food == null) return false;

        int hp = Microbot.getClient().getBoostedSkillLevel(Skill.HITPOINTS);
        int maxHp = Microbot.getClient().getRealSkillLevel(Skill.HITPOINTS);
        if (!shouldHealNow(hp, maxHp)) return false;

        setStatus("Eating " + food.getDisplayName() + " at " + hp + "/" + maxHp + " hp");
        return Rs2Inventory.interact(food.getItemId(), "Eat");
    }

    private boolean buryBonesInInventory(TrainingStage stage) {
        if (Rs2Bank.isOpen() || isActivelyFighting(stage)) {
            clearPendingBury();
            return false;
        }

        if (isBoneBuryPending()) return true;
        if (Rs2Player.isMoving()) return false;

        Rs2ItemModel bone = getBuryableInventoryBone();
        if (bone == null) return false;

        int before = Rs2Inventory.count(bone.getId());
        String boneName = bone.getName() == null || bone.getName().isBlank() ? "bones" : bone.getName();
        setStatus("Burying " + boneName);

        if (!Rs2Inventory.interact(boneName, "Bury", true)) return false;

        pendingBuryBoneId = bone.getId();
        pendingBuryBoneCount = before;
        pendingBuryAtMs = System.currentTimeMillis();
        return true;
    }

    private boolean isBoneBuryPending() {
        if (pendingBuryBoneId < 0 || pendingBuryAtMs <= 0L) return false;

        int currentCount = Rs2Inventory.count(pendingBuryBoneId);
        if (currentCount < pendingBuryBoneCount) {
            clearPendingBury();
            return Rs2Player.isAnimating();
        }

        // Animation is the immediate acknowledgement that the bury interaction was accepted.
        if (Rs2Player.isAnimating()) return true;

        if (System.currentTimeMillis() - pendingBuryAtMs < BONE_BURY_RECOVERY_MS) return true;

        clearPendingBury();
        return false;
    }

    private void clearPendingBury() {
        pendingBuryBoneId = -1;
        pendingBuryBoneCount = -1;
        pendingBuryAtMs = 0L;
    }

    private Rs2ItemModel getBuryableInventoryBone() {
        List<Rs2ItemModel> bones = Rs2Inventory.getList(this::isBuryableBone);
        return bones.stream().findFirst().orElse(null);
    }

    private boolean isBuryableBone(Rs2ItemModel item) {
        if (item == null || item.isNoted()) return false;

        String[] actions = item.getInventoryActions();
        if (actions == null || Arrays.stream(actions)
                .filter(Objects::nonNull)
                .noneMatch("Bury"::equalsIgnoreCase)) {
            return false;
        }

        String name = item.getName();
        return name != null && name.toLowerCase(Locale.ENGLISH).contains("bone");
    }

    private boolean needsWarriorFoodRestock(TrainingStage stage) {
        return stage != null
                && stage.primaryNpc == NPC.AL_KHARID_WARRIOR
                && this.getFoodCountInInventory() <= 0
                // Avoid leaving a healthy combat character merely because its food ran out.
                // Restock proactively only when bank food is known to be available,
                // health is at or below two thirds, and combat has ended.
                && this.getBestFoodAvailableInBank() != null
                && !this.isActivelyFighting(stage)
                && Microbot.getClient().getBoostedSkillLevel(Skill.HITPOINTS) > 0
                && (long) Microbot.getClient().getBoostedSkillLevel(Skill.HITPOINTS) * 3L
                        <= (long) Microbot.getClient().getRealSkillLevel(Skill.HITPOINTS) * 2L;
    }

    private boolean shouldBank(TrainingStage stage) {
        if (this.needsWarriorFoodRestock(stage)) return true;

        if (this.hasInventoryEquipmentToEquip()) {
            return false;
        }

        int foodCount = this.getFoodCountInInventory();
        if (foodCount > 0) {
            this.lastConfirmedFoodAtMs = System.currentTimeMillis();
        } else if (requiresCombatFood(stage)) {
            long noFoodObservedForMs = System.currentTimeMillis() - this.lastConfirmedFoodAtMs;
            int currentHp = Microbot.getClient().getBoostedSkillLevel(Skill.HITPOINTS);
            int maxHp = Microbot.getClient().getRealSkillLevel(Skill.HITPOINTS);
            if (!MeleeBankPolicy.needsFoodBank(currentHp, maxHp, noFoodObservedForMs,
                    Rs2Player.isAnimating() || this.isActivelyFighting(stage))) {
                KspTaskDebug.throttled(log, this.debugLogging, "Melee", "no-food-confirmation", 15_000L,
                        "No food bank required yet | hp={}/{} noFoodMs={} animating={} activelyFighting={} emptySlots={}",
                        currentHp, maxHp, noFoodObservedForMs,
                        Rs2Player.isAnimating(), this.isActivelyFighting(stage),
                        Rs2Inventory.emptySlotCount());
                return false;
            }

            this.debug("Banking for confirmed low-health/no-food | hp={}/{} noFoodMs={} area={}",
                    currentHp, maxHp, noFoodObservedForMs, stage.area.getDisplayName());
            return this.shouldBankForNoFood(stage);
        }
        if (Rs2Inventory.isFull() && this.projectedFreeSlotsAfterBury() <= 0) {
            return true;
        }
        return false;
    }

    private void handleBanking(TrainingStage stage) {
        setStatus("Banking for " + stage.primaryNpc.getDisplayName());

        if (!Rs2Bank.isOpen()) {
            if (isWorldActionPending("open-bank")) return;
            if (Rs2Bank.openBank()) markWorldAction("open-bank");
            else Rs2Bank.walkToBankAndUseBank();
            return;
        }

        if (!KspBankMode.ensureWithdrawAsItem()
                || KspBankWidgetHelper.closeBankTutorialOverlayIfOpen()) {
            return;
        }

        // Reaching an open bank completes the banking journey. Release any
        // outstanding core-walker route before preparing gear and food, or a
        // delayed route click can pull the player away from the bank again.
        // This also covers bank routes started directly by Rs2Bank, which are
        // not registered under a Rs2Walker task key.
        if (net.runelite.client.plugins.microbot.util.walker.Rs2Walker.getCurrentTarget() != null)
        {
            net.runelite.client.plugins.microbot.util.walker.Rs2Walker.clearWalkingRoute(
                    "ksp_account_builder_melee_bank_open");
        }

        GearPlan gearPlan = buildGearPlan();

        // Clear the previous combat/loot inventory once per bank visit.
        // Keeping any setup item used to bypass cleanup entirely, leaving a
        // full inventory of raw chicken and immediately triggering re-banking.
        // Re-withdraw the chosen equipment and food after the inventory is clear.
        if (!bankingInventoryPrepared) {
            if (!Rs2Inventory.isEmpty()) {
                boolean hadSellableLoot = hasSellListItemInInventory();
                if (!isBankInventoryActionPending()) {
                    int before = Rs2Inventory.emptySlotCount();
                    if (Rs2Bank.depositAll()) {
                        markBankInventoryAction(before);
                        if (hadSellableLoot) pendingSellHandoff = true;
                    }
                }
                return;
            }
            bankingInventoryPrepared = true;
            debug("Melee bank inventory prepared; withdrawing available gear and food");
        }

        for (String desiredItem : gearPlan.desiredItems) {
            if (desiredItem == null
                    || Rs2Equipment.isWearing(desiredItem)
                    || Rs2Inventory.hasItem(desiredItem, true)) continue;

            if (Rs2Bank.count(desiredItem, true) > 0) {
                if (!isBankInventoryActionPending()) {
                    int before = Rs2Inventory.emptySlotCount();
                    int beforeItem = Rs2Inventory.count(desiredItem, true);
                    if (Rs2Bank.withdrawOne(desiredItem, true))
                        markBankInventoryAction(before, desiredItem, beforeItem);
                }
                return;
            }
        }

        Food bankFood = getBestFoodAvailableInBank();
        // Hill Giants require a long dungeon-to-bank journey. Carry more food per trip
        // while preserving inventory space for loot and keeping other stages unchanged.
        int missingFood = Math.max(0,
                (stage.primaryNpc == NPC.HILL_GIANT ? 10 : TARGET_FOOD_COUNT)
                        - getFoodCountInInventory());

        if (bankFood != null && missingFood > 0) {
            if (!isBankInventoryActionPending()) {
                int before = Rs2Inventory.emptySlotCount();
                int amount = Math.min(missingFood, Math.max(0, Rs2Bank.count(bankFood.getItemId())));
                if (amount > 0 && Rs2Bank.withdrawX(bankFood.getItemId(), amount))
                    markBankInventoryAction(before, bankFood.getDisplayName(),
                            Rs2Inventory.count(bankFood.getItemId()));
            }
            return;
        }

        if (bankFood == null && this.getFoodCountInInventory() <= 0 && requiresCombatFood(stage)) {
            setStatus("Waiting for Trout/Salmon: no food in bank or inventory");
            return;
        }

        gearCheckedAtBank = true;
        bankingInventoryPrepared = false;
        Rs2Bank.closeBank();
    }

    private boolean equipInventoryUpgrades() {
        if (Rs2Bank.isOpen()) {
            Rs2Bank.closeBank();
            return true;
        }

        if (pendingEquipItem != null) {
            if (Rs2Equipment.isWearing(pendingEquipItem)) {
                debug("Confirmed equipped item {}", pendingEquipItem);
                pendingEquipItem = null;
                pendingEquipAttempts = 0;
                pendingEquipAtMs = 0L;
            } else if (System.currentTimeMillis() - pendingEquipAtMs < EQUIPMENT_RETRY_DELAY_MS) {
                setStatus("Waiting for equipped item " + pendingEquipItem);
                return true;
            }
        }

        GearPlan gearPlan = buildGearPlan();
        for (String desiredItem : gearPlan.desiredItems) {
            if (desiredItem == null
                    || Rs2Equipment.isWearing(desiredItem)
                    || !Rs2Inventory.hasItem(desiredItem, true)) continue;

            if (!desiredItem.equalsIgnoreCase(pendingEquipItem)) {
                pendingEquipAttempts = 0;
                pendingEquipItem = desiredItem;
            }
            if (pendingEquipAttempts >= EQUIPMENT_MAX_RETRIES) {
                equipFailureItem = desiredItem;
                setStatus("Equipment action failed: " + desiredItem + " (manual check needed)");
                KspTaskDebug.throttled(log, true, "Melee", "equip-failed-" + desiredItem,
                        10_000L, "Unable to confirm equipment after {} attempts: {}",
                        pendingEquipAttempts, desiredItem);
                return true; // Never run off with an incomplete selected loadout.
            }

            setStatus("Equipping " + desiredItem);
            pendingEquipAttempts++;
            pendingEquipAtMs = System.currentTimeMillis();
            Rs2Inventory.wield(desiredItem);
            return true; // Wait for actual equipment-state acknowledgement.
        }
        pendingEquipItem = null;
        pendingEquipAttempts = 0;
        equipFailureItem = null;
        return false;
    }

    private boolean lootOwnDrops(TrainingStage stage) {
        if (Rs2Inventory.isFull() || isActivelyFighting(stage)) {
            clearPendingLoot();
            return false;
        }

        if (isLootPickupPending()) return true;

        Rs2TileItemModel loot = findNearestLoot(stage);
        if (loot == null) {
            clearPendingLoot();
            return false;
        }

        setStatus("Looting " + loot.getName());
        boolean clicked = MeleeLootingHelper.take(loot, log, debugLogging);
        if (clicked) {
            markLootPickupPending(loot);
        }
        return clicked;
    }

    private boolean hasLootNearby(TrainingStage stage) {
        return isLootPickupPending() || this.findNearestLoot(stage) != null;
    }

    private boolean shouldBlockAttackForLoot(TrainingStage stage) {
        if (Rs2Inventory.isFull() || isActivelyFighting(stage)) return false;
        return isLootPickupPending() || findNearestLoot(stage) != null;
    }

    private boolean isLootPickupPending() {
        if (pendingLootUntilMs <= 0L) return false;

        boolean stillOnGround = Microbot.getRs2TileItemCache().query()
                .fromWorldView()
                .where(item -> item != null)
                .where(item -> item.getId() == pendingLootId)
                .where(item -> {
                    LocalPoint localPoint = item.getLocalLocation();
                    return localPoint != null
                            && localPoint.getSceneX() == pendingLootSceneX
                            && localPoint.getSceneY() == pendingLootSceneY
                            && localPoint.getWorldView() == pendingLootWorldViewId;
                })
                .nearestOnClientThread() != null;

        if (!stillOnGround) {
            clearPendingLoot();
            return false;
        }

        if (System.currentTimeMillis() >= pendingLootUntilMs) {
            // The click was not accepted or movement stalled. Release immediately so the next
            // 100 ms loop can retry the still-owned item instead of idling for seconds.
            clearPendingLoot();
            return false;
        }

        setStatus(Rs2Player.isMoving() ? "Moving to owned loot" : "Waiting for loot pickup");
        return true;
    }

    private void markLootPickupPending(Rs2TileItemModel loot) {
        LocalPoint localPoint = loot.getLocalLocation();
        if (localPoint == null) {
            clearPendingLoot();
            return;
        }

        pendingLootId = loot.getId();
        pendingLootSceneX = localPoint.getSceneX();
        pendingLootSceneY = localPoint.getSceneY();
        pendingLootWorldViewId = localPoint.getWorldView();
        pendingLootUntilMs = System.currentTimeMillis() + LOOT_PICKUP_RECOVERY_MS;
    }

    private void clearPendingLoot() {
        pendingLootId = -1;
        pendingLootSceneX = -1;
        pendingLootSceneY = -1;
        pendingLootWorldViewId = -1;
        pendingLootUntilMs = 0L;
    }

    private Rs2TileItemModel findNearestLoot(TrainingStage stage) {
        if (stage == null || stage.lootNames == null || stage.lootNames.length == 0) {
            return null;
        }

        return Microbot.getRs2TileItemCache().query()
                .fromWorldView()
                .where(item -> item != null)
                .where(item -> !item.isDespawned())
                .where(Rs2TileItemModel::isLootAble)
                .where(Rs2TileItemModel::isOwned)
                .where(this::canStoreLoot)
                .where(item -> this.matchesConfiguredLootName(stage.lootNames, item.getName()))
                .within(LOOT_RADIUS)
                .nearestOnClientThread(LOOT_RADIUS);
    }

    private boolean matchesConfiguredLootName(String[] lootNames, String itemName) {
        for (String lootName : lootNames) {
            if (lootName != null && lootName.equalsIgnoreCase(itemName)) {
                return true;
            }
        }
        return false;
    }

    private boolean canStoreLoot(Rs2TileItemModel item) {
        if (Rs2Inventory.emptySlotCount() > 0) {
            return true;
        }
        return item.isStackable() && Rs2Inventory.hasItem(item.getId());
    }

    private boolean ensureInTargetArea(CombatAreas targetArea) {
        WorldPoint playerLocation = Rs2Player.getWorldLocation();
        if (isPlayerInsideCombatArea(playerLocation, targetArea)) {
            // Release the core route as soon as the attack area is reached. Leaving the old
            // route alive was visible in the log and delayed target acquisition while the
            // player kept following the final route clicks.
            Rs2Walker.clearWalkingRoute("ksp_account_builder_melee_reached_area");
            return true;
        }
        if (this.handleHillGiantDungeonEntry(targetArea)) {
            return false;
        }
        if (targetArea == CombatAreas.CHICKENS && this.openChickenRouteGateIfNeeded()) {
            return false;
        }
        if (Rs2Player.isMoving()) {
            return false;
        }
        this.setStatus("Walking to " + targetArea.getDisplayName());
        if (Rs2Walker.walkUntil((this.resolveWalkTarget(targetArea)), 2, () -> { WorldPoint point = Rs2Player.getWorldLocation(); return this.isPlayerInsideCombatArea(point, targetArea); })) {
            this.lastWebWalkAtMs = System.currentTimeMillis();
            this.lastWalkTarget = null;
            this.debug("Requested melee area walk | player={} area={}",
                    Rs2Player.getWorldLocation(),
                    targetArea.getDisplayName());
        }
        return false;
    }

    private boolean handleHillGiantDungeonEntry(CombatAreas targetArea) {
        WorldPoint player = Rs2Player.getWorldLocation();
        if (targetArea != CombatAreas.HILL_GIANTS || player == null) return false;

        if (player.getY() > 5000) {
            return false;
        }


        if (player.distanceTo(EDGEVILLE_TRAPDOOR) > EDGEVILLE_TRAPDOOR_INTERACTION_DISTANCE) {
            setStatus("Walking to Edgeville dungeon");
            Rs2Walker.walkTo(EDGEVILLE_TRAPDOOR, 2);
            return true;
        }

        TileObject trapdoor = net.runelite.client.plugins.microbot.Microbot.getRs2TileObjectCache().getStream()
                .filter(o -> o.getId() == EDGEVILLE_TRAPDOOR_OPEN_ID && o.getTileObject().getWorldLocation().distanceTo(EDGEVILLE_TRAPDOOR) <= EDGEVILLE_TRAPDOOR_INTERACTION_DISTANCE)
                .min(java.util.Comparator.comparingInt(o -> o.getTileObject().getWorldLocation().distanceTo(EDGEVILLE_TRAPDOOR)))
                .map(Rs2TileObjectModel::getTileObject).orElse(null);
        if (trapdoor != null && new Rs2TileObjectModel(trapdoor).hasActionContaining("Climb-down")) {
            setStatus("Entering Edgeville dungeon");
            if (isWorldActionPending("trapdoor-climb")) return true;
            if (new Rs2TileObjectModel(trapdoor).click("Climb-down")) markWorldAction("trapdoor-climb");
            return true;
        }

        trapdoor = net.runelite.client.plugins.microbot.Microbot.getRs2TileObjectCache().getStream()
                .filter(o -> o.getId() == EDGEVILLE_TRAPDOOR_CLOSED_ID && o.getTileObject().getWorldLocation().distanceTo(EDGEVILLE_TRAPDOOR) <= EDGEVILLE_TRAPDOOR_INTERACTION_DISTANCE)
                .min(java.util.Comparator.comparingInt(o -> o.getTileObject().getWorldLocation().distanceTo(EDGEVILLE_TRAPDOOR)))
                .map(Rs2TileObjectModel::getTileObject).orElse(null);
        if (trapdoor != null && new Rs2TileObjectModel(trapdoor).hasActionContaining("Open")) {
            setStatus("Opening Edgeville trapdoor");
            if (!isWorldActionPending("trapdoor-open")
                    && new Rs2TileObjectModel(trapdoor).click("Open")) {
                markWorldAction("trapdoor-open");
            }
        }
        return true;
    }

    private boolean isPlayerInsideCombatArea(WorldPoint location, CombatAreas area) {
        if (location == null || area == null || !area.contains(location)) {
            return false;
        }

        return area != CombatAreas.CHICKENS
                || location.distanceTo(CHICKEN_WALK_TARGET) <= CHICKEN_COMBAT_RADIUS;
    }

    private WorldPoint resolveWalkTarget(CombatAreas targetArea) {
        if (targetArea == CombatAreas.CHICKENS) {
            return CHICKEN_WALK_TARGET;
        }
        if (targetArea == CombatAreas.HILL_GIANTS) {
            return HILL_GIANT_WALK_TARGET;
        }
        return targetArea.getRandomPoint();
    }

    private boolean openChickenRouteGateIfNeeded() {
        WorldPoint player = Rs2Player.getWorldLocation();
        if (player == null
                || player.getPlane() != CHICKEN_GATE_EAST.getPlane()
                || player.getY() <= CHICKEN_GATE_EAST.getY()
                || player.distanceTo(CHICKEN_GATE_EAST) > CHICKEN_GATE_INTERACTION_DISTANCE) {
            return false;
        }

        TileObject gate = net.runelite.client.plugins.microbot.Microbot.getRs2TileObjectCache().getStream()
                .filter(o -> o.getId() == CHICKEN_GATE_EAST_ID && o.getTileObject().getWorldLocation().distanceTo(CHICKEN_GATE_EAST) <= CHICKEN_GATE_INTERACTION_DISTANCE)
                .min(java.util.Comparator.comparingInt(o -> o.getTileObject().getWorldLocation().distanceTo(CHICKEN_GATE_EAST)))
                .map(Rs2TileObjectModel::getTileObject).orElse(null);
        if (gate == null) {
            gate = net.runelite.client.plugins.microbot.Microbot.getRs2TileObjectCache().getStream()
                .filter(o -> o.getId() == CHICKEN_GATE_WEST_ID && o.getTileObject().getWorldLocation().distanceTo(CHICKEN_GATE_WEST) <= CHICKEN_GATE_INTERACTION_DISTANCE)
                .min(java.util.Comparator.comparingInt(o -> o.getTileObject().getWorldLocation().distanceTo(CHICKEN_GATE_WEST)))
                .map(Rs2TileObjectModel::getTileObject).orElse(null);
        }

        if (gate == null || !new Rs2TileObjectModel(gate).hasActionContaining("Open")) return false;

        setStatus("Opening gate to chickens");
        if (isWorldActionPending("chicken-gate")) return true;
        if (new Rs2TileObjectModel(gate).click("Open")) markWorldAction("chicken-gate");
        return true;
    }

    private void attackTarget(TrainingStage stage) {
        Player localPlayer = Microbot.getClient().getLocalPlayer();
        Actor currentInteracting = Rs2Player.getInteracting();
        WorldPoint playerLocation = Rs2Player.getWorldLocation();
        if (stage == null || localPlayer == null || playerLocation == null) {
            return;
        }

        if (!isPlayerInsideCombatArea(playerLocation, stage.area)) {
            this.setStatus("Walking to " + stage.area.getDisplayName());
            this.debug("Blocked attack outside combat area | area={} player={} walkTarget={}",
                    stage.area.getDisplayName(), playerLocation, resolveWalkTarget(stage.area));
            return;
        }

        if (isAttackDispatchPending() || hasRecentWarriorCombatXp(stage)) return;

        Rs2NpcModel currentAttacker = findNpcAttackingPlayer(localPlayer, playerLocation, stage);
        if (currentAttacker != null) {
            // An NPC targeting us does not mean we have attacked it.
            // Retaliate once; pending attack dispatch prevents repeat clicks.
            if (!Rs2Player.isInteracting() && !Rs2Player.isAnimating()) {
                this.setStatus("Retaliating against " + currentAttacker.getName());
                if (currentAttacker.click("Attack")) {
                    pendingAttackAtMs = System.currentTimeMillis();
                    pendingAttackNpcIndex = currentAttacker.getIndex();
                }
                return;
            }
            this.setStatus("Fighting " + currentAttacker.getName());
            if (this.debugLogging) {
                KspTaskDebug.throttled(log, true, "Melee", "already-under-attack", 3_000L,
                        "Skipping new target; player is actively fighting attacker | attacker={} id={} loc={} playerInteracting={} animating={}",
                        currentAttacker.getName(),
                        currentAttacker.getId(),
                        currentAttacker.getWorldLocation(),
                        currentInteracting,
                        Rs2Player.isAnimating());
            }
            return;
        }

        if (Rs2Player.isInCombat() || Rs2Player.isInteracting() || shouldBlockAttackForLoot(stage)) {
            return;
        }

        String primaryName = stage.primaryNpc.getDisplayName();
        String secondaryName = stage.secondaryNpc == null ? null : stage.secondaryNpc.getDisplayName();

        // Read the live NPC list from the player's current WorldView rather
        // than reusing cached NPC models after a despawn/replacement.
        Rs2NpcModel target = KspLiveScene.nearestNpcModel(playerLocation, 40,
                npc -> npc != null && npc.getCombatLevel() > 0 && !npc.isDead()
                        && npc.getName() != null
                        && (npc.getName().equalsIgnoreCase(primaryName)
                            || (secondaryName != null && npc.getName().equalsIgnoreCase(secondaryName)))
                        && this.isNpcInTargetArea(npc, stage)
                        && this.canAttackNpc(npc, localPlayer));

        if (target == null) {
            this.setStatus("Waiting for " + primaryName);
            if (this.debugLogging) {
                KspTaskDebug.throttled(log, true, "Melee", "no-target", 3_000L,
                        "no attack target found | primary={} secondary={} player={} area={}",
                        primaryName,
                        secondaryName == null ? "none" : secondaryName,
                        playerLocation,
                        stage.area.getDisplayName());
            }
            return;
        }
        if (Objects.equals(currentInteracting, target.getNpc()) && Rs2Player.isAnimating()) {
            this.setStatus("Fighting " + target.getName());
            return;
        }
        if (!this.canAttackNpc(target, localPlayer)) {
            this.setStatus("Waiting for an available " + primaryName);
            this.debug(
                    "Skipped claimed npc before attack | target={} id={} interacting={} healthRatio={}",
                    target.getName(),
                    target.getId(),
                    target.getInteracting(),
                    target.getHealthRatio());
            return;
        }

        currentAttacker = findNpcAttackingPlayer(localPlayer, playerLocation, stage);
        if (isActivelyFighting(stage)) {
            this.setStatus("Fighting " + (currentAttacker != null
                    ? currentAttacker.getName()
                    : primaryName));
            this.debug(
                    "Cancelled npc attack because combat started before click | selectedTarget={} attacker={} playerInteracting={}",
                    target.getName(),
                    currentAttacker != null ? currentAttacker.getName() : "unknown",
                    Rs2Player.getInteracting());
            return;
        }

        this.setStatus("Attacking " + target.getName());
        this.debug("Attempting npc attack | target={} id={} loc={} combatLevel={} reachable={} player={} distance={} targetInteracting={}",
                target.getName(),
                target.getId(),
                target.getWorldLocation(),
                target.getCombatLevel(),
                target.isReachable(),
                playerLocation,
                playerLocation.distanceTo(target.getWorldLocation()),
                target.getInteracting());
        if (target.click("Attack")) {
            pendingAttackAtMs = System.currentTimeMillis();
            pendingAttackNpcIndex = target.getIndex();
        }
    }

    private boolean isAttackDispatchPending() {
        if (pendingAttackAtMs == 0L) return false;

        if (Rs2Player.isMoving() || Rs2Player.isAnimating() || Rs2Player.isInteracting()) {
            // Movement, the attack animation and active combat acknowledge the
            // dispatched click; they do not mean another Attack is required.
            // Keep the dispatch pending until combat settles instead of
            // clearing it on the first movement tick and allowing repeat clicks.
            return true;
        }

        if (System.currentTimeMillis() - pendingAttackAtMs < ACTION_DISPATCH_TIMEOUT_MS) return true;

        pendingAttackAtMs = 0L;
        pendingAttackNpcIndex = -1;
        return false;
    }

    private boolean isWorldActionPending(String action) {
        if (pendingWorldActionAtMs == 0L || pendingWorldAction == null) return false;
        if (!pendingWorldAction.equals(action)) return false;
        if (Rs2Player.isMoving() || Rs2Player.isAnimating() || Rs2Player.isInteracting()) return true;
        if (System.currentTimeMillis() - pendingWorldActionAtMs < ACTION_DISPATCH_TIMEOUT_MS) return true;
        pendingWorldActionAtMs = 0L;
        pendingWorldAction = null;
        return false;
    }

    private void markWorldAction(String action) {
        pendingWorldAction = action;
        pendingWorldActionAtMs = System.currentTimeMillis();
    }

    private boolean isBankInventoryActionPending() {
        if (pendingBankActionAtMs == 0L) return false;
        boolean itemChanged = pendingBankItem != null
                && Rs2Inventory.count(pendingBankItem, true) != pendingBankItemBefore;
        if (itemChanged || Rs2Inventory.emptySlotCount() != pendingBankInventoryCount
                || System.currentTimeMillis() - pendingBankActionAtMs >= ACTION_DISPATCH_TIMEOUT_MS) {
            pendingBankActionAtMs = 0L;
            pendingBankInventoryCount = -1;
            pendingBankItem = null;
            pendingBankItemBefore = -1;
            return false;
        }
        return true;
    }

    private void markBankInventoryAction(int beforeEmptySlots) {
        markBankInventoryAction(beforeEmptySlots, null, -1);
    }

    private void markBankInventoryAction(int beforeEmptySlots, String item, int beforeCount) {
        pendingBankInventoryCount = beforeEmptySlots;
        pendingBankItem = item;
        pendingBankItemBefore = beforeCount;
        pendingBankActionAtMs = System.currentTimeMillis();
    }

    private boolean isNpcInTargetArea(Rs2NpcModel npc, TrainingStage stage) {
        return npc != null
                && stage != null
                && this.isLocationInTargetArea(npc.getWorldLocation(), stage);
    }

    private boolean isLocationInTargetArea(WorldPoint location, TrainingStage stage) {
        if (location == null || stage == null || !stage.area.contains(location)) {
            return false;
        }

        return stage.area != CombatAreas.CHICKENS
                || location.distanceTo(CHICKEN_WALK_TARGET) <= CHICKEN_COMBAT_RADIUS;
    }

    private boolean canAttackNpc(Rs2NpcModel npc, Player localPlayer) {
        if (npc == null || localPlayer == null) {
            return false;
        }

        if (npc.isInteractingWithPlayer()) return true;
        if (npc.isInteracting()) return false;
        return npc.getHealthRatio() < 0;
    }

    private boolean isActivelyFighting() {
        return isActivelyFighting(resolveTrainingStage());
    }

    private void updateWarriorCombatXp(TrainingStage stage) {
        if (stage == null || stage.primaryNpc != NPC.AL_KHARID_WARRIOR) {
            lastWarriorCombatXp = -1;
            lastWarriorCombatXpAtMs = 0L;
            return;
        }
        // These skills cover all melee attack styles and Constitution XP.
        // Experience is an additional signal, never a replacement for NPC,
        // animation, interaction or combat-state checks.
        int totalXp = Microbot.getClient().getSkillExperience(Skill.ATTACK)
                + Microbot.getClient().getSkillExperience(Skill.STRENGTH)
                + Microbot.getClient().getSkillExperience(Skill.DEFENCE)
                + Microbot.getClient().getSkillExperience(Skill.HITPOINTS);
        if (lastWarriorCombatXp >= 0 && totalXp > lastWarriorCombatXp) {
            lastWarriorCombatXpAtMs = System.currentTimeMillis();
            KspTaskDebug.throttled(log, debugLogging, "Melee", "warrior-xp", 2_000L,
                    "Al Kharid warrior combat XP confirmed | delta={} previous={} current={}",
                    totalXp - lastWarriorCombatXp, lastWarriorCombatXp, totalXp);
        }
        lastWarriorCombatXp = totalXp;
    }

    private boolean hasRecentWarriorCombatXp(TrainingStage stage) {
        return stage != null && stage.primaryNpc == NPC.AL_KHARID_WARRIOR
                && lastWarriorCombatXpAtMs > 0L
                && System.currentTimeMillis() - lastWarriorCombatXpAtMs < 3_000L
                && isPlayerInsideCombatArea(Rs2Player.getWorldLocation(), stage.area);
    }

    private boolean isActivelyFighting(TrainingStage stage) {
        if (hasRecentWarriorCombatXp(stage)) return true;
        WorldPoint playerLocation = Rs2Player.getWorldLocation();
        Actor interacting = Rs2Player.getInteracting();
        if (interacting != null
                && playerLocation != null
                && isActiveCombatLocation(interacting.getWorldLocation(), stage)
                && !this.isIgnoredCombatNpc(interacting.getName())
                && interacting.getCombatLevel() > 0
                && interacting.getHealthRatio() != 0) {
            return true;
        }

        Player localPlayer = Microbot.getClient().getLocalPlayer();
        if (localPlayer == null || playerLocation == null) {
            return false;
        }

        return ((Rs2Player.isInteracting() || Rs2Player.isAnimating())
                && findNpcAttackingPlayer(localPlayer, playerLocation, stage) != null)
                || (Rs2Combat.inCombat()
                    && stage.area.contains(playerLocation)
                    && (Rs2Player.isAnimating() || Rs2Player.isInteracting()));
    }

    private boolean isActiveCombatLocation(WorldPoint location, TrainingStage stage) {
        if (location == null || stage == null) {
            return false;
        }

        return this.isLocationInTargetArea(location, stage);
    }

    private Rs2NpcModel findNpcAttackingPlayer(Player localPlayer, WorldPoint playerLocation) {
        return findNpcAttackingPlayer(localPlayer, playerLocation, resolveTrainingStage());
    }

    private Rs2NpcModel findNpcAttackingPlayer(Player localPlayer, WorldPoint playerLocation, TrainingStage stage) {
        if (localPlayer == null || playerLocation == null) {
            return null;
        }

        return KspLiveScene.nearestNpcModel(playerLocation, 40,
                npc -> npc != null
                        && !npc.isDead()
                        && npc.getCombatLevel() > 0
                        && !this.isIgnoredCombatNpc(npc.getName())
                        && this.isActiveCombatLocation(npc.getWorldLocation(), stage)
                        && (Rs2Player.isInteracting()
                            || npc.getWorldLocation().distanceTo(playerLocation) <= PASSIVE_ATTACKER_MAX_DISTANCE)
                        && Objects.equals(npc.getInteracting(), localPlayer));
    }

    private boolean isIgnoredCombatNpc(String npcName) {
        return npcName != null
                && IGNORED_COMBAT_NPC_NAMES.contains(npcName.trim().toLowerCase(Locale.ENGLISH));
    }

    private boolean ensureBalancedAttackStyle() {
        int attack = getSkillLevel(Skill.ATTACK);
        int strength = getSkillLevel(Skill.STRENGTH);
        int defence = getSkillLevel(Skill.DEFENCE);

        Skill targetSkill;
        WidgetInfo widget;
        int index;

        if (attack <= strength && attack <= defence) {
            targetSkill = Skill.ATTACK; widget = WidgetInfo.COMBAT_STYLE_ONE; index = 0;
        } else if (strength <= attack && strength <= defence) {
            targetSkill = Skill.STRENGTH; widget = WidgetInfo.COMBAT_STYLE_TWO; index = 1;
        } else {
            targetSkill = Skill.DEFENCE; widget = WidgetInfo.COMBAT_STYLE_FOUR; index = 3;
        }

        if (Microbot.getVarbitPlayerValue(43) == index) {
            setStatus("Training " + targetSkill.getName().toLowerCase(Locale.ENGLISH));
            return false;
        }

        if (Rs2Tab.getCurrentTab() != InterfaceTab.COMBAT) {
            Rs2Tab.switchToCombatOptionsTab();
            return true;
        }

        setStatus("Switching combat style to " + targetSkill.getName().toLowerCase(Locale.ENGLISH));
        Rs2Combat.setAttackStyle(widget);
        return true;
    }

    private GearPlan buildGearPlan() {
        int attackLevel = this.getSkillLevel(Skill.ATTACK);
        int defenceLevel = this.getSkillLevel(Skill.DEFENCE);

        Buy.MeleeGearPlan buyPlan = Buy.buildMeleeGearPlan(
                attackLevel,
                defenceLevel,
                this.isDragonSlayerCompleted(),
                this::hasItemAnywhere
        );

        return new GearPlan(buyPlan.getDesiredItems());
    }

    private String getBestOwnedWeaponUpToCurrentLevel() {
        int attackLevel = this.getSkillLevel(Skill.ATTACK);
        Weapons best = null;
        for (Weapons weapon : Weapons.values()) {
            if (attackLevel < weapon.getRequiredAttackLevel()
                    || !this.hasWeaponEquippedOrInInventory(weapon.getDisplayName())) {
                continue;
            }
            if (best == null
                    || weapon.getRequiredAttackLevel() > best.getRequiredAttackLevel()
                    || (weapon.getRequiredAttackLevel() == best.getRequiredAttackLevel()
                        && weapon.ordinal() > best.ordinal())) {
                best = weapon;
            }
        }
        return best == null ? null : best.getDisplayName();
    }

    /**
     * Check gear only when the player genuinely lacks a usable weapon AND
     * the previously observed bank inventory contains a usable replacement.
     * No bank visit is needed solely to inspect optional armour upgrades.
     */
    private boolean shouldVisitBankForMissingWeapon() {
        boolean usableWeaponPresent = this.hasCurrentTaskWeaponEquippedOrInInventory();
        if (usableWeaponPresent) return false;

        int attackLevel = this.getSkillLevel(Skill.ATTACK);
        boolean bankWeaponKnown = false;
        for (Weapons weapon : Weapons.values()) {
            if (attackLevel >= weapon.getRequiredAttackLevel()
                    && Rs2Bank.count(weapon.getDisplayName()) > 0) {
                bankWeaponKnown = true;
                break;
            }
        }
        return MeleeBankPolicy.needsOptionalGearBank(usableWeaponPresent, bankWeaponKnown);
    }

    private boolean hasCurrentTaskWeaponEquippedOrInInventory() {
        return this.getBestOwnedWeaponUpToCurrentLevel() != null;
    }

    private boolean hasWeaponEquippedOrInInventory(String itemName) {
        return itemName != null && (Rs2Equipment.isWearing(itemName) || Rs2Inventory.hasItem(itemName));
    }

    private boolean isDragonSlayerCompleted() {
        return Rs2Player.getQuestState(Quest.DRAGON_SLAYER_I) == QuestState.FINISHED;
    }

    private boolean hasInventoryEquipmentToEquip() {
        return this.buildGearPlan().desiredItems.stream()
                .anyMatch(item -> item != null && Rs2Inventory.hasItem(item) && !Rs2Equipment.isWearing(item));
    }

    private boolean hasMeleeSetupItemsInInventory(GearPlan gearPlan) {
        if (gearPlan != null && gearPlan.desiredItems.stream()
                .anyMatch(item -> item != null && Rs2Inventory.hasItem(item))) {
            return true;
        }

        return this.getFoodCountInInventory() > 0;
    }

    private boolean hasSellListItemInInventory() {
        return Arrays.stream(SellList.values())
                .anyMatch(item -> Rs2Inventory.hasItem(item.getDisplayName())
                        || Rs2Inventory.hasItem(item.getDisplayName(), true));
    }

    public boolean hasPendingSellHandoff() {
        return this.pendingSellHandoff;
    }

    public void clearPendingSellHandoff() {
        this.pendingSellHandoff = false;
    }

    private boolean hasItemAnywhere(String itemName) {
        return itemName != null && (Rs2Equipment.isWearing(itemName)
                || Rs2Inventory.hasItem(itemName)
                || Rs2Inventory.hasItem(itemName, true)
                || Rs2Bank.count(itemName) > 0);
    }

    private Food getBestFoodInInventory() {
        return Buy.getBestMeleeFoodInInventory();
    }

    private Food getBestFoodAvailableInBank() {
        return Buy.getBestMeleeFoodAvailableInBank();
    }

    private int getFoodCountInInventory() {
        return Buy.getMeleeFoodCountInInventory();
    }

    private boolean shouldBankForNoFood(TrainingStage stage) {
        Food bankFood = this.getBestFoodAvailableInBank();
        if (!requiresCombatFood(stage) && bankFood == null) {
            return false;
        }

        if (requiresCombatFood(stage)) {
            return true;
        }

        if (!Rs2Inventory.isEmpty()) {
            return true;
        }
        if (stage != null && !stage.area.contains(Rs2Player.getWorldLocation())) {
            return bankFood != null;
        }
        int currentHp = Microbot.getClient().getBoostedSkillLevel(Skill.HITPOINTS);
        int maxHp = Microbot.getClient().getRealSkillLevel(Skill.HITPOINTS);
        return bankFood != null && this.shouldHealNow(currentHp, maxHp);
    }

    private boolean requiresCombatFood(TrainingStage stage) {
        if (stage == null) {
            return false;
        }

        return stage.primaryNpc != NPC.CHICKEN;
    }

    private boolean shouldHealNow(int currentHp, int maxHp) {
        int healThreshold = (maxHp * 2) / 3;
        return currentHp <= healThreshold;
    }

    private int projectedFreeSlotsAfterBury() {
        int emptySlots = Rs2Inventory.emptySlotCount();
        List<Rs2ItemModel> bones = Rs2Inventory.getBones();
        return emptySlots + (bones == null ? 0 : bones.size());
    }

    private int getSkillLevel(Skill skill) {
        return Microbot.getClient().getRealSkillLevel(skill);
    }

    public CombatAreas getTargetArea() {
        return this.resolveTrainingStage().area;
    }

    public void shutdown() {
        ++this.runGeneration;
        this.lastWebWalkAtMs = 0L;
        this.lastWalkTarget = null;
        this.pendingAttackAtMs = 0L;
        this.pendingAttackNpcIndex = -1;
        this.pendingWorldActionAtMs = 0L;
        this.pendingWorldAction = null;
        this.pendingBankActionAtMs = 0L;
        this.pendingBankInventoryCount = -1;
        this.pendingBankItem = null;
        this.pendingBankItemBefore = -1;
        this.pendingEquipItem = null;
        this.pendingEquipAtMs = 0L;
        this.pendingEquipAttempts = 0;
        this.equipFailureItem = null;
        this.gearCheckedAtBank = false;
        this.bankingInventoryPrepared = false;
        this.lastWarriorCombatXpAtMs = 0L;
        this.lastWarriorCombatXp = -1;
        this.clearPendingLoot();
        this.clearPendingBury();
        this.state = CombatState.PREPARING;
        this.status = "Idle";
        super.shutdown();
    }

    private boolean isExpectedCancellation(Throwable throwable) {
        Throwable current = throwable;
        while (current != null) {
            if (current instanceof InterruptedException) return true;
            current = current.getCause();
        }
        return Thread.currentThread().isInterrupted();
    }

    private void debug(String message, Object ... args) {
        if (this.debugLogging) {
            KspTaskDebug.info(log, true, "Melee", message, args);
        }
    }

    private void setStatus(String status) {
        this.status = status;
        Microbot.status = status;
    }

    public String getStatus() {
        return this.status;
    }

    public CombatState getState() {
        return this.state;
    }

    private static class GearPlan {
        private final List<String> desiredItems;

        public GearPlan(List<String> desiredItems) {
            this.desiredItems = desiredItems;
        }
    }

    private static class TrainingStage {
        private final CombatAreas area;
        private final NPC primaryNpc;
        private final NPC secondaryNpc;
        private final String[] lootNames;

        public TrainingStage(CombatAreas area, NPC primaryNpc, NPC secondaryNpc, String[] lootNames) {
            this.area = area;
            this.primaryNpc = primaryNpc;
            this.secondaryNpc = secondaryNpc;
            this.lootNames = lootNames;
        }
    }
}
