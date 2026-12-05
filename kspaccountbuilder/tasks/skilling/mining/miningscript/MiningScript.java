package net.runelite.client.plugins.microbot.kspaccountbuilder.tasks.skilling.mining.miningscript;

import net.runelite.client.plugins.microbot.kspaccountbuilder.KspAccountBuilderPauseGate;
import net.runelite.client.plugins.microbot.kspaccountbuilder.KspManagedScript;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import javax.inject.Singleton;

import net.runelite.api.ObjectComposition;
import net.runelite.api.ObjectID;
import net.runelite.api.Skill;
import net.runelite.api.TileObject;
import net.runelite.api.coords.WorldArea;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.Script;
import net.runelite.client.plugins.microbot.api.tileobject.models.Rs2TileObjectModel;
import net.runelite.client.plugins.microbot.globval.enums.InterfaceTab;
import net.runelite.client.plugins.microbot.kspaccountbuilder.KspBankMode;
import net.runelite.client.plugins.microbot.kspaccountbuilder.KspEquipmentActionGuard;
import net.runelite.client.plugins.microbot.kspaccountbuilder.KspTaskDebug;

import net.runelite.client.plugins.microbot.kspaccountbuilder.ksputil.KspBankWidgetHelper;
import net.runelite.client.plugins.microbot.kspaccountbuilder.ksputil.KspLiveScene;
import net.runelite.client.plugins.microbot.api.tileobject.models.Rs2TileObjectModel;
import net.runelite.client.plugins.microbot.kspaccountbuilder.tasks.skilling.mining.areas.Areas;
import net.runelite.client.plugins.microbot.kspaccountbuilder.tasks.skilling.mining.equiplevels.PickaxeEquip;
import net.runelite.client.plugins.microbot.kspaccountbuilder.tasks.skilling.mining.levelreqmining.MiningReq;
import net.runelite.client.plugins.microbot.kspaccountbuilder.tasks.skilling.mining.rocklevel.RockLevel;
import net.runelite.client.plugins.microbot.kspaccountbuilder.tasks.skilling.selling.buyscript.Buy;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.depositbox.Rs2DepositBox;
import net.runelite.client.plugins.microbot.util.equipment.Rs2Equipment;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.misc.Rs2UiHelper;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.tabs.Rs2Tab;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Singleton
public class MiningScript extends KspManagedScript
{
    private static final Logger log = LoggerFactory.getLogger(MiningScript.class);

    private static final int LOOP_DELAY_MS = 100;
    private static final int WEB_WALK_COOLDOWN_MS = 1_000;
    private static final int OBJECT_INTERACTION_COOLDOWN_MS = 100;
    private static final int OBJECT_INTERACTION_START_TIMEOUT_MS = 1_500;
    private static final long BANK_ACTION_COOLDOWN_MS = 500L;
    private static final long BANK_INVENTORY_ACTION_TIMEOUT_MS = 1_500L;
    private static final int ROCK_SEARCH_PADDING_TILES = 8;
    private static final int OUT_OF_AREA_ROCK_FALLBACK_RADIUS = 4;
    private static final String BANK_WALK_KEY = "Mining:bank";
    private static final String DEPOSIT_BOX_WALK_KEY = "Mining:port-sarim-deposit-box";
    private static final WorldPoint PORT_SARIM_DEPOSIT_TILE = new WorldPoint(3045, 3234, 0);
    private static final int PORT_SARIM_DEPOSIT_OBJECT_ID = 26254;
    private static final long DEPOSIT_BOX_RETRY_MS = 2_000L;
    private static final int DEPOSIT_BOX_MAX_ATTEMPTS = 5;
    private static final int MUGGER_COMBAT_LEVEL = 6;
    private static final int RAT_COMBAT_LEVEL = 6;
    private static final int SILVER_SAFE_COMBAT_LEVEL = (MUGGER_COMBAT_LEVEL * 2) + 1;
    private static final int IRON_SAFE_COMBAT_LEVEL = (RAT_COMBAT_LEVEL * 2) + 1;
    private static final String COPPER_ORE_NAME = Buy.COPPER_ORE_NAME;
    private static final String TIN_ORE_NAME = Buy.TIN_ORE_NAME;
    private static final int[] COPPER_ROCK_IDS = {
            ObjectID.COPPER_ROCKS,
            ObjectID.COPPER_ROCKS_10943,
            ObjectID.COPPER_ROCKS_11161,
            ObjectID.COPPER_ROCKS_37944
    };
    private static final int[] TIN_ROCK_IDS = {
            ObjectID.TIN_ROCKS,
            ObjectID.TIN_ROCKS_11360,
            ObjectID.TIN_ROCKS_11361,
            ObjectID.TIN_ROCKS_37945
    };
    private static final int[] IRON_ROCK_IDS = {
            ObjectID.IRON_ROCKS,
            ObjectID.IRON_ROCKS_11365,
            ObjectID.IRON_ROCKS_36203,
            ObjectID.IRON_ROCKS_42833
    };
    private static final int[] SILVER_ROCK_IDS = {
            ObjectID.SILVER_ROCKS,
            ObjectID.SILVER_ROCKS_11369,
            ObjectID.SILVER_ROCKS_36205
    };
    private static final int[] COAL_ROCK_IDS = {
            ObjectID.COAL_ROCKS,
            ObjectID.COAL_ROCKS_11366,
            ObjectID.COAL_ROCKS_11367,
            ObjectID.COAL_ROCKS_36204
    };
    private static final int[] GOLD_ROCK_IDS = {
            ObjectID.GOLD_ROCKS,
            ObjectID.GOLD_ROCKS_11371,
            ObjectID.GOLD_ROCKS_36206
    };

    private static final List<String> PICKAXE_NAMES = Buy.PICKAXE_NAME_LIST;

    private Areas targetArea = Areas.TIN_COPPER_VARROCK_EAST;
    private Areas selectedTinCopperArea = Areas.TIN_COPPER_VARROCK_EAST;
    private Areas selectedIronArea = Areas.IRON_VARROCK_EAST;
    private Areas selectedCoalArea = Areas.COAL_BARBARIAN_VILLAGE;
    private Areas selectedGoldArea = Areas.GOLD_RIMMINGTON;
    private Areas selectedMithrilArea = Areas.MITHRIL_DWARVEN_MINE;
    private Areas selectedAdamantArea = Areas.ADAMANT_DWARVEN_MINE;
    // A logout break restarts the child script. Preserve the session's
    // randomly selected areas instead of rerolling them on every resume.
    private boolean miningAreasInitialized;

    private boolean startingTargetRockInitialized;
    private int initializedSelectionBand = -1;
    private RockLevel randomMidTierRock;
    private boolean debugLogging;
    private boolean progressiveMining = true;
    private boolean walkingToTargetArea;

    private long lastWebWalkAtMs;
    private long lastObjectInteractionAtMs;
    private long pendingObjectInteractionAtMs;
    private long lastUnavailableRockAtMs;
    private long lastUnavailableRockReportAtMs;
    private long lastUnderAttackAtMs;
    private long lastBankActionAtMs;
    private long lastDepositBoxAttemptAtMs;
    private int failedDepositBoxOpenAttempts;
    private boolean useBankInsteadOfDepositBox;
    private long pendingBankInventoryActionAtMs;
    private int pendingBankInventoryEmptySlots = -1;
    private final KspEquipmentActionGuard equipmentGuard = new KspEquipmentActionGuard();

    public void setDebugLogging(boolean debugLogging) { this.debugLogging = debugLogging; }

    public void setProgressiveMining(boolean progressiveMining) { this.progressiveMining = progressiveMining; }

    public boolean run(Areas area)
    {
        shutdown();

        if (!miningAreasInitialized)
        {
            this.selectedTinCopperArea = Areas.randomTinCopperArea();
            this.selectedIronArea = Areas.randomIronArea();
            this.selectedCoalArea = Areas.randomCoalArea();
            this.selectedGoldArea = Areas.randomGoldArea();
            this.selectedMithrilArea = Areas.randomMithrilArea();
            this.selectedAdamantArea = Areas.randomAdamantArea();
            miningAreasInitialized = true;
            debug("Selected initial mining areas | tinCopper={} iron={} coal={} gold={} mithril={} adamant={}",
                    selectedTinCopperArea.getDisplayName(),
                    selectedIronArea.getDisplayName(),
                    selectedCoalArea.getDisplayName(),
                    selectedGoldArea.getDisplayName(),
                    selectedMithrilArea.getDisplayName(),
                    selectedAdamantArea.getDisplayName());
        }
        else
        {
            debug("Reusing mining areas after script restart | tinCopper={} iron={} coal={} gold={} mithril={} adamant={}",
                    selectedTinCopperArea.getDisplayName(),
                    selectedIronArea.getDisplayName(),
                    selectedCoalArea.getDisplayName(),
                    selectedGoldArea.getDisplayName(),
                    selectedMithrilArea.getDisplayName(),
                    selectedAdamantArea.getDisplayName());
        }
        this.targetArea = progressiveMining ? selectedTinCopperArea : area;
        this.startingTargetRockInitialized = false;
        this.randomMidTierRock = null;

        lastUnavailableRockAtMs = 0L;
        lastUnavailableRockReportAtMs = 0L;
        mainScheduledFuture = scheduledExecutorService.scheduleWithFixedDelay(() ->
        {
            if (KspAccountBuilderPauseGate.isPaused() || !super.run() || !Microbot.isLoggedIn())
            {
                return;
            }

            int miningLevel = Microbot.getClient().getRealSkillLevel(Skill.MINING);
            int attackLevel = Microbot.getClient().getRealSkillLevel(Skill.ATTACK);

            initializeStartingTargetRock(miningLevel);

            Areas desiredArea = progressiveMining ? resolveTargetArea(miningLevel) : targetArea;

            if (desiredArea != targetArea)
            {
                targetArea = desiredArea;
                lastUnavailableRockAtMs = 0L;
                lastUnavailableRockReportAtMs = 0L;
                debug("Switching mining area to {} for mining level {}", targetArea.getDisplayName(), miningLevel);
            }

            RockLevel targetRock = targetArea.isTinCopperArea()
                    ? getStarterRockToMine()
                    : resolveTargetRock(miningLevel);
            KspTaskDebug.throttled(log, debugLogging, "Mining", "loop", 5_000L,
                    "loop | level={} attack={} area={} targetRock={} player={} moving={} animating={} interacting={} invFull={} bankOpen={}",
                    miningLevel,
                    attackLevel,
                    targetArea.getDisplayName(),
                    targetRock != null ? targetRock.getDisplayName() : "none",
                    Rs2Player.getWorldLocation(),
                    Rs2Player.isMoving(),
                    Rs2Player.isAnimating(),
                    Rs2Player.isInteracting(),
                    Rs2Inventory.isFull(),
                    Rs2Bank.isOpen());

            if (!Rs2Inventory.isFull())
            {
                failedDepositBoxOpenAttempts = 0;
                lastDepositBoxAttemptAtMs = 0L;
                useBankInsteadOfDepositBox = false;
            }

            if (Rs2Inventory.isFull())
            {
                debug("Inventory full; banking ores | player={} area={} pickaxeToKeep={}",
                        Rs2Player.getWorldLocation(),
                        targetArea.getDisplayName(),
                        resolveInventoryPickaxeToKeep(miningLevel));
                if (targetArea.isRimmingtonArea() && !useBankInsteadOfDepositBox)
                {
                    depositRimmingtonOresAtPortSarim(miningLevel);
                }
                else
                {
                    bankOresOnly(miningLevel);
                }
                return;
            }

            if (Rs2Bank.isOpen() && hasAnyPickaxeEquippedOrInInventory())
            {
                Microbot.status = "Closing bank";
                closeBankIfOpen();
                return;
            }

            if (!upgradePickaxe(miningLevel, attackLevel))
            {
                return;
            }

            if (!hasAnyPickaxeEquippedOrInInventory())
            {
                closeBankIfOpen();
                Microbot.status = "No pickaxe available";
                debug("No pickaxe available in inventory or equipment, waiting before proceeding");
                return;
            }

            if (targetArea == Areas.SILVER_VARROCK_WEST && !canMineSilverSafely())
            {
                Rs2Walker.clearWalkingRoute("ksp_account_builder_silver_mugger_guard");
                walkingToTargetArea = false;
                Microbot.status = "Waiting for Mugger to become passive";
                return;
            }

            if (targetArea == Areas.IRON_VARROCK_EAST && !canMineIronSafely())
            {
                Rs2Walker.clearWalkingRoute("ksp_account_builder_iron_rat_guard");
                walkingToTargetArea = false;
                Microbot.status = "Waiting for Rat to become passive";
                return;
            }

            if (!ensureInTargetArea())
            {
                return;
            }

            mineForCurrentLevel(miningLevel);

        }, 0L, LOOP_DELAY_MS, TimeUnit.MILLISECONDS);

        return true;
    }

    private boolean upgradePickaxe(int miningLevel, int attackLevel)
    {
        String target = resolveDesiredPickaxe(MiningReq.bestForMiningLevel(miningLevel));
        if (target == null) return true;

        String active = resolveBestOwnedPickaxeName(target);
        if (active == null)
        {
            if (!Rs2Bank.isOpen())
            {
                if (!ensureInventoryTabOpenFast() || !bankActionReady()) return false;
                if (Rs2Bank.openBank() || Rs2Bank.walkToBankAndUseBank()) markBankAction();
                return false;
            }

            active = resolveBestOwnedPickaxeName(target);
            if (active == null)
            {
                Microbot.status = "No usable pickaxe available";
                return false;
            }
        }

        MiningReq req = resolveMiningReq(active);
        boolean canEquip = req != null && canEquipDesiredPickaxe(req, attackLevel);

        if (!Rs2Equipment.isWearing(active) && !Rs2Inventory.hasItem(active))
        {
            if (!Rs2Bank.isOpen())
            {
                if (!ensureInventoryTabOpenFast() || !bankActionReady()) return false;
                if (Rs2Bank.openBank() || Rs2Bank.walkToBankAndUseBank()) markBankAction();
                return false;
            }

            if (KspBankWidgetHelper.closeBankTutorialOverlayIfOpen()) return false;
            if (!KspBankMode.ensureWithdrawAsItem() || !bankActionReady()) return false;

            if (bankInventoryActionPending()) return false;
            int before = Rs2Inventory.emptySlotCount();
            if (Rs2Bank.withdrawOne(active)) markBankInventoryAction(before);
            markBankAction();
            return false;
        }

        if (canEquip && Rs2Inventory.hasItem(active, true) && !Rs2Equipment.isWearing(active))
        {
            if (Rs2Bank.isOpen())
            {
                if (!bankActionReady()) return false;
                Rs2Bank.closeBank();
                markBankAction();
                return false;
            }
            KspEquipmentActionGuard.Decision decision = equipmentGuard.inspect(
                    active, false, System.currentTimeMillis());
            if (decision == KspEquipmentActionGuard.Decision.COOLDOWN)
            {
                Microbot.status = "Unable to equip pickaxe: " + active
                        + " (retrying after cooldown)";
                return false;
            }
            if (decision == KspEquipmentActionGuard.Decision.WAIT) return false;
            equipmentGuard.dispatched(active, System.currentTimeMillis());
            Rs2Inventory.wield(active);
            return false;
        }
        if (Rs2Equipment.isWearing(active)) equipmentGuard.inspect(active, true, System.currentTimeMillis());

        if (Rs2Bank.isOpen())
        {
            if (KspBankWidgetHelper.closeBankTutorialOverlayIfOpen()) return false;
            if (!bankActionReady()) return false;

            if (bankInventoryActionPending()) return false;
            if (depositOneOutdatedPickaxe(active)) {
                markBankAction();
                return false;
            }
            if (!hasOutdatedPickaxeInInventory(active)) Rs2Bank.closeBank();
            markBankAction();
            return false;
        }

        return Rs2Equipment.isWearing(active) || Rs2Inventory.hasItem(active);
    }

    private boolean depositOneOutdatedPickaxe(String desiredPickaxeName)
    {
        for (String pickaxeName : PICKAXE_NAMES)
        {
            if (pickaxeName.equalsIgnoreCase(desiredPickaxeName) || !Rs2Inventory.hasItem(pickaxeName)) continue;
            int before = Rs2Inventory.emptySlotCount();
            if (Rs2Bank.depositAll(pickaxeName)) {
                markBankInventoryAction(before);
                return true;
            }
        }
        return false;
    }

    private boolean hasOutdatedPickaxeInInventory(String desiredPickaxeName)
    {
        for (String pickaxeName : PICKAXE_NAMES)
        {
            if (!pickaxeName.equalsIgnoreCase(desiredPickaxeName) && Rs2Inventory.hasItem(pickaxeName))
            {
                return true;
            }
        }

        return false;
    }

    private String resolveDesiredPickaxe(MiningReq miningReq) { return miningReq != null ? miningReq.getDisplayName() : null; }

    private String resolveBestOwnedPickaxeName(String targetPickaxeName)
    {
        int targetIndex = PICKAXE_NAMES.indexOf(targetPickaxeName);

        if (targetIndex < 0)
        {
            return null;
        }

        for (int index = targetIndex; index >= 0; index--)
        {
            String pickaxeName = PICKAXE_NAMES.get(index);

            if (Rs2Equipment.isWearing(pickaxeName)
                    || Rs2Inventory.hasItem(pickaxeName)
                    || (Rs2Bank.isOpen() && Rs2Bank.count(pickaxeName) > 0))
            {
                return pickaxeName;
            }
        }

        return null;
    }

    private MiningReq resolveMiningReq(String pickaxeName)
    {
        if (pickaxeName == null)
        {
            return null;
        }

        return Arrays.stream(MiningReq.values())
                .filter(req -> pickaxeName.equalsIgnoreCase(req.getDisplayName()))
                .findFirst()
                .orElse(null);
    }

    private boolean canEquipDesiredPickaxe(MiningReq miningReq, int attackLevel)
    {
        PickaxeEquip equipRequirement = PickaxeEquip.valueOf(miningReq.name());
        return attackLevel >= equipRequirement.getRequiredAttackLevel();
    }

    private boolean ensureInTargetArea()
    {
        WorldPoint playerLocation = Rs2Player.getWorldLocation();

        if (playerLocation == null)
        {
            debug("Cannot walk to mining area; player location is null");
            return false;
        }

        WorldArea area = targetArea.toWorldArea();

        if (area.contains(playerLocation)
                || (targetArea == Areas.SILVER_VARROCK_WEST
                    && isAdjacentToMiningArea(playerLocation, targetArea)))
        {
            // At Varrock West Silver, rock collision can occupy the chosen
            // exact in-area destination. Mining from the adjacent reachable
            // tile is valid; insisting on exact arrival creates an endless
            // target-not-walkable loop after banking.
            clearTargetAreaWalkIfNeeded(area);
            return true;
        }

        if (isMiningInteractionPending())
        {
            Microbot.status = Rs2Player.isAnimating() ? "Mining" : "Moving to mining rock";
            return true;
        }

        Microbot.status = "Walking to " + targetArea.getDisplayName();

        if (Rs2Walker.walkUntil((targetArea == Areas.IRON_VARROCK_WEST ? new WorldPoint(3177, 3369, 0) : targetArea.getRandomPoint()), 3, () -> area.contains(Rs2Player.getWorldLocation())))
        {
            lastWebWalkAtMs = System.currentTimeMillis();
            walkingToTargetArea = true;
            debug("Requested mining area walk | player={} walkerTarget={} area={}",
                    playerLocation,
                    Rs2Walker.getCurrentTarget(),
                    targetArea.getDisplayName());
        }

        return false;
    }

    private boolean isAdjacentToMiningArea(WorldPoint player, Areas miningArea)
    {
        WorldPoint sw = miningArea.getSouthWest();
        WorldPoint ne = miningArea.getNorthEast();
        if (player.getPlane() != sw.getPlane()) return false;
        int dx = Math.max(0, Math.max(sw.getX() - player.getX(), player.getX() - ne.getX()));
        int dy = Math.max(0, Math.max(sw.getY() - player.getY(), player.getY() - ne.getY()));
        return Math.max(dx, dy) <= 1;
    }

    private void clearTargetAreaWalkIfNeeded(WorldArea area)
    {
        WorldPoint walkerTarget = Rs2Walker.getCurrentTarget();

        if (!walkingToTargetArea && (walkerTarget == null || !area.contains(walkerTarget)))
        {
            return;
        }

        Rs2Walker.clearWalkingRoute("ksp_account_builder_mining_reached_area");
        walkingToTargetArea = false;
    }

    private WorldPoint getAreaCenter()
    {
        int centerX = (targetArea.getSouthWest().getX() + targetArea.getNorthEast().getX()) / 2;
        int centerY = (targetArea.getSouthWest().getY() + targetArea.getNorthEast().getY()) / 2;
        int plane = targetArea.getSouthWest().getPlane();

        return new WorldPoint(centerX, centerY, plane);
    }

    private void ensureInventoryTabOpen()
    {
        ensureInventoryTabOpenFast();
    }

    private boolean ensureInventoryTabOpenFast()
    {
        if (Rs2Tab.getCurrentTab() == InterfaceTab.INVENTORY) return true;
        Rs2Tab.switchTo(InterfaceTab.INVENTORY);
        return false;
    }

    private void bankOresOnly(int miningLevel)
    {
        if (!ensureInventoryTabOpenFast()) return;

        if (!Rs2Bank.isOpen())
        {
            Microbot.status = "Walking to nearest bank";
            if (bankActionReady() && (Rs2Bank.openBank() || Rs2Bank.walkToBankAndUseBank())) markBankAction();
            return;
        }

        if (KspBankWidgetHelper.closeBankTutorialOverlayIfOpen()) return;
        if (!bankActionReady() || bankInventoryActionPending()) return;

        String keep = resolveInventoryPickaxeToKeep(miningLevel);
        int before = Rs2Inventory.emptySlotCount();
        boolean deposited = keep != null ? Rs2Bank.depositAllExcept(keep) : Rs2Bank.depositAll();
        if (deposited) markBankInventoryAction(before);
        markBankAction();
    }

    private void depositRimmingtonOresAtPortSarim(int miningLevel)
    {
        WorldPoint player = Rs2Player.getWorldLocation();
        if (player == null) return;

        // Finish the walk at the real deposit-box object, rather than a
        // random tile inside the relatively large Port Sarim area.
        if (!Rs2DepositBox.isOpen() && player.distanceTo(PORT_SARIM_DEPOSIT_TILE) > 5)
        {
            Microbot.status = "Walking to Port Sarim deposit box";
            Rs2Walker.walkUntil((PORT_SARIM_DEPOSIT_TILE), 2, () -> { WorldPoint point = Rs2Player.getWorldLocation(); return point != null && point.distanceTo(PORT_SARIM_DEPOSIT_TILE) <= 5; });
            return;
        }


        if (!Rs2DepositBox.isOpen())
        {
            long now = System.currentTimeMillis();
            if (now - lastDepositBoxAttemptAtMs < DEPOSIT_BOX_RETRY_MS) return;
            lastDepositBoxAttemptAtMs = now;

            // TileObject comes from the live rendered scene (including wall,
            // decorative and game-object layers), NOT Rs2DepositBox's cache
            // search. Never spam the same failed interaction every tick.
            TileObject box = KspLiveScene.nearestTileObject(
                    new int[] {PORT_SARIM_DEPOSIT_OBJECT_ID}, player, 12);
            if (box == null)
            {
                box = KspLiveScene.nearestTileObject("Bank deposit box", player, 12);
            }
            if (box == null)
            {
                box = KspLiveScene.nearestTileObject("Deposit box", player, 12);
            }

            boolean clicked = false;
            if (box != null)
            {
                try
                {
                    clicked = new Rs2TileObjectModel(box).click("Deposit");
                }
                catch (RuntimeException exception)
                {
                    debug("Live deposit-box interaction failed | id={} position={} reason={}",
                            box.getId(), box.getWorldLocation(), exception.toString());
                }
            }
            failedDepositBoxOpenAttempts++;
            debug("Port Sarim live-scene deposit attempt | attempt={} object={} clicked={} player={}",
                    failedDepositBoxOpenAttempts,
                    box == null ? "not loaded" : box.getId(),
                    clicked, player);
            Microbot.status = clicked ? "Opening Port Sarim deposit box"
                    : "Retrying Port Sarim live deposit box";

            if (failedDepositBoxOpenAttempts >= DEPOSIT_BOX_MAX_ATTEMPTS)
            {
                // Do not trap the entire Account Builder at Port Sarim when
                // the deposit-box object/widget cannot be opened this trip.
                useBankInsteadOfDepositBox = true;
                lastBankActionAtMs = 0L;
                KspTaskDebug.info(log, true, "Mining",
                        "Port Sarim deposit box unavailable after {} attempts; recovering via standard bank",
                        failedDepositBoxOpenAttempts);
                bankOresOnly(miningLevel);
            }
            return;
        }

        failedDepositBoxOpenAttempts = 0;
        lastDepositBoxAttemptAtMs = 0L;
        if (!ensureInventoryTabOpenFast()) return;
        if (bankInventoryActionPending()) return;
        String keep = resolveInventoryPickaxeToKeep(miningLevel);
        List<String> itemsToKeep = keep == null ? Collections.emptyList() : Collections.singletonList(keep);
        int before = Rs2Inventory.emptySlotCount();
        if (Rs2DepositBox.depositAllExcept(itemsToKeep, false))
        {
            markBankInventoryAction(before);
            return;
        }
        if (!Rs2Inventory.isFull()) Rs2DepositBox.closeDepositBox();
    }

    private boolean closeBankIfOpen()
    {
        if (!Rs2Bank.isOpen()) return true;
        if (!bankActionReady()) return false;
        Rs2Bank.closeBank();
        markBankAction();
        return false;
    }

    private String resolveInventoryPickaxeToKeep(int miningLevel)
    {
        String targetPickaxeName = resolveDesiredPickaxe(MiningReq.bestForMiningLevel(miningLevel));
        int targetIndex = PICKAXE_NAMES.indexOf(targetPickaxeName);

        if (targetIndex < 0)
        {
            return null;
        }

        for (int index = targetIndex; index >= 0; index--)
        {
            String pickaxeName = PICKAXE_NAMES.get(index);

            if (Rs2Equipment.isWearing(pickaxeName))
            {
                return null;
            }
        }

        for (int index = targetIndex; index >= 0; index--)
        {
            String pickaxeName = PICKAXE_NAMES.get(index);

            if (Rs2Inventory.hasItem(pickaxeName))
            {
                return pickaxeName;
            }
        }

        return null;
    }

    private boolean hasAnyPickaxeEquippedOrInInventory()
    {
        for (String pickaxeName : PICKAXE_NAMES)
        {
            if (Rs2Equipment.isWearing(pickaxeName) || Rs2Inventory.hasItem(pickaxeName))
            {
                return true;
            }
        }

        return false;
    }

    private void mineForCurrentLevel(int miningLevel)
    {
        if (isPlayerUnderAttack())
        {
            lastUnderAttackAtMs = System.currentTimeMillis();
            return;
        }

        long now = System.currentTimeMillis();
        if (now - lastUnderAttackAtMs < 1_000L) return;
        if (!canStartMiningInTargetArea(now)) return;
        if (now - lastObjectInteractionAtMs < OBJECT_INTERACTION_COOLDOWN_MS) return;

        if (!MiningRockRetryPolicy.shouldSearch(now, lastUnavailableRockAtMs)) return;
        RockLevel type = targetArea.isTinCopperArea() ? getStarterRockToMine() : resolveTargetRock(miningLevel);
        if (type == null) return;
        TileObject liveRock = KspLiveScene.nearestMineableRock(
                getTargetRockIds(type), type.getDisplayName(), targetArea.toWorldArea(),
                Rs2Player.getWorldLocation(), Math.max(15, getAreaSearchRadius() + ROCK_SEARCH_PADDING_TILES));
        if (liveRock != null)
        {
            if (!canStartMiningInTargetArea(now)) return;
            lastObjectInteractionAtMs = now;
            Microbot.status = "Mining " + type.getDisplayName() + " (live scene)";
            boolean clicked = new Rs2TileObjectModel(liveRock).click("Mine");
            pendingObjectInteractionAtMs = clicked ? now : 0L;
            debug("Live rock interaction | type={} id={} pos={} dispatched={}",
                    type, liveRock.getId(), liveRock.getWorldLocation(), clicked);
            return;
        }

        // A cache query remains as a fallback when a scene update is pending
        // or a special rock's currently displayed ID is not in our known list.
        Rs2TileObjectModel rock = findNearestRockInTargetArea(miningLevel);
        if (rock == null || !canStartMiningInTargetArea(now)) return;
        lastObjectInteractionAtMs = now;
        Microbot.status = "Mining " + rock.getName() + " (fallback)";
        if (rock.click("Mine"))
        {
            pendingObjectInteractionAtMs = now;
            debug("Fallback rock interaction dispatched | rock={} id={} loc={}",
                    rock.getName(), rock.getId(), rock.getWorldLocation());
        }
        else
        {
            pendingObjectInteractionAtMs = 0L;
            debug("Fallback rock interaction rejected | rock={} id={} loc={}",
                    rock.getName(), rock.getId(), rock.getWorldLocation());
        }
    }

    private boolean bankInventoryActionPending()
    {
        if (pendingBankInventoryActionAtMs == 0L) return false;
        if (Rs2Inventory.emptySlotCount() != pendingBankInventoryEmptySlots) {
            pendingBankInventoryActionAtMs = 0L;
            pendingBankInventoryEmptySlots = -1;
            return false;
        }
        if (System.currentTimeMillis() - pendingBankInventoryActionAtMs < BANK_INVENTORY_ACTION_TIMEOUT_MS) return true;
        pendingBankInventoryActionAtMs = 0L;
        pendingBankInventoryEmptySlots = -1;
        return false;
    }

    private void markBankInventoryAction(int beforeEmptySlots)
    {
        pendingBankInventoryEmptySlots = beforeEmptySlots;
        pendingBankInventoryActionAtMs = System.currentTimeMillis();
    }

    private boolean bankActionReady()
    {
        return System.currentTimeMillis() - lastBankActionAtMs >= BANK_ACTION_COOLDOWN_MS;
    }

    private void markBankAction()
    {
        lastBankActionAtMs = System.currentTimeMillis();
    }

    private boolean isMiningInteractionPending()
    {
        if (pendingObjectInteractionAtMs <= 0L) return false;
        long age = System.currentTimeMillis() - pendingObjectInteractionAtMs;
        if (age >= OBJECT_INTERACTION_START_TIMEOUT_MS)
        {
            pendingObjectInteractionAtMs = 0L;
            return false;
        }
        return Rs2Player.isMoving() || Rs2Player.isAnimating() || Rs2Player.isInteracting();
    }

    private boolean canStartMiningInTargetArea(long now)
    {
        WorldPoint playerLocation = Rs2Player.getWorldLocation();
        if (playerLocation == null || !targetArea.toWorldArea().contains(playerLocation))
        {
            return false;
        }

        if (Rs2Player.isMoving() || Rs2Player.isAnimating() || Rs2Player.isInteracting())
        {
            pendingObjectInteractionAtMs = 0L;
            return false;
        }

        if (pendingObjectInteractionAtMs > 0L)
        {
            if (now - pendingObjectInteractionAtMs < OBJECT_INTERACTION_START_TIMEOUT_MS)
            {
                return false;
            }
            pendingObjectInteractionAtMs = 0L;
        }

        return true;
    }

    private boolean isPlayerUnderAttack()
    {
        // Check if the player is in combat with an NPC
        // The player is considered under attack if they are interacting but not animating a skill
        return Rs2Player.isInteracting() && !Rs2Player.isAnimating();
    }

    private Rs2TileObjectModel findNearestRockInTargetArea(int miningLevel)
    {
        WorldPoint playerLocation = Rs2Player.getWorldLocation();
        WorldPoint searchCenter = getAreaCenter();

        if (playerLocation == null || searchCenter == null)
        {
            return null;
        }

        RockLevel targetRock = targetArea.isTinCopperArea()
                ? getStarterRockToMine()
                : resolveTargetRock(miningLevel);

        Rs2TileObjectModel rock = findNearestMatchingRock(searchCenter, targetRock);
        if (rock == null)
        {
            lastUnavailableRockAtMs = System.currentTimeMillis();
            Microbot.status = "Waiting for " + (targetRock != null ? targetRock.getDisplayName() : "target") + " rocks to respawn";
            if (MiningRockRetryPolicy.shouldReportUnavailable(lastUnavailableRockAtMs, lastUnavailableRockReportAtMs))
            {
                lastUnavailableRockReportAtMs = lastUnavailableRockAtMs;
                debug("No reachable {} rock found inside {}; waiting for respawn",
                        targetRock != null ? targetRock.getDisplayName() : "target", targetArea.getDisplayName());
            }
        }
        else
        {
            lastUnavailableRockAtMs = 0L;
        }

        return rock;
    }

    private Rs2TileObjectModel findNearestMatchingRock(WorldPoint searchCenter, RockLevel targetRock)
    {
        int[] allowedObjectIds = getTargetRockIds(targetRock);
        if (targetRock == null)
        {
            return null;
        }

        int searchRadius = getAreaSearchRadius() + ROCK_SEARCH_PADDING_TILES;
        WorldArea miningArea = targetArea.toWorldArea();

        Rs2TileObjectModel inAreaRock = findNearestMatchingRock(searchCenter, searchRadius, targetRock, allowedObjectIds, miningArea, true);
        if (inAreaRock != null)
        {
            debug("Rock candidate selected | expected={} objectName={} id={} loc={} reachable={} insideArea={} searchCenter={} radius={}",
                    targetRock.getDisplayName(),
                    inAreaRock.getName(),
                    inAreaRock.getId(),
                    inAreaRock.getWorldLocation(),
                    inAreaRock.isReachable(),
                    miningArea.contains(inAreaRock.getWorldLocation()),
                    searchCenter,
                    searchRadius);
            return inAreaRock;
        }

        Rs2TileObjectModel nearbyRock = findNearestMatchingRock(searchCenter, searchRadius, targetRock, allowedObjectIds, miningArea, false);
        if (nearbyRock != null && isNearTargetArea(nearbyRock.getWorldLocation(), miningArea, OUT_OF_AREA_ROCK_FALLBACK_RADIUS))
        {
            debug("Using nearby {} rock at {} just outside {}", targetRock.getDisplayName(), nearbyRock.getWorldLocation(), targetArea.getDisplayName());
            return nearbyRock;
        }

        return null;
    }

    private Rs2TileObjectModel findNearestMatchingRock(
            WorldPoint searchCenter,
            int searchRadius,
            RockLevel targetRock,
            int[] allowedObjectIds,
            WorldArea miningArea,
            boolean requireInsideArea)
    {
        return Microbot.getRs2TileObjectCache().query()
                .fromWorldView()
                .within(searchCenter, searchRadius)
                .where(rock -> rock != null
                        && rock.getWorldLocation() != null
                        && (!requireInsideArea || miningArea.contains(rock.getWorldLocation()))
                        && isTargetRock(rock, targetRock, allowedObjectIds)
                        && rock.isReachable()
                        && hasObjectAction(rock, "Mine"))
                .nearestOnClientThread();
    }

    private static boolean hasObjectAction(Rs2TileObjectModel object, String expectedAction)
    {
        if (object == null || expectedAction == null)
        {
            return false;
        }

        ObjectComposition composition = object.getObjectComposition();
        if (composition == null || composition.getActions() == null)
        {
            return false;
        }

        for (String rawAction : composition.getActions())
        {
            if (rawAction == null)
            {
                continue;
            }

            String action = Rs2UiHelper.stripColTags(rawAction);
            if (expectedAction.equalsIgnoreCase(action))
            {
                return true;
            }
        }

        return false;
    }

    private boolean isTargetRock(Rs2TileObjectModel rock, RockLevel targetRock, int[] allowedObjectIds)
    {
        if (isAllowedObjectId(rock, allowedObjectIds))
        {
            return true;
        }

        String rockName = rock.getName();
        if (rockName == null || targetRock == null)
        {
            return false;
        }

        String normalizedName = rockName.toLowerCase(Locale.ENGLISH);
        String normalizedOre = targetRock.getDisplayName().toLowerCase(Locale.ENGLISH);
        return normalizedName.contains(normalizedOre) && normalizedName.contains("rock");
    }

    private boolean isAllowedObjectId(Rs2TileObjectModel rock, int[] allowedObjectIds)
    {
        if (allowedObjectIds == null || allowedObjectIds.length == 0)
        {
            return false;
        }

        for (int allowedObjectId : allowedObjectIds)
        {
            if (rock.getId() == allowedObjectId)
            {
                return true;
            }
        }

        return false;
    }

    private int[] getTargetRockIds(RockLevel targetRock)
    {
        if (targetRock == RockLevel.COPPER)
        {
            return COPPER_ROCK_IDS;
        }

        if (targetRock == RockLevel.TIN)
        {
            return TIN_ROCK_IDS;
        }

        if (targetRock == RockLevel.IRON)
        {
            return IRON_ROCK_IDS;
        }

        if (targetRock == RockLevel.SILVER)
        {
            return SILVER_ROCK_IDS;
        }

        if (targetRock == RockLevel.COAL)
        {
            return COAL_ROCK_IDS;
        }

        if (targetRock == RockLevel.GOLD)
        {
            return GOLD_ROCK_IDS;
        }

        // Mithril and Adamantite fall back to the object-name matcher below. This
        // keeps the task compatible with cache revisions that expose different
        // rock object IDs at the requested locations.
        return new int[0];
    }

    private boolean isNearTargetArea(WorldPoint point, WorldArea area, int radius)
    {
        if (point == null || area == null || point.getPlane() != area.getPlane())
        {
            return false;
        }

        int minX = area.getX() - radius;
        int maxX = area.getX() + area.getWidth() - 1 + radius;
        int minY = area.getY() - radius;
        int maxY = area.getY() + area.getHeight() - 1 + radius;

        return point.getX() >= minX
                && point.getX() <= maxX
                && point.getY() >= minY
                && point.getY() <= maxY;
    }

    private int getAreaSearchRadius()
    {
        int width = Math.abs(targetArea.getNorthEast().getX() - targetArea.getSouthWest().getX());
        int height = Math.abs(targetArea.getNorthEast().getY() - targetArea.getSouthWest().getY());

        return Math.max(width, height) + 2;
    }

    private Areas resolveTargetArea(int miningLevel)
    {
        RockLevel targetRock = resolveTargetRock(miningLevel);

        if (targetRock == RockLevel.ADAMANT)
        {
            return selectedAdamantArea;
        }

        if (targetRock == RockLevel.MITHRIL)
        {
            return selectedMithrilArea;
        }

        if (targetRock == RockLevel.GOLD)
        {
            return selectedGoldArea;
        }

        if (targetRock == RockLevel.COAL)
        {
            return selectedCoalArea;
        }

        if (targetRock == RockLevel.SILVER)
        {
            return Areas.SILVER_VARROCK_WEST;
        }

        if (targetRock == RockLevel.IRON)
        {
            return selectedIronArea;
        }

        return selectedTinCopperArea;
    }

    private RockLevel resolveTargetRock(int miningLevel)
    {
        if (startingTargetRockInitialized && randomMidTierRock != null)
        {
            return randomMidTierRock;
        }

        if (miningLevel >= RockLevel.ADAMANT.getRequiredMiningLevel())
        {
            return RockLevel.ADAMANT;
        }

        if (miningLevel >= RockLevel.MITHRIL.getRequiredMiningLevel())
        {
            return RockLevel.MITHRIL;
        }

        if (miningLevel >= RockLevel.COAL.getRequiredMiningLevel())
        {
            return RockLevel.COAL;
        }

        if (miningLevel >= RockLevel.SILVER.getRequiredMiningLevel())
        {
            if (canMineSilverSafely())
            {
                return RockLevel.SILVER;
            }

            return canMineSelectedIronSafely() ? RockLevel.IRON : null;
        }

        if (miningLevel >= RockLevel.IRON.getRequiredMiningLevel())
        {
            return canMineSelectedIronSafely() ? RockLevel.IRON : null;
        }

        return null;
    }

    private boolean shouldRandomizeMidTierRock(int miningLevel)
    {
        return miningLevel >= RockLevel.COAL.getRequiredMiningLevel();
    }

    private void initializeStartingTargetRock(int miningLevel)
    {
        int selectionBand = getSelectionBand(miningLevel);
        if (startingTargetRockInitialized && initializedSelectionBand == selectionBand)
        {
            return;
        }

        if (shouldRandomizeMidTierRock(miningLevel))
        {
            List<RockLevel> randomOptions = getRandomRockOptions(miningLevel);
            randomMidTierRock = randomOptions.get(ThreadLocalRandom.current().nextInt(randomOptions.size()));
            debug("Selected mining ore {} from level {} band options {}", randomMidTierRock.getDisplayName(), miningLevel, randomOptions);
        }
        else
        {
            randomMidTierRock = null;
        }

        startingTargetRockInitialized = true;
        initializedSelectionBand = selectionBand;
    }

    private List<RockLevel> getRandomRockOptions(int miningLevel)
    {
        if (miningLevel >= RockLevel.ADAMANT.getRequiredMiningLevel())
        {
            return Arrays.asList(RockLevel.IRON, RockLevel.SILVER, RockLevel.COAL, RockLevel.GOLD, RockLevel.MITHRIL, RockLevel.ADAMANT);
        }

        if (miningLevel >= RockLevel.MITHRIL.getRequiredMiningLevel())
        {
            return Arrays.asList(RockLevel.IRON, RockLevel.SILVER, RockLevel.COAL, RockLevel.GOLD, RockLevel.MITHRIL);
        }

        if (miningLevel >= RockLevel.GOLD.getRequiredMiningLevel())
        {
            return Arrays.asList(RockLevel.IRON, RockLevel.SILVER, RockLevel.COAL, RockLevel.GOLD);
        }

        return Arrays.asList(RockLevel.IRON, RockLevel.SILVER, RockLevel.COAL);
    }

    private int getSelectionBand(int miningLevel)
    {
        if (miningLevel >= RockLevel.ADAMANT.getRequiredMiningLevel()) return 4;
        if (miningLevel >= RockLevel.MITHRIL.getRequiredMiningLevel()) return 3;
        if (miningLevel >= RockLevel.GOLD.getRequiredMiningLevel()) return 2;
        if (miningLevel >= RockLevel.COAL.getRequiredMiningLevel()) return 1;
        return 0;
    }

    private boolean canMineSilverSafely()
    {
        int combatLevel = getCombatLevel();
        boolean safe = combatLevel >= SILVER_SAFE_COMBAT_LEVEL;

        if (!safe)
        {
            KspTaskDebug.throttled(log, debugLogging, "Mining", "silver-mugger-guard", 10_000L,
                    "skipping silver until Mugger becomes passive | requiredCombat={} currentCombat={} muggerCombat={}",
                    SILVER_SAFE_COMBAT_LEVEL,
                    combatLevel,
                    MUGGER_COMBAT_LEVEL);
        }

        return safe;
    }

    private boolean canMineSelectedIronSafely()
    {
        return selectedIronArea != Areas.IRON_VARROCK_EAST || canMineIronSafely();
    }

    private boolean canMineIronSafely()
    {
        int combatLevel = getCombatLevel();
        boolean safe = combatLevel >= IRON_SAFE_COMBAT_LEVEL;

        if (!safe)
        {
            KspTaskDebug.throttled(log, debugLogging, "Mining", "iron-rat-guard", 10_000L,
                    "skipping iron until Rat becomes passive | requiredCombat={} currentCombat={} ratCombat={}",
                    IRON_SAFE_COMBAT_LEVEL,
                    combatLevel,
                    RAT_COMBAT_LEVEL);
        }

        return safe;
    }

    private int getCombatLevel()
    {
        if (Microbot.getClient() == null || Microbot.getClient().getLocalPlayer() == null)
        {
            return 0;
        }

        return Microbot.getClient().getLocalPlayer().getCombatLevel();
    }

    private RockLevel getStarterRockToMine()
    {
        int tinCount = getOwnedOreCount(TIN_ORE_NAME);
        int copperCount = getOwnedOreCount(COPPER_ORE_NAME);

        if (copperCount < tinCount)
        {
            return RockLevel.COPPER;
        }

        return RockLevel.TIN;
    }

    private int getOwnedOreCount(String oreName) { return Rs2Inventory.count(oreName) + Math.max(0, Rs2Bank.count(oreName)); }

    private void debug(String message, Object... args)
    {
        if (debugLogging)
        {
            KspTaskDebug.info(log, true, "Mining", message, args);
        }
    }

    @Override
    public void shutdown()
    {
        lastBankActionAtMs = 0L;
        lastDepositBoxAttemptAtMs = 0L;
        failedDepositBoxOpenAttempts = 0;
        useBankInsteadOfDepositBox = false;
        pendingBankInventoryActionAtMs = 0L;
        pendingBankInventoryEmptySlots = -1;
        equipmentGuard.reset();
        startingTargetRockInitialized = false;
        initializedSelectionBand = -1;
        randomMidTierRock = null;
        walkingToTargetArea = false;
        lastWebWalkAtMs = 0L;
        lastObjectInteractionAtMs = 0L;
        pendingObjectInteractionAtMs = 0L;
        lastUnderAttackAtMs = 0L;

        super.shutdown();
    }

    public Areas getTargetArea() { return targetArea; }
}
