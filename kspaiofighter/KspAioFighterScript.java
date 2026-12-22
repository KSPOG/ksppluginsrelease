package net.runelite.client.plugins.microbot.kspaiofighter;


import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.inject.Inject;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Actor;
import net.runelite.api.EnumID;
import net.runelite.api.ParamID;
import net.runelite.api.Skill;
import net.runelite.api.ScriptID;
import net.runelite.api.VarPlayer;
import net.runelite.api.VarClientInt;
import net.runelite.api.Varbits;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.widgets.WidgetInfo;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.kspsupport.KspBreakAwareScript;
import net.runelite.client.plugins.microbot.api.npc.models.Rs2NpcModel;
import net.runelite.client.plugins.microbot.api.tileitem.models.Rs2TileItemModel;
import net.runelite.client.plugins.microbot.globval.enums.InterfaceTab;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.camera.Rs2Camera;
import net.runelite.client.plugins.microbot.util.combat.Rs2Combat;
import net.runelite.client.plugins.microbot.util.equipment.Rs2Equipment;
import net.runelite.client.plugins.microbot.util.dialogues.Rs2Dialogue;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.inventory.Rs2ItemModel;
import net.runelite.client.plugins.microbot.util.item.Rs2ExplorersRing;
import net.runelite.client.plugins.microbot.util.keyboard.Rs2Keyboard;
import net.runelite.client.plugins.microbot.util.magic.Rs2Magic;
import net.runelite.client.plugins.microbot.util.magic.Rs2CombatSpells;
import net.runelite.client.plugins.microbot.util.magic.Runes;
import net.runelite.client.plugins.microbot.util.magic.Rs2Staff;
import net.runelite.client.plugins.microbot.util.magic.Rs2Tome;
import net.runelite.client.plugins.microbot.util.magic.Rs2Spells;
import net.runelite.client.plugins.microbot.util.misc.Rs2Food;
import net.runelite.client.plugins.microbot.util.npc.Rs2NpcManager;
import net.runelite.client.plugins.microbot.util.npc.Rs2NpcStats;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.settings.Rs2Settings;
import net.runelite.client.plugins.microbot.util.tabs.Rs2Tab;
import net.runelite.client.plugins.microbot.util.widget.Rs2Widget;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;
import net.runelite.client.plugins.microbot.util.tile.Rs2Tile;
import net.runelite.client.plugins.microbot.util.coords.Rs2LocalPoint;
import net.runelite.client.config.ConfigManager;

@Slf4j
public class KspAioFighterScript extends KspBreakAwareScript
{
	private static final Set<Skill> MELEE_SKILLS = EnumSet.of(Skill.ATTACK, Skill.STRENGTH, Skill.DEFENCE);
	private static final int HIGH_ALCH_FIRE_RUNES_PER_CAST = 5;
	private static final int HIGH_ALCH_NATURE_RUNES_PER_CAST = 1;
	private static final Map<Runes, String[]> ELEMENTAL_STAFF_NAMES = Map.of(
			Runes.AIR, new String[] {"staff of air", "air battlestaff", "mystic air staff", "mist battlestaff", "mystic mist staff", "dust battlestaff", "mystic dust staff", "smoke battlestaff", "mystic smoke staff"},
			Runes.WATER, new String[] {"staff of water", "water battlestaff", "mystic water staff", "mist battlestaff", "mystic mist staff", "mud battlestaff", "mystic mud staff", "steam battlestaff", "mystic steam staff", "kodai wand"},
			Runes.EARTH, new String[] {"staff of earth", "earth battlestaff", "mystic earth staff", "dust battlestaff", "mystic dust staff", "mud battlestaff", "mystic mud staff", "lava battlestaff", "mystic lava staff"},
			Runes.FIRE, new String[] {"staff of fire", "fire battlestaff", "mystic fire staff", "smoke battlestaff", "mystic smoke staff", "steam battlestaff", "mystic steam staff", "lava battlestaff", "mystic lava staff"}
	);

	private static final long WALK_RETRY_MS = 1_800L;
	private static final long GEAR_BANK_RETRY_MS = 60_000L;
	private static final int ATTACK_AREA_WALK_DISTANCE = 0;
	private static final long LOOT_PICKUP_RECOVERY_MS = 900L;
	private static final long BONE_BURY_RECOVERY_MS = 1_200L;
    private static final long GEAR_CHECK_INTERVAL_MS = 700L;
    private static final long COMBAT_STYLE_INTERVAL_MS = 800L;
    private static final long POTION_CHECK_INTERVAL_MS = 2_500L;
    private static final long POTION_DISPATCH_GUARD_MS = 750L;
    private static final int MIN_HP_TO_DRINK_DIVINE = 21;
    private static final long NPC_SEARCH_INTERVAL_MS = 350L;
    private static final long NPC_ATTACK_ACK_MS = 1_100L;
    private static final long EMPTY_LOOT_SCAN_INTERVAL_MS = 180L;
    private static final long EMPTY_ALCH_SCAN_INTERVAL_MS = 180L;
    private static final long COMBAT_ALCH_FAILURE_RETRY_MS = 1_000L;
	private static final int START_CAMERA_PITCH = 280;
	private static final int START_CAMERA_ZOOM = 377;

	private final KspAioFighterConfig config;
	private final ConfigManager configManager;
	private Skill currentTrainingSkill;
	private int cachedTargetNpcMaxHit = 0;
	private String lastTargetNpcName = "-";
	private WorldPoint lastTargetNpcLocation;
	private String lastAction = "Starting";
    private String lastPublishedStatus = "";
	private String lastError = "-";
	private long lastTargetUpdateMs = 0L;
	private long lastErrorMs = 0L;
	private long lastSafeSpotWalkAttemptMs = 0L;
	private long lastAttackAreaWalkAttemptMs = 0L;
	private WorldPoint attackAreaReturnTarget;
	private final Set<WorldPoint> rejectedAttackAreaTiles = new HashSet<>();
	private long lastGearBankAttemptMs = 0L;
    private long lastPotionDispatchAtMs = 0L;
	private Skill lastGearBankSkill;
	private final Set<String> unavailableGearThisRun = new HashSet<>();
	private final AtomicBoolean missingGearDialogShown = new AtomicBoolean(false);
	private final AtomicBoolean missingRuneDialogShown = new AtomicBoolean(false);
	private int lastFoodRestockCount = 0;
	private boolean lootCollectedSinceBank = false;
	private static volatile long overlayStartedAtMs = 0L;
	private long startedAtMs = 0L;
	private int pendingLootId = -1;
	private int pendingLootSceneX = -1;
	private int pendingLootSceneY = -1;
	private int pendingLootWorldViewId = -1;
	private long pendingLootUntilMs = 0L;
	private int pendingBuryBoneId = -1;
	private int pendingBuryBoneCount = -1;
	private long pendingBuryAtMs = 0L;
	private long lastPaintRefreshMs = 0L;
	private boolean goalCompletionHandled = false;
	private final KspAioFighterSlayerCompletion slayerCompletion = new KspAioFighterSlayerCompletion();
	private long lastSlayerBankAttemptMs;
	private boolean startCameraConfigured = false;
	private int startCameraAttempts = 0;
	private Runnable stopPluginCallback;
	private final AtomicBoolean loopRunning = new AtomicBoolean(false);
	private final KspAioFighterStrongholdDialogue strongholdDialogue = new KspAioFighterStrongholdDialogue();
    private final KspAioFighterHighAlchGate highAlchGate = new KspAioFighterHighAlchGate();
    private final KspAioFighterActionThrottle actionThrottle = new KspAioFighterActionThrottle();
    private boolean lootCheckedThisLoop;
    private Rs2TileItemModel lootFoundThisLoop;
    private boolean combatCheckedThisLoop;
    private boolean fightingThisLoop;
    private long attackPendingUntilMs;
    private long lastEmptyAlchScanMs;
    private long lastCombatAlchFailureMs;
    private String cachedLootConfig = null;
    private Set<String> cachedLootNames = Set.of();
    // Hidden RuneLite config getters are not free. Cache immutable tile
    // coordinates briefly so each nearby NPC/loot predicate does not trigger
    // another six ConfigManager lookups.
    private static final long AREA_CONFIG_CACHE_MS = 200L;
    private volatile AreaTileSnapshot areaTileSnapshot;
	private volatile long runGeneration = 0L;

	@Inject
	public KspAioFighterScript(KspAioFighterConfig config, ConfigManager configManager)
	{
		this.config = config;
		this.configManager = configManager;
	}

	public synchronized boolean run()
	{
		// startUp() can be called more than once by plugin reload/profile changes. The old
		// implementation scheduled another loop every time, which let multiple fighter
		// loops race each other. One loop could restock and walk to the fight area while
		// another saw the full inventory and banked everything again.
		shutdown();

		long generation = ++runGeneration;
		startedAtMs = System.currentTimeMillis();
		overlayStartedAtMs = startedAtMs;
		goalCompletionHandled = false;
		slayerCompletion.reset();
		lastSlayerBankAttemptMs = 0L;
		startCameraConfigured = false;
		startCameraAttempts = 0;
		lastFoodRestockCount = 0;
		lootCollectedSinceBank = false;
		lastGearBankAttemptMs = 0L;
		attackAreaReturnTarget = null;
		clearPendingLoot();
		clearPendingBury();
		lastGearBankSkill = null;
		unavailableGearThisRun.clear();
		missingGearDialogShown.set(false);
		strongholdDialogue.reset();
        highAlchGate.reset();
        actionThrottle.reset();
        lastPotionDispatchAtMs = 0L;
        attackPendingUntilMs = 0L;
        lastEmptyAlchScanMs = 0L;
        lastCombatAlchFailureMs = 0L;
        cachedLootConfig = null;
        cachedLootNames = Set.of();
        areaTileSnapshot = null;
		mainScheduledFuture = scheduledExecutorService.scheduleWithFixedDelay(() -> loop(generation), 0, 100, TimeUnit.MILLISECONDS);
		return true;
	}

	public synchronized void shutdown()
	{
		runGeneration++;
		loopRunning.set(false);
		slayerCompletion.reset();
        highAlchGate.reset();
        actionThrottle.reset();
        areaTileSnapshot = null;
		super.shutdown();
	}

	public void setStopPluginCallback(Runnable stopPluginCallback) { this.stopPluginCallback = stopPluginCallback; }

	private void loop(long generation)
	{
		if (generation != runGeneration)
		{
			return;
		}

		if (!loopRunning.compareAndSet(false, true))
		{
			return;
		}

		try
		{
            lootCheckedThisLoop = false;
            lootFoundThisLoop = null;
            combatCheckedThisLoop = false;
			if (!Microbot.isLoggedIn() || !super.run())
			{
				return;
			}

			// Dialogue actions take priority over combat, loot, banking and movement.
            // Only recognized Stronghold question/answer pairs are clicked.
            boolean handledStronghold = strongholdDialogue.tick();
            if (handledStronghold || Rs2Dialogue.isInDialogue())
            {
                setStatus(handledStronghold
                        ? strongholdDialogue.status()
                        : "Unrecognized dialogue - waiting for manual input");
                return;
            }

			if (!configureStartCameraIfNeeded())
			{
				return;
			}

			refreshPaintState();

            // Safety first: heal before any other action. Potion boosts then
            // take priority over High Alch, loot, banking, and target movement.
            if (healIfNeeded())
            {
                return;
            }
            // A completed assignment takes priority over training targets, supply
            // restocks, and new attacks. Healing and dialogue safety stay first.
            if (isSlayerReturnPending())
            {
                returnToBankAfterSlayerTask(generation);
                return;
            }

            // Heal first. Potion use must not be starved by alching, loot,
            // banking, NPC combat or movement on the 100ms fighter loop.
            Optional<Skill> selectedSkill = selectTrainingSkill();
            if (selectedSkill.isPresent())
            {
                Skill combatSkill = selectedSkill.get();
                if (currentTrainingSkill != combatSkill)
                {
                    currentTrainingSkill = combatSkill;
                    actionThrottle.invalidate(KspAioFighterActionThrottle.Action.GEAR_CHECK);
                    actionThrottle.invalidate(KspAioFighterActionThrottle.Action.COMBAT_STYLE);
                    actionThrottle.invalidate(KspAioFighterActionThrottle.Action.POTION_CHECK);
                    Microbot.log("KSP AIO Fighter training " + combatSkill.getName());
                }
                if (drinkPotionIfUnboosted(combatSkill)) return;
            }

            if (highAlch()) return;
            if (isSlayerReturnPending())
            {
                returnToBankAfterSlayerTask(generation);
                return;
            }
            if (selectedSkill.isEmpty())
            {
                handleGoalsReached();
                return;
            }

            Skill skill = selectedSkill.get();

			if (waitForRequiredAreaSetupBeforeBanking())
			{
				return;
			}

			if (shouldBankForSupplies())
			{
				bankForSupplies();
				return;
			}

			boolean looted = loot();

			if (looted || shouldBlockAttackForLoot())
			{
				setStatus(looted ? "looting drop" : "checking drops");
				return;
			}

			// Fresh owned ground loot is time-sensitive. Bury inventory bones only after
			// the ground is clear, matching Account Builder MeleeScript.
			if (buryBonesFromInventory())
			{
				return;
			}

			equipGearFor(skill);
			configureCombatStyle(skill);
			if (moveToSafeSpotIfNeeded())
			{
				return;
			}
			if (moveToAttackAreaCenterIfNeeded())
			{
				return;
			}
			attackNpc();
		}
		catch (Exception ex)
		{
			if (isExpectedShutdownInterruption(generation, ex))
			{
				return;
			}

			lastError = ex.getClass().getSimpleName() + ": " + (ex.getMessage() == null ? "<no message>" : ex.getMessage());
			lastErrorMs = System.currentTimeMillis();
			lastAction = "Error";
			Microbot.logStackTrace(getClass().getSimpleName(), ex);
		}
		finally
		{
			loopRunning.set(false);
		}
	}

	private boolean isExpectedShutdownInterruption(long generation, Throwable throwable)
	{
		if (generation != runGeneration || Thread.currentThread().isInterrupted())
		{
			return true;
		}

		for (Throwable cause = throwable; cause != null; cause = cause.getCause())
		{
			if (cause instanceof InterruptedException)
			{
				return true;
			}

			String message = cause.getMessage();
			if (message != null && message.toLowerCase(Locale.ROOT).contains("interrupted waiting for client thread"))
			{
				return true;
			}
		}

		return false;
	}

	private boolean configureStartCameraIfNeeded()
	{
		if (startCameraConfigured)
		{
			return true;
		}

		setStatus("setting start camera");
		try
		{
			startCameraAttempts = 1;

			// Match KspAccountBuilder's general camera setup from TutorialIslandScript:
			// Rs2Camera.setZoom(377), then Rs2Camera.setPitch(280).
			// Do not force yaw here; the old post-tutorial bank yaw made the view feel unnatural for combat.
			Rs2Camera.setZoom(START_CAMERA_ZOOM);
			sleepUntil(() -> getStartCameraZoom() == START_CAMERA_ZOOM, 500);
			Rs2Camera.setPitch(START_CAMERA_PITCH);
			sleepUntil(() -> Rs2Camera.getPitch() > 250, 1_000);

			startCameraConfigured = true;
			Microbot.log("KSP AIO Fighter set AccountBuilder general camera | targetPitch=" + START_CAMERA_PITCH
					+ " actualPitch=" + Rs2Camera.getPitch()
					+ " targetZoom=" + START_CAMERA_ZOOM
					+ " actualZoom=" + getStartCameraZoom()
					+ " yawUnchanged=" + Rs2Camera.getYaw()
					+ " scale=" + getCameraScale());
			return true;
		}
		catch (Exception ex)
		{
			lastError = "Camera: " + (ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage());
			lastErrorMs = System.currentTimeMillis();
			startCameraConfigured = true;
			return true;
		}
	}

	private int getStartCameraZoom()
	{
		return Microbot.getClient().isResized()
				? Microbot.getClient().getVarcIntValue(VarClientInt.CAMERA_ZOOM_RESIZABLE_VIEWPORT)
				: Microbot.getClient().getVarcIntValue(VarClientInt.CAMERA_ZOOM_FIXED_VIEWPORT);
	}

	private int getCameraScale()
	{
		return Microbot.getClientThread()
				.runOnClientThreadOptional(() -> Microbot.getClient().getScale())
				.orElse(0);
	}

	private void refreshPaintState()
	{
		long now = System.currentTimeMillis();
		if (now - lastPaintRefreshMs < 250L)
		{
			return;
		}
		lastPaintRefreshMs = now;

		// Overlay refresh is read-only with respect to the training planner.
        // The main loop owns skill transitions and invalidates gear/style
        // cooldowns when the selected skill actually changes.

		Actor interacting = null;
		try
		{
			if (Microbot.getClient() != null && Microbot.getClient().getLocalPlayer() != null)
			{
				interacting = Microbot.getClient().getLocalPlayer().getInteracting();
			}
		}
		catch (Exception ignored)
		{
			interacting = null;
		}

		if (interacting != null)
		{
			String name = interacting.getName();
			lastTargetNpcName = name == null || name.isBlank() ? "<unknown>" : name;
			lastTargetNpcLocation = interacting.getWorldLocation();
			lastTargetUpdateMs = now;
			if (Rs2Player.isInCombat() || Rs2Player.isInteracting())
			{
				lastAction = "attacking " + lastTargetNpcName;
			}
		}
		else if ((lastAction == null || lastAction.equals("Starting")) && (Rs2Player.isInCombat() || Rs2Player.isInteracting()))
		{
			lastAction = "fighting";
		}
	}

	private void setStatus(String message)
	{
        // Avoid repeated allocations and global status writes from a 100ms loop.
        // Still restore our status if another plugin has changed Microbot.status.
        if (message != null && message.equals(lastAction)
                && lastPublishedStatus.equals(Microbot.status)) return;
		lastAction = message;
        String rendered = "KSP AIO Fighter: " + message;
        lastPublishedStatus = rendered;
        if (!rendered.equals(Microbot.status)) Microbot.status = rendered;
	}

	void observeSlayerAssignment(int remaining)
	{
		if (config.walkToBankWhenSlayerTaskDone()
				&& slayerCompletion.observe(remaining, System.currentTimeMillis()))
			Microbot.log("KSP AIO Fighter: Slayer assignment reached zero remaining");
	}

	void forgetSlayerAssignment() { slayerCompletion.forgetAssignment(); }

	void resetSlayerCompletionTracking() { slayerCompletion.reset(); }

	private boolean isSlayerReturnPending()
	{
		return config.walkToBankWhenSlayerTaskDone() && slayerCompletion.isTriggered();
	}

	private void returnToBankAfterSlayerTask(long generation)
	{
		if (slayerCompletion.isBankReached()) return;
		long now = System.currentTimeMillis();

		// Give the last kill a bounded opportunity to spawn its configured drops.
		// No attacks, supply withdrawals, or safe-spot return during this phase.
		if (!Rs2Bank.isOpen() && isLootingEnabled() && !Rs2Inventory.isFull()
				&& slayerCompletion.isLootWindow(now))
		{
			setStatus("Slayer task done - collecting final loot");
			loot();
			return;
		}

		setStatus("Slayer task done - walking to bank");
		if (!Rs2Bank.isOpen())
		{
			if (now - lastSlayerBankAttemptMs < WALK_RETRY_MS) return;
			lastSlayerBankAttemptMs = now;
			if (!Rs2Bank.walkToBankAndUseBank() || !Rs2Bank.isOpen()) return;
		}

		// A disabled option or a stopped/restarted run must not stop a new session.
		if (generation != runGeneration || !isSlayerReturnPending()) return;
		if (slayerCompletion.markBankReached())
		{
			setStatus("Slayer task done - arrived at bank");
			Microbot.log("KSP AIO Fighter: Slayer task done - arrived at bank, stopping");
			stopPlugin();
		}
	}

	private void handleGoalsReached()
	{
		if (goalCompletionHandled)
		{
			setStatus(config.walkToBankAndLogoutWhenGoalsReached() ? "targets reached - stopping" : "targets reached");
			return;
		}

		if (!config.walkToBankAndLogoutWhenGoalsReached())
		{
			goalCompletionHandled = true;
			setStatus("targets reached - stopping");
			stopPlugin();
			return;
		}

		setStatus("targets reached - walking to bank");
		if (!Rs2Bank.walkToBankAndUseBank())
		{
			return;
		}

		Rs2Bank.closeBank();
		sleepUntil(() -> false, 600);

		setStatus("targets reached - logging out");
		logoutSafely();
		goalCompletionHandled = true;
		setStatus("targets reached - stopped");
		stopPlugin();
	}

	private void stopPlugin()
	{
		try
		{
			if (stopPluginCallback != null)
			{
				stopPluginCallback.run();
				return;
			}
		}
		catch (Exception ex)
		{
			lastError = ex.getClass().getSimpleName() + ": " + (ex.getMessage() == null ? "<no message>" : ex.getMessage());
			lastErrorMs = System.currentTimeMillis();
		}

		shutdown();
	}

	private boolean logoutSafely()
	{
		if (invokeStaticNoArg("net.runelite.client.plugins.microbot.util.player.Rs2Player", "logout")
				|| invokeStaticNoArg("net.runelite.client.plugins.microbot.util.player.Rs2Player", "logOut"))
		{
			return true;
		}

		try
		{
			Object logoutButton = Enum.valueOf((Class<Enum>) WidgetInfo.class.asSubclass(Enum.class), "LOGOUT_BUTTON");
			Class<?> rs2WidgetClass = Class.forName("net.runelite.client.plugins.microbot.util.widget.Rs2Widget");
			for (java.lang.reflect.Method method : rs2WidgetClass.getMethods())
			{
				if (!method.getName().toLowerCase(Locale.ENGLISH).contains("click") || method.getParameterCount() != 1)
				{
					continue;
				}

				if (method.getParameterTypes()[0].isAssignableFrom(WidgetInfo.class))
				{
					method.invoke(null, logoutButton);
					return true;
				}
			}
		}
		catch (Exception ignored)
		{
			// Fall through. Some Microbot/RuneLite builds expose logout through Rs2Player only.
		}

		return false;
	}

	private boolean invokeStaticNoArg(String className, String methodName)
	{
		try
		{
			Class<?> clazz = Class.forName(className);
			java.lang.reflect.Method method = clazz.getMethod(methodName);
			method.invoke(null);
			return true;
		}
		catch (Exception ignored)
		{
			return false;
		}
	}

	public long getOverlayRunningTimeMs()
	{
		long start = startedAtMs > 0L ? startedAtMs : overlayStartedAtMs;
		return start <= 0L ? 0L : System.currentTimeMillis() - start;
	}

	public String getOverlayAction()
	{
		refreshPaintState();
		return lastAction == null || lastAction.isEmpty() ? "-" : lastAction;
	}

	public String getOverlayTrainingSkill()
	{
		refreshPaintState();
		Skill skill = currentTrainingSkill != null ? currentTrainingSkill : selectTrainingSkill().orElse(null);
		return skill == null ? "-" : skill.getName();
	}

	public String getOverlayTargetName()
	{
		refreshPaintState();
		return lastTargetNpcName == null || lastTargetNpcName.isEmpty() ? "-" : lastTargetNpcName;
	}

	public WorldPoint getOverlayTargetLocation() { return lastTargetNpcLocation; }

	public int getOverlayTargetMaxHit() { return cachedTargetNpcMaxHit; }

	public long getOverlayLastTargetAgeMs() { return lastTargetUpdateMs <= 0L ? -1L : System.currentTimeMillis() - lastTargetUpdateMs; }

	public String getOverlayLastError() { return lastError == null || lastError.isEmpty() ? "-" : lastError; }

	public long getOverlayLastErrorAgeMs() { return lastErrorMs <= 0L ? -1L : System.currentTimeMillis() - lastErrorMs; }

	public String formatOverlayPoint(WorldPoint point) { return formatPoint(point); }

	public WorldPoint getOverlayAttackAreaTile1() { return getAttackAreaTile1(); }

	public WorldPoint getOverlayAttackAreaTile2() { return getAttackAreaTile2(); }

	public WorldPoint getOverlaySafeSpot() { return getSafeSpot(); }

	private boolean waitForRequiredAreaSetupBeforeBanking()
	{
		// Do not start any banking/restock/gear-bank flow until the user has finished
		// defining the standing tile and the attack area. Banking before area setup made
		// the script immediately walk away from the user while they were still trying to
		// right-click tiles.
		if (config.useSafeSpot() && !isConfiguredTileValid(getSafeSpot()))
		{
			setStatus("set center/safe spot tile before banking");
			return true;
		}

		if (!hasCompleteAttackArea())
		{
			setStatus("set attack area tile 1 and tile 2 before banking");
			return true;
		}

		return false;
	}

	private boolean shouldBankForSupplies()
	{
		boolean fullInventoryNeedsBank = shouldBankBecauseInventoryIsFull();
		boolean needsFood = config.useHealing()
				&& !config.foodName().trim().isEmpty()
				&& getConfiguredFoodCount() <= 0;
		boolean needsMagicRunes = shouldBankForMagicRunes();
		boolean needsHighAlchRunes = shouldBankForHighAlchRunes();

		if (fullInventoryNeedsBank)
		{
			setStatus("inventory full - banking");
		}
		else if (needsFood)
		{
			setStatus("out of food - banking");
		}
		else if (needsMagicRunes)
		{
			setStatus("missing magic runes - banking");
		}
		else if (needsHighAlchRunes)
		{
			setStatus("missing high alch runes - banking");
		}

		return fullInventoryNeedsBank || needsFood || needsMagicRunes || needsHighAlchRunes;
	}

	private boolean shouldBankBecauseInventoryIsFull()
	{
		if (!Rs2Inventory.isFull() || !isLootingEnabled())
		{
			return false;
		}

		// Bury first when a full inventory contains buryable bones. The next loop then
		// sees the freed slot and can continue looting instead of making a needless bank trip.
		if (config.buryBones() && getBuryableInventoryBone() != null)
		{
			return false;
		}

		// Once this run has successfully clicked an eligible ground drop, a full inventory
		// is no longer treated as a deliberate full supply setup. Bank it immediately.
		// This fixes the old food-count heuristic which could suppress banking forever
		// when loot filled the final free slots but the configured food count had not changed.
		if (lootCollectedSinceBank)
		{
			return true;
		}

		// Preserve the anti-loop guard only for a genuinely full startup/restock inventory
		// before any loot has been collected since the last bank trip.
		if (config.useHealing()
				&& !config.foodName().trim().isEmpty()
				&& lastFoodRestockCount > 0
				&& getConfiguredFoodCount() >= lastFoodRestockCount)
		{
			return false;
		}

		return true;
	}

	private void bankForSupplies()
	{
		setStatus(Rs2Inventory.isFull() ? "inventory full - banking" : "banking for supplies");
		lastFoodRestockCount = 0;
		clearPendingLoot();
		clearPendingBury();

		if (!Rs2Bank.walkToBankAndUseBank())
		{
			return;
		}

		depositAllExceptProtectedRunes();
		lootCollectedSinceBank = false;
		Skill gearSkill = currentTrainingSkill != null ? currentTrainingSkill : selectTrainingSkill().orElse(null);
		if (gearSkill != null)
		{
			equipGearFromOpenBank(gearSkill);
		}

		if (!withdrawRunesForSelectedSpell())
		{
			Rs2Bank.closeBank();
			stopPlugin();
			return;
		}
		if (!withdrawRunesForHighAlch())
		{
			Rs2Bank.closeBank();
			stopPlugin();
			return;
		}
		withdrawConfiguredFoodFromOpenBank();
		Rs2Bank.closeBank();
	}

	private void withdrawConfiguredFoodFromOpenBank()
	{
		if (!config.useHealing())
		{
			return;
		}

		String foodName = config.foodName().trim();
		if (foodName.isEmpty())
		{
			return;
		}

		int amountToWithdraw = Math.min(Rs2Inventory.emptySlotCount(), Math.max(0, config.foodAmount()));
		if (amountToWithdraw <= 0)
		{
			return;
		}

		if (!Rs2Bank.hasItem(foodName))
		{
			lastError = "missing food in bank: " + foodName;
			lastErrorMs = System.currentTimeMillis();
			return;
		}

		setStatus("withdrawing " + amountToWithdraw + " " + foodName);
		Rs2Bank.withdrawX(true, foodName, amountToWithdraw, true);
		sleepUntil(() -> getConfiguredFoodCount() >= amountToWithdraw, 2_500);
		lastFoodRestockCount = getConfiguredFoodCount();
	}

	private boolean shouldBankForMagicRunes()
	{
		return isMagicTheActiveTrainingSkill()
				&& !hasRunesForSelectedSpell(1);
	}

	private boolean isMagicTheActiveTrainingSkill()
	{
		if (!config.trainMagic() || getLevel(Skill.MAGIC) >= config.magicTarget())
		{
			return false;
		}

		if (currentTrainingSkill != null && getLevel(currentTrainingSkill) < getTarget(currentTrainingSkill))
		{
			return currentTrainingSkill == Skill.MAGIC;
		}

		return selectTrainingSkill().orElse(null) == Skill.MAGIC;
	}

	private boolean shouldBankForHighAlchRunes() { return config.highAlchLoot() && !hasHighAlchRunes(1); }

	private void depositAllExceptProtectedRunes()
	{
		Set<Integer> protectedRunes = new HashSet<>();

		// Combat runes are stackable. Keep every rune stack used by the configured spell
		// instead of depositing and immediately withdrawing it again on each bank trip.
		// Preserve the stack even when equipment currently supplies that element.
		if (config.trainMagic() && getLevel(Skill.MAGIC) < config.magicTarget())
		{
			getSpellRuneRequirements(config.magicSpell()).keySet().stream()
					.map(Runes::getItemId)
					.forEach(protectedRunes::add);
		}

		if (config.highAlchLoot())
		{
			protectedRunes.add(Runes.NATURE.getItemId());
			protectedRunes.add(Runes.FIRE.getItemId());
		}

        // Saved combat inventories often include potion doses. Old banking
        // deposited them and did not restore them, silently disabling potion
        // use after the first restock.
        if (config.usePotions())
        {
            for (Rs2ItemModel item : Rs2Inventory.all())
                if (item != null && !item.isNoted()
                        && KspAioFighterPotionPolicy.isSupportedPotion(item.getName()))
                    protectedRunes.add(item.getId());
        }

		if (protectedRunes.isEmpty())
		{
			Rs2Bank.depositAll();
			return;
		}

		Rs2Bank.depositAllExcept(protectedRunes.toArray(new Integer[0]));
	}

    private boolean isProtectedCombatRune(int id)
    {
        if (config.highAlchLoot()
                && (id == Runes.NATURE.getItemId() || id == Runes.FIRE.getItemId()))
            return true;
        return config.trainMagic() && getLevel(Skill.MAGIC) < config.magicTarget()
                && getSpellRuneRequirements(config.magicSpell()).keySet().stream()
                        .anyMatch(rune -> rune.getItemId() == id);
    }

	private boolean withdrawRunesForHighAlch()
	{
		if (!config.highAlchLoot())
		{
			return true;
		}

		List<String> missingRunes = getMissingRunesFromBankForHighAlch();
		if (!missingRunes.isEmpty())
		{
			reportMissingMagicRunes(missingRunes);
			return false;
		}

		withdrawAllAvailableRune(Runes.NATURE);
		if (!isRuneCoveredByEquipment(Runes.FIRE))
		{
			withdrawAllAvailableRune(Runes.FIRE);
		}
		return true;
	}

	private List<String> getMissingRunesFromBankForHighAlch()
	{
		if (!config.highAlchLoot())
		{
			return List.of();
		}

		List<String> missingRunes = new ArrayList<>();
		int natureDeficit = HIGH_ALCH_NATURE_RUNES_PER_CAST - runeQuantity(Runes.NATURE);
		if (natureDeficit > 0 && !Rs2Bank.hasItem(Runes.NATURE.getItemId()))
		{
			missingRunes.add(formatRuneName(Runes.NATURE) + " x" + natureDeficit);
		}

		if (!isRuneCoveredByEquipment(Runes.FIRE))
		{
			int fireDeficit = HIGH_ALCH_FIRE_RUNES_PER_CAST - runeQuantity(Runes.FIRE);
			if (fireDeficit > 0 && !Rs2Bank.hasItem(Runes.FIRE.getItemId()))
			{
				missingRunes.add(formatRuneName(Runes.FIRE) + " x" + fireDeficit);
			}
		}
		return missingRunes;
	}

	private boolean hasHighAlchRunes(int casts)
	{
		boolean hasNatureRunes = runeQuantity(Runes.NATURE) >= HIGH_ALCH_NATURE_RUNES_PER_CAST * casts;
		boolean hasFireRunes = isRuneCoveredByEquipment(Runes.FIRE)
				|| runeQuantity(Runes.FIRE) >= HIGH_ALCH_FIRE_RUNES_PER_CAST * casts;
		return hasNatureRunes && hasFireRunes;
	}

	private Map<Runes, Integer> getSpellRuneRequirements(Rs2CombatSpells spell)
	{
		Map<Runes, Integer> requirements = new LinkedHashMap<>(spell.getRequiredRunes());
		String spellName = spell.name().toUpperCase(Locale.ENGLISH);

		// Some Microbot builds expose an empty/incomplete rune map for strike spells.
		// Keep an explicit fallback so Magic banking always withdraws the real runes.
		if (spellName.contains("WIND_STRIKE"))
		{
			requirements.put(Runes.AIR, 1);
			requirements.put(Runes.MIND, 1);
		}
		else if (spellName.contains("WATER_STRIKE"))
		{
			requirements.put(Runes.WATER, 1);
			requirements.put(Runes.AIR, 1);
			requirements.put(Runes.MIND, 1);
		}
		else if (spellName.contains("EARTH_STRIKE"))
		{
			requirements.put(Runes.EARTH, 2);
			requirements.put(Runes.AIR, 1);
			requirements.put(Runes.MIND, 1);
		}
		else if (spellName.contains("FIRE_STRIKE"))
		{
			requirements.put(Runes.FIRE, 3);
			requirements.put(Runes.AIR, 2);
			requirements.put(Runes.MIND, 1);
		}

		return requirements;
	}

	private boolean withdrawRunesForSelectedSpell()
	{
		if (!isMagicTheActiveTrainingSkill())
		{
			return true;
		}

		List<String> missingRunes = getMissingRunesFromBankForSelectedSpell();
		if (!missingRunes.isEmpty())
		{
			reportMissingMagicRunes(missingRunes);
			return false;
		}

		Rs2CombatSpells spell = config.magicSpell();
		for (Map.Entry<Runes, Integer> runeRequirement : getSpellRuneRequirements(spell).entrySet())
		{
			Runes rune = runeRequirement.getKey();
			if (isRuneCoveredByEquipment(rune))
			{
				continue;
			}

			withdrawAllAvailableRune(rune);
		}
		return true;
	}

	private List<String> getMissingRunesFromBankForSelectedSpell()
	{
		if (!isMagicTheActiveTrainingSkill())
		{
			return List.of();
		}

		List<String> missingRunes = new ArrayList<>();
		for (Map.Entry<Runes, Integer> runeRequirement : getSpellRuneRequirements(config.magicSpell()).entrySet())
		{
			Runes rune = runeRequirement.getKey();
			if (isRuneCoveredByEquipment(rune))
			{
				continue;
			}

			int requiredAmount = runeRequirement.getValue();
			int deficit = requiredAmount - runeQuantity(rune);
			if (deficit > 0 && !Rs2Bank.hasItem(rune.getItemId()))
			{
				missingRunes.add(formatRuneName(rune) + " x" + deficit);
			}
		}
		return missingRunes;
	}

	private void withdrawAllAvailableRune(Runes rune)
	{
		if (!Rs2Bank.hasItem(rune.getItemId()))
		{
			return;
		}

		int before = runeQuantity(rune);
		setStatus("withdrawing all " + formatRuneName(rune));
		boolean withdrawn = invokeBankWithdrawAll(rune.getItemId()) || invokeBankWithdrawAll(formatRuneName(rune));
		if (!withdrawn)
		{
			Rs2Bank.withdrawX(rune.getItemId(), Integer.MAX_VALUE);
		}
		sleepUntil(() -> runeQuantity(rune) > before || !Rs2Bank.hasItem(rune.getItemId()), 2_500);
	}

	private void withdrawRuneDeficit(Runes rune, int requiredAmount)
	{
		int deficit = requiredAmount - runeQuantity(rune);
		if (deficit > 0 && Rs2Bank.hasItem(rune.getItemId()))
		{
			Rs2Bank.withdrawX(rune.getItemId(), deficit);
			sleepUntil(() -> runeQuantity(rune) >= requiredAmount, 2_000);
		}
	}

	private String formatRuneName(Runes rune)
	{
		String name = rune.name().toLowerCase(Locale.ENGLISH).replace('_', ' ');
		return name.substring(0, 1).toUpperCase(Locale.ENGLISH) + name.substring(1) + " rune";
	}

	private void reportMissingMagicRunes(List<String> missingRunes)
	{
		lastError = "magic runes not found in bank: " + String.join(", ", missingRunes);
		lastErrorMs = System.currentTimeMillis();
		Microbot.log("KSP AIO Fighter " + lastError);
		showMissingRunesMessageBox(missingRunes);
	}

	private void showMissingRunesMessageBox(List<String> missingRunes)
	{
		if (!missingRuneDialogShown.compareAndSet(false, true))
		{
			return;
		}

		String message = "KSP AIO Fighter cannot find the rune(s) it needs for the configured Magic spell:"
				+ System.lineSeparator() + System.lineSeparator()
				+ String.join(System.lineSeparator(), missingRunes)
				+ System.lineSeparator() + System.lineSeparator()
				+ "Add the rune(s), equip a matching elemental staff, or change spell, then start the plugin again.";

		SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(
				null,
				message,
				"KSP AIO Fighter - Missing Magic Runes",
				JOptionPane.ERROR_MESSAGE));
	}

	private boolean hasRunesForSelectedSpell(int casts)
	{
		return getSpellRuneRequirements(config.magicSpell()).entrySet().stream()
				.allMatch(runeRequirement -> isRuneCoveredByEquipment(runeRequirement.getKey())
						|| runeQuantity(runeRequirement.getKey()) >= runeRequirement.getValue() * casts);
	}

	private int runeQuantity(Runes rune) { return rune == null ? 0 : Rs2Inventory.itemQuantity(rune.getItemId()); }

	private boolean isRuneCoveredByEquipment(Runes rune)
	{
		if (rune == null) return false;

		// Prefer Microbot's canonical item-ID mappings. This avoids staff-name/cache
		// mismatches and automatically covers combination staves such as Twinflame.
		for (Rs2Staff staff : Rs2Staff.values())
		{
			if (staff != Rs2Staff.NONE && staff.getRunes().contains(rune)
					&& Rs2Equipment.isWearing(staff.getItemID())) return true;
		}
		for (Rs2Tome tome : Rs2Tome.values())
		{
			if (tome != Rs2Tome.NONE && tome.getRunes().contains(rune)
					&& Rs2Equipment.isWearing(tome.getItemID())) return true;
		}

		// Keep the old name fallback for valid rune sources not yet present in the
		// Microbot enum (for example Kodai wand in the water list).
		String[] staffNames = ELEMENTAL_STAFF_NAMES.get(rune);
		return staffNames != null && Rs2Equipment.isWearing(staffNames);
	}

	private boolean healIfNeeded()
	{
		if (!config.useHealing() || config.foodName().trim().isEmpty())
		{
			return false;
		}

		int currentHp = Rs2Player.getBoostedSkillLevel(Skill.HITPOINTS);
		int maxHp = Rs2Player.getRealSkillLevel(Skill.HITPOINTS);
		int healAt = Math.max(1, Math.min(maxHp - 1, Math.max(1, cachedTargetNpcMaxHit) + getConfiguredFoodHeal()));
		if (currentHp > healAt || getConfiguredFoodCount() <= 0)
		{
			return false;
		}

		String action = config.foodName().equalsIgnoreCase("Jug of wine") ? "drink" : "eat";
		if (Rs2Inventory.interact(config.foodName(), action, true))
		{
			sleepUntil(() -> Rs2Player.getBoostedSkillLevel(Skill.HITPOINTS) > currentHp, 2_000);
            return true;
		}
        return false;
	}

    /**
     * Consume a matching carried combat potion whenever the relevant boost
     * expires. For melee, an Attack training task may benefit from Strength
     * and Defence boosts as well: inspect the entire melee group.
     *
     * Returns true when an interaction was dispatched or is still settling,
     * allowing the caller to avoid overlapping combat/loot/alch clicks.
     */
    private boolean drinkPotionIfUnboosted(Skill skill)
    {
        if (!config.usePotions() || Rs2Bank.isOpen()) return false;

        long now = System.currentTimeMillis();
        if (lastPotionDispatchAtMs > 0L
                && now - lastPotionDispatchAtMs < POTION_DISPATCH_GUARD_MS)
            return true;
        if (!actionThrottle.ready(KspAioFighterActionThrottle.Action.POTION_CHECK,
                now, POTION_CHECK_INTERVAL_MS)) return false;

        KspAioFighterPotionPolicy.Style style;
        if (MELEE_SKILLS.contains(skill)) style = KspAioFighterPotionPolicy.Style.MELEE;
        else if (skill == Skill.RANGED) style = KspAioFighterPotionPolicy.Style.RANGED;
        else if (skill == Skill.MAGIC) style = KspAioFighterPotionPolicy.Style.MAGIC;
        else return false;

        List<Rs2ItemModel> available = Rs2Inventory.all(item -> item != null
                && !item.isNoted() && KspAioFighterPotionPolicy.isSupportedPotion(item.getName()));
        if (available.isEmpty()) return false;

        int[] boosts = {
                Rs2Player.getBoostedSkillLevel(Skill.ATTACK) - Rs2Player.getRealSkillLevel(Skill.ATTACK),
                Rs2Player.getBoostedSkillLevel(Skill.STRENGTH) - Rs2Player.getRealSkillLevel(Skill.STRENGTH),
                Rs2Player.getBoostedSkillLevel(Skill.DEFENCE) - Rs2Player.getRealSkillLevel(Skill.DEFENCE),
                Rs2Player.getBoostedSkillLevel(Skill.RANGED) - Rs2Player.getRealSkillLevel(Skill.RANGED),
                Rs2Player.getBoostedSkillLevel(Skill.MAGIC) - Rs2Player.getRealSkillLevel(Skill.MAGIC)
        };
        List<String> names = available.stream().map(Rs2ItemModel::getName).collect(Collectors.toList());
        String chosen = KspAioFighterPotionPolicy.choose(names, style, boosts,
                Rs2Player.getBoostedSkillLevel(Skill.HITPOINTS) >= MIN_HP_TO_DRINK_DIVINE);
        if (chosen == null) return false;

        for (Rs2ItemModel potion : available)
        {
            if (!chosen.equalsIgnoreCase(potion.getName())) continue;
            if (Rs2Inventory.interact(potion, "Drink"))
            {
                lastPotionDispatchAtMs = System.currentTimeMillis();
                setStatus("drinking " + potion.getName());
                Microbot.log("KSP AIO Fighter: potion interaction dispatched: "
                        + potion.getName() + " | combat style=" + style);
                return true;
            }
            lastError = "Potion interaction rejected: " + potion.getName();
            lastErrorMs = System.currentTimeMillis();
            return false;
        }
        return false;
    }

	private int getConfiguredFoodCount() { return Rs2Inventory.count(config.foodName(), true); }

	private int getConfiguredFoodHeal()
	{
		return Arrays.stream(Rs2Food.values())
				.filter(food -> food.getName().equalsIgnoreCase(config.foodName()))
				.map(Rs2Food::getHeal)
				.findFirst()
				.orElse(config.unknownFoodHeal());
	}

	private int getNpcMaxHit(Rs2NpcModel npc)
	{
		if (npc == null)
		{
			return 1;
		}

		try
		{
			Rs2NpcStats stats = Rs2NpcManager.getStats(npc.getId());
			Integer maxHit = stats == null ? null : stats.getMaxHit();
			return maxHit == null ? 1 : Math.max(1, maxHit);
		}
		catch (Exception ex)
		{
			return 1;
		}
	}

	private boolean moveToSafeSpotIfNeeded()
	{
		if (!config.useSafeSpot())
		{
			return false;
		}

		WorldPoint safeSpot = getSafeSpot();
		if (!isConfiguredTileValid(safeSpot))
		{
			setStatus("set safe spot tile");
			return true;
		}

		// The attack area is the hard movement boundary. Safe-spot mode may choose the
		// standing tile, but it must never pull the player back outside the configured
		// rectangle after an out-of-area loot pickup. Clamp an external safe spot to the
		// nearest tile inside the attack area instead.
		if (config.useAttackArea() && hasCompleteAttackArea() && !isInsideConfiguredArea(safeSpot))
		{
			safeSpot = getNearestPointInsideConfiguredArea(safeSpot);
		}

		WorldPoint playerLocation = Rs2Player.getWorldLocation();
		if (playerLocation == null || playerLocation.equals(safeSpot))
		{
			return false;
		}

		if (!canRetryWalk(lastSafeSpotWalkAttemptMs))
		{
			setStatus("returning to safe spot");
			return true;
		}

		lastSafeSpotWalkAttemptMs = System.currentTimeMillis();
		Rs2Walker.walkTo(safeSpot, 0);
		setStatus("returning to safe spot " + formatPoint(safeSpot));
		return true;
	}

	private boolean moveToAttackAreaCenterIfNeeded()
	{
		if (!config.useAttackArea())
		{
			return false;
		}

		// Do not interrupt an active fight just because melee movement temporarily
		// carried the player outside the configured rectangle. The target itself is
		// already filtered to the configured attack area before we click Attack.
		if (Rs2Player.isInCombat() || Rs2Player.isInteracting())
		{
			return false;
		}

		// Safe spot mode intentionally owns the standing tile. Otherwise the script would
		// bounce between the safe spot and the attack-area center when both are enabled.
		if (config.useSafeSpot())
		{
			return false;
		}

		if (!hasCompleteAttackArea())
		{
			setStatus("set attack area tile 1 and tile 2");
			return true;
		}

		WorldPoint playerLocation = Rs2Player.getWorldLocation();
		if (playerLocation == null)
		{
			return false;
		}

		if (isInsideConfiguredArea(playerLocation))
		{
			attackAreaReturnTarget = null;
			rejectedAttackAreaTiles.clear();
			return false;
		}

		// Resolve only standable tiles, and never retry a walker-rejected destination.
		if (!isConfiguredTileValid(attackAreaReturnTarget)
				|| !isInsideConfiguredArea(attackAreaReturnTarget)
				|| rejectedAttackAreaTiles.contains(attackAreaReturnTarget)
				|| !isLoadedTileWalkable(attackAreaReturnTarget))
		{
			attackAreaReturnTarget = getRandomPointInsideConfiguredArea();
		}

		WorldPoint returnPoint = attackAreaReturnTarget;
		if (returnPoint == null)
		{
			setStatus("no walkable return tile available inside attack area");
			return true;
		}

		if (!canRetryWalk(lastAttackAreaWalkAttemptMs))
		{
			setStatus("returning to attack area " + formatPoint(returnPoint));
			return true;
		}

		lastAttackAreaWalkAttemptMs = System.currentTimeMillis();
		if (!Rs2Walker.walkTo(returnPoint, ATTACK_AREA_WALK_DISTANCE))
		{
			rejectedAttackAreaTiles.add(returnPoint);
			attackAreaReturnTarget = null;
			log.warn("[KSP AIO Fighter] Attack-area return rejected: {} (excluded for this return)", returnPoint);
			setStatus("return tile unreachable; choosing another inside attack area");
			return true;
		}
		setStatus("returning to attack area " + formatPoint(returnPoint));
		return true;
	}

	/**
	 * Choose a tile from the configured rectangle, filtering collision flags for
	 * loaded scene tiles. Off-scene tiles are validated again when the walker
	 * processes them; a rejected tile is never selected twice during this return.
	 */
	private WorldPoint getRandomPointInsideConfiguredArea()
	{
		WorldPoint tile1 = getAttackAreaTile1();
		WorldPoint tile2 = getAttackAreaTile2();
		if (!isConfiguredTileValid(tile1) || !isConfiguredTileValid(tile2) || tile1.getPlane() != tile2.getPlane())
		{
			return null;
		}
		int minX = Math.min(tile1.getX(), tile2.getX());
		int maxX = Math.max(tile1.getX(), tile2.getX());
		int minY = Math.min(tile1.getY(), tile2.getY());
		int maxY = Math.max(tile1.getY(), tile2.getY());
		long width = (long) maxX - minX + 1;
		long height = (long) maxY - minY + 1;
		long total = width * height;
		if (total <= 0)
		{
			return null;
		}
		// Bound search work for large rectangles; exhaustive for typical small areas.
		int attempts = (int) Math.min(total, 256L);
		long offset = ThreadLocalRandom.current().nextLong(total);
		long step = total > 1 ? total - 1 : 1; // coprime: visit unique tiles
		for (int i = 0; i < attempts; i++)
		{
			long index = (offset + i * step) % total;
			WorldPoint candidate = new WorldPoint(minX + (int) (index % width),
					minY + (int) (index / width), tile1.getPlane());
			if (!rejectedAttackAreaTiles.contains(candidate) && isLoadedTileWalkable(candidate))
			{
				return candidate;
			}
		}
		return null;
	}

	private boolean isLoadedTileWalkable(WorldPoint point)
	{
		try
		{
			var local = Rs2LocalPoint.fromWorldInstance(point);
			// A missing local projection means the destination is outside the loaded scene.
			// Defer its collision validation to the world walker.
			return local == null || Rs2Tile.isWalkable(local);
		}
		catch (Exception e)
		{
			log.debug("[KSP AIO Fighter] Collision lookup unavailable for {}", point, e);
			return true;
		}
	}

	private WorldPoint getNearestPointInsideConfiguredArea(WorldPoint playerLocation)
	{
		WorldPoint tile1 = getAttackAreaTile1();
		WorldPoint tile2 = getAttackAreaTile2();
		if (playerLocation == null || !isConfiguredTileValid(tile1) || !isConfiguredTileValid(tile2)
				|| tile1.getPlane() != tile2.getPlane())
		{
			return getAttackAreaCenterFromTiles();
		}

		int minX = Math.min(tile1.getX(), tile2.getX());
		int maxX = Math.max(tile1.getX(), tile2.getX());
		int minY = Math.min(tile1.getY(), tile2.getY());
		int maxY = Math.max(tile1.getY(), tile2.getY());
		int x = Math.max(minX, Math.min(maxX, playerLocation.getX()));
		int y = Math.max(minY, Math.min(maxY, playerLocation.getY()));
		return new WorldPoint(x, y, tile1.getPlane());
	}

	private boolean canRetryWalk(long lastWalkAttemptMs) { return System.currentTimeMillis() - lastWalkAttemptMs >= WALK_RETRY_MS; }

	private String formatPoint(WorldPoint point)
	{
		if (point == null)
		{
			return "<unset>";
		}
		return "(" + point.getX() + ", " + point.getY() + ", " + point.getPlane() + ")";
	}

	private boolean isInsideAttackArea(Rs2NpcModel npc) { return npc != null && isInsideAttackArea(npc.getWorldLocation()); }

	private boolean isInsideAttackArea(WorldPoint point)
	{
		if (!config.useAttackArea())
		{
			return true;
		}

		return isInsideConfiguredArea(point);
	}

	private boolean isInsideConfiguredArea(WorldPoint point)
	{
		WorldPoint tile1 = getAttackAreaTile1();
		WorldPoint tile2 = getAttackAreaTile2();
		if (point == null || !isConfiguredTileValid(tile1) || !isConfiguredTileValid(tile2) || tile1.getPlane() != tile2.getPlane())
		{
			return false;
		}

		int minX = Math.min(tile1.getX(), tile2.getX());
		int maxX = Math.max(tile1.getX(), tile2.getX());
		int minY = Math.min(tile1.getY(), tile2.getY());
		int maxY = Math.max(tile1.getY(), tile2.getY());

		return point.getPlane() == tile1.getPlane()
				&& point.getX() >= minX
				&& point.getX() <= maxX
				&& point.getY() >= minY
				&& point.getY() <= maxY;
	}

	private boolean hasCompleteAttackArea()
	{
		WorldPoint tile1 = getAttackAreaTile1();
		WorldPoint tile2 = getAttackAreaTile2();
		return isConfiguredTileValid(tile1)
				&& isConfiguredTileValid(tile2)
				&& tile1.getPlane() == tile2.getPlane();
	}

	private boolean isInsidePlayerAttackSquare(Rs2NpcModel npc)
	{
		return isInsideSquare(npc.getWorldLocation(), Rs2Player.getWorldLocation(), config.attackRadius());
	}

	private boolean isInsideSquare(WorldPoint point, WorldPoint center, int radius)
	{
		return point != null
				&& center != null
				&& point.getPlane() == center.getPlane()
				&& Math.abs(point.getX() - center.getX()) <= radius
				&& Math.abs(point.getY() - center.getY()) <= radius;
	}

	private WorldPoint getSafeSpot()
	{
        return getAreaTiles().safeSpot;
	}

	private WorldPoint getAttackAreaCenterFromTiles()
	{
		WorldPoint tile1 = getAttackAreaTile1();
		WorldPoint tile2 = getAttackAreaTile2();
		if (!isConfiguredTileValid(tile1) || !isConfiguredTileValid(tile2) || tile1.getPlane() != tile2.getPlane())
		{
			return null;
		}

		return new WorldPoint((tile1.getX() + tile2.getX()) / 2, (tile1.getY() + tile2.getY()) / 2, tile1.getPlane());
	}

	private WorldPoint getAttackAreaTile1() { return getAreaTiles().tile1; }
    private WorldPoint getAttackAreaTile2() { return getAreaTiles().tile2; }

    private AreaTileSnapshot getAreaTiles()
    {
        long now = System.currentTimeMillis();
        AreaTileSnapshot snapshot = areaTileSnapshot;
        if (snapshot != null && now - snapshot.readAtMs < AREA_CONFIG_CACHE_MS)
            return snapshot;

        AreaTileSnapshot refreshed = new AreaTileSnapshot(
                new WorldPoint(getHiddenConfigInt("safeSpotX"), getHiddenConfigInt("safeSpotY"),
                        getHiddenConfigInt("safeSpotPlane")),
                new WorldPoint(getHiddenConfigInt("attackAreaTile1X"), getHiddenConfigInt("attackAreaTile1Y"),
                        getHiddenConfigInt("attackAreaTile1Plane")),
                new WorldPoint(getHiddenConfigInt("attackAreaTile2X"), getHiddenConfigInt("attackAreaTile2Y"),
                        getHiddenConfigInt("attackAreaTile2Plane")), now);
        areaTileSnapshot = refreshed;
        return refreshed;
    }

    private static final class AreaTileSnapshot
    {
        final WorldPoint safeSpot;
        final WorldPoint tile1;
        final WorldPoint tile2;
        final long readAtMs;

        AreaTileSnapshot(WorldPoint safeSpot, WorldPoint tile1, WorldPoint tile2, long readAtMs)
        {
            this.safeSpot = safeSpot;
            this.tile1 = tile1;
            this.tile2 = tile2;
            this.readAtMs = readAtMs;
        }
    }

	private int getHiddenConfigInt(String key)
	{
		Integer value = configManager.getConfiguration(KspAioFighterConfig.GROUP, key, Integer.class);
		return value == null ? 0 : value;
	}

	private boolean isConfiguredTileValid(WorldPoint worldPoint) { return worldPoint != null && worldPoint.getX() > 0 && worldPoint.getY() > 0; }
	private Optional<Skill> selectTrainingSkill()
	{
		Skill current = currentTrainingSkill;
		if (current != null
				&& isTrainingSkillEnabled(current)
				&& getLevel(current) < getTarget(current))
		{
			return Optional.of(current);
		}

		if (config.trainAttack() && getLevel(Skill.ATTACK) < getTarget(Skill.ATTACK))
		{
			return Optional.of(Skill.ATTACK);
		}
		if (config.trainStrength() && getLevel(Skill.STRENGTH) < getTarget(Skill.STRENGTH))
		{
			return Optional.of(Skill.STRENGTH);
		}
		if (config.trainDefence() && getLevel(Skill.DEFENCE) < getTarget(Skill.DEFENCE))
		{
			return Optional.of(Skill.DEFENCE);
		}
		if (config.trainRanged() && getLevel(Skill.RANGED) < getTarget(Skill.RANGED))
		{
			return Optional.of(Skill.RANGED);
		}
		if (config.trainMagic() && getLevel(Skill.MAGIC) < getTarget(Skill.MAGIC))
		{
			return Optional.of(Skill.MAGIC);
		}
		return Optional.empty();
	}

	private boolean isTrainingSkillEnabled(Skill skill)
	{
		switch (skill)
		{
			case ATTACK:
				return config.trainAttack();
			case STRENGTH:
				return config.trainStrength();
			case DEFENCE:
				return config.trainDefence();
			case RANGED:
				return config.trainRanged();
			case MAGIC:
				return config.trainMagic();
			default:
				return false;
		}
	}

	private int getTarget(Skill skill)
	{
		switch (skill)
		{
			case ATTACK:
				return config.attackTarget();
			case STRENGTH:
				return config.strengthTarget();
			case DEFENCE:
				return config.defenceTarget();
			case RANGED:
				return config.rangedTarget();
			case MAGIC:
				return config.magicTarget();
			default:
				return 99;
		}
	}

	private int getLevel(Skill skill) { return Microbot.getClient().getRealSkillLevel(skill); }

	private void equipGearFor(Skill skill)
	{
        if (!actionThrottle.ready(KspAioFighterActionThrottle.Action.GEAR_CHECK,
                System.currentTimeMillis(), GEAR_CHECK_INTERVAL_MS)) return;
		List<String> gearItems = getGearList(skill);
		if (gearItems.isEmpty())
		{
			return;
		}

		List<String> missingConfiguredGear = gearItems.stream()
				.filter(itemName -> !itemName.isEmpty())
				.filter(itemName -> !isConfiguredGearSatisfied(itemName) && !Rs2Inventory.hasItem(itemName))
				.collect(Collectors.toList());

		if (!missingConfiguredGear.isEmpty() && config.bankForGear())
		{
			if (!canRetryGearBank(skill))
			{
				setStatus("missing gear, waiting before bank retry: " + String.join(", ", missingConfiguredGear));
				return;
			}

			lastGearBankAttemptMs = System.currentTimeMillis();
			lastGearBankSkill = skill;
			bankForGearSetup(skill, missingConfiguredGear);
			return;
		}

		for (String itemName : gearItems)
		{
			if (!itemName.isEmpty() && !isConfiguredGearSatisfied(itemName) && Rs2Inventory.hasItem(itemName))
			{
				equipFromInventory(itemName);
			}
		}
	}

	private boolean isConfiguredGearSatisfied(String itemName)
	{
		if (itemName == null || itemName.trim().isEmpty())
		{
			return false;
		}

		// Rs2Equipment.isWearing can fail for the ammo slot on some Microbot/RuneLite builds.
		// Fall back to a direct name scan without stream/map/lowercase allocations.
		if (Rs2Equipment.isWearing(itemName))
		{
			return true;
		}

		String wanted = itemName.trim();
		for (Rs2ItemModel item : Rs2Equipment.items())
		{
			String equippedName = item == null ? null : item.getName();
			if (equippedName != null && wanted.equalsIgnoreCase(equippedName.trim()))
			{
				return true;
			}
		}
		return false;
	}

	private String normalizeItemName(String itemName) { return itemName == null ? "" : itemName.trim().toLowerCase(Locale.ENGLISH); }

	private boolean isGearMarkedUnavailable(String itemName) { return unavailableGearThisRun.contains(normalizeItemName(itemName)); }

	private boolean canRetryGearBank(Skill skill)
	{
		return lastGearBankSkill != skill || System.currentTimeMillis() - lastGearBankAttemptMs >= GEAR_BANK_RETRY_MS;
	}

	private void bankForGearSetup(Skill skill, List<String> missingGearBeforeBank)
	{
		if (!Rs2Bank.walkToBankAndUseBank())
		{
			return;
		}

		setStatus("banking for " + skill.getName() + " gear");
		lastFoodRestockCount = 0;
		if (reportMissingGearNotAvailableInBank(missingGearBeforeBank))
		{
			Rs2Bank.closeBank();
			stopPlugin();
			return;
		}

        depositAllExceptProtectedRunes();
		lootCollectedSinceBank = false;
        sleepUntil(() -> Rs2Inventory.all().stream().noneMatch(item ->
                item != null
                        && !(config.usePotions() && KspAioFighterPotionPolicy.isSupportedPotion(item.getName()))
                        && !isProtectedCombatRune(item.getId())), 1_800);
		depositEquippedItemsFromBank();
		equipGearFromOpenBank(skill);
		reportGearStillMissingAfterBank(skill);
		if (skill == Skill.MAGIC && !withdrawRunesForSelectedSpell())
		{
			Rs2Bank.closeBank();
			stopPlugin();
			return;
		}
		if (!withdrawRunesForHighAlch())
		{
			Rs2Bank.closeBank();
			stopPlugin();
			return;
		}
		withdrawConfiguredFoodFromOpenBank();
		Rs2Bank.closeBank();
	}

	private boolean reportMissingGearNotAvailableInBank(List<String> missingGearBeforeBank)
	{
		List<String> missingFromBank = missingGearBeforeBank.stream()
				.filter(itemName -> !isConfiguredGearSatisfied(itemName))
				.filter(itemName -> !Rs2Inventory.hasItem(itemName))
				.filter(itemName -> !Rs2Bank.hasItem(itemName))
				.collect(Collectors.toList());

		if (missingFromBank.isEmpty())
		{
			return false;
		}

		lastError = "configured gear not found in bank: " + String.join(", ", missingFromBank);
		lastErrorMs = System.currentTimeMillis();
		Microbot.log("KSP AIO Fighter " + lastError);
		showMissingGearMessageBox(missingFromBank);
		return true;
	}

	private void showMissingGearMessageBox(List<String> missingItems)
	{
		if (!missingGearDialogShown.compareAndSet(false, true))
		{
			return;
		}

		String message = "KSP AIO Fighter cannot find the configured gear item(s) it needs in your bank:"
				+ System.lineSeparator() + System.lineSeparator()
				+ String.join(System.lineSeparator(), missingItems)
				+ System.lineSeparator() + System.lineSeparator()
				+ "Add the item(s) to your bank or remove/fix them in the gear config, then start the plugin again.";

		SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(
				null,
				message,
				"KSP AIO Fighter - Missing Gear",
				JOptionPane.ERROR_MESSAGE));
	}

	private void reportGearStillMissingAfterBank(Skill skill)
	{
		List<String> stillMissing = getGearList(skill).stream()
				.filter(itemName -> !itemName.isEmpty())
				.filter(itemName -> !isConfiguredGearSatisfied(itemName) && !Rs2Inventory.hasItem(itemName))
				.collect(Collectors.toList());

		if (!stillMissing.isEmpty())
		{
			lastError = "gear still missing after bank: " + String.join(", ", stillMissing);
			lastErrorMs = System.currentTimeMillis();
			Microbot.log("KSP AIO Fighter " + lastError);
		}
	}

	private void equipGearFromOpenBank(Skill skill)
	{
		for (String itemName : getGearList(skill))
		{
			if (itemName.isEmpty() || isConfiguredGearSatisfied(itemName) || !Rs2Bank.hasItem(itemName))
			{
				continue;
			}

			if (isRangedAmmoName(itemName))
			{
				withdrawAllAndEquipAmmo(itemName);
				continue;
			}

			Rs2Bank.withdrawAndEquip(itemName);
			sleepUntil(() -> isConfiguredGearSatisfied(itemName), 2_500);
		}
	}

	private void withdrawAllAndEquipAmmo(String itemName)
	{
		setStatus("withdrawing all " + itemName);
		boolean withdrawn = invokeBankWithdrawAll(itemName);
		if (!withdrawn)
		{
			try
			{
				Rs2Bank.withdrawX(true, itemName, Integer.MAX_VALUE, true);
				withdrawn = true;
			}
			catch (Exception ex)
			{
				lastError = "ammo withdraw failed: " + itemName;
				lastErrorMs = System.currentTimeMillis();
			}
		}

		if (!withdrawn)
		{
			return;
		}

		sleepUntil(() -> Rs2Inventory.hasItem(itemName), 2_500);
		equipFromInventory(itemName);
	}

	private boolean invokeBankWithdrawAll(Object item)
	{
		String[] methodNames = {"withdrawAll", "withdrawAllItem", "withdrawAllItems"};
		Class<?> bankClass = Rs2Bank.class;
		for (String methodName : methodNames)
		{
			for (java.lang.reflect.Method method : bankClass.getMethods())
			{
				if (!method.getName().equals(methodName))
				{
					continue;
				}

				try
				{
					Class<?>[] parameterTypes = method.getParameterTypes();
					if (parameterTypes.length == 1 && canPassWithdrawArgument(parameterTypes[0], item))
					{
						Object result = method.invoke(null, coerceWithdrawArgument(parameterTypes[0], item));
						return !(result instanceof Boolean) || (Boolean) result;
					}
					if (parameterTypes.length == 2 && canPassWithdrawArgument(parameterTypes[0], item) && parameterTypes[1] == boolean.class)
					{
						Object result = method.invoke(null, coerceWithdrawArgument(parameterTypes[0], item), true);
						return !(result instanceof Boolean) || (Boolean) result;
					}
				}
				catch (Exception ignored)
				{
					// Try the next signature/method name.
				}
			}
		}
		return false;
	}

	private boolean canPassWithdrawArgument(Class<?> parameterType, Object item)
	{
		return (parameterType == String.class && item instanceof String)
				|| ((parameterType == int.class || parameterType == Integer.class) && item instanceof Integer);
	}

	private Object coerceWithdrawArgument(Class<?> parameterType, Object item) { return parameterType == String.class ? String.valueOf(item) : item; }

	private boolean isRangedAmmoName(String itemName)
	{
		String normalized = itemName == null ? "" : itemName.trim().toLowerCase(Locale.ENGLISH);
		return normalized.endsWith(" arrow")
				|| normalized.endsWith(" arrows")
				|| normalized.endsWith(" bolt")
				|| normalized.endsWith(" bolts")
				|| normalized.endsWith(" dart")
				|| normalized.endsWith(" darts")
				|| normalized.endsWith(" knife")
				|| normalized.endsWith(" knives")
				|| normalized.endsWith(" javelin")
				|| normalized.endsWith(" javelins")
				|| normalized.endsWith(" thrownaxe")
				|| normalized.endsWith(" thrownaxes")
				|| normalized.contains("chinchompa")
				|| normalized.equals("toktz-xil-ul");
	}

	private void depositEquippedItemsFromBank()
	{
		if (Rs2Equipment.items().isEmpty())
		{
			return;
		}

		if (invokeStaticNoArg("net.runelite.client.plugins.microbot.util.bank.Rs2Bank", "depositEquipment")
				|| invokeStaticNoArg("net.runelite.client.plugins.microbot.util.bank.Rs2Bank", "depositWornItems")
				|| invokeStaticNoArg("net.runelite.client.plugins.microbot.util.bank.Rs2Bank", "depositWornEquipment")
				|| invokeStaticNoArg("net.runelite.client.plugins.microbot.util.bank.Rs2Bank", "depositAllEquipment")
				|| invokeStaticNoArg("net.runelite.client.plugins.microbot.util.bank.Rs2Bank", "depositAllWornItems"))
		{
			sleepUntil(() -> Rs2Equipment.items().isEmpty(), 2_500);
		}
	}

	private void equipFromInventory(String itemName)
	{
		boolean started = Rs2Inventory.interact(itemName, "Wield", true)
				|| Rs2Inventory.interact(itemName, "Wear", true)
				|| Rs2Inventory.interact(itemName, "Equip", true);
		if (started)
		{
			sleepUntil(() -> isConfiguredGearSatisfied(itemName), 2_000);
		}
	}

	private List<String> getGearList(Skill skill)
	{
		switch (skill)
		{
			case ATTACK:
				return csv(config.attackGear());
			case STRENGTH:
				return csv(config.strengthGear());
			case DEFENCE:
				return csv(config.defenceGear());
			case RANGED:
				return csv(config.rangedGear());
			case MAGIC:
				return csv(config.magicGear());
			default:
				return List.of();
		}
	}

	private void configureCombatStyle(Skill skill)
	{
        if (!actionThrottle.ready(KspAioFighterActionThrottle.Action.COMBAT_STYLE,
                System.currentTimeMillis(), COMBAT_STYLE_INTERVAL_MS)) return;
		if (skill == Skill.MAGIC)
		{
			if (Rs2Magic.getCurrentAutoCastSpell() != config.magicSpell())
			{
				Rs2Combat.setAutoCastSpell(config.magicSpell(), false);
			}
			selectStyleFor(skill);
			return;
		}

		selectStyleFor(skill);
	}

	private void selectStyleFor(Skill skill)
	{
		WidgetInfo widget = getStyleWidgetFor(skill);
		if (widget == null)
		{
			return;
		}

		if (Rs2Tab.getCurrentTab() != InterfaceTab.COMBAT)
		{
			Rs2Tab.switchToCombatOptionsTab();
			sleepUntil(() -> Rs2Tab.getCurrentTab() == InterfaceTab.COMBAT, 2_000);
		}
		Rs2Combat.setAttackStyle(widget);
	}

	private WidgetInfo getStyleWidgetFor(Skill skill)
	{
		int weaponType = Microbot.getVarbitValue(Varbits.EQUIPPED_WEAPON_TYPE);
		int styleIndex = Microbot.getVarbitPlayerValue(VarPlayer.ATTACK_STYLE);
		int castingMode = Microbot.getVarbitValue(Varbits.DEFENSIVE_CASTING_MODE);
		TrainingStyle[] styles = getWeaponTypeStyles(weaponType);
		TrainingStyle current = getCurrentStyle(styles, styleIndex, castingMode);

		if (current != null && styleTrains(current, skill))
		{
			return null;
		}

		for (int i = 0; i < styles.length; i++)
		{
			TrainingStyle style = styles[i];
			if (style == null || !styleTrains(style, skill))
			{
				continue;
			}

			if (style.skills.length > 1 && !shouldAllowSharedStyle(style, skill))
			{
				continue;
			}

			return widgetForIndex(i);
		}
		return null;
	}

	private boolean styleTrains(TrainingStyle style, Skill skill) { return Arrays.asList(style.skills).contains(skill); }

	private boolean shouldAllowSharedStyle(TrainingStyle style, Skill skill)
	{
		if (skill == Skill.RANGED || skill == Skill.MAGIC)
		{
			return true;
		}
		return Arrays.stream(style.skills).allMatch(trained -> MELEE_SKILLS.contains(trained) && getLevel(trained) < getTarget(trained));
	}

	private TrainingStyle getCurrentStyle(TrainingStyle[] styles, int styleIndex, int castingMode)
	{
		int index = styleIndex == 4 ? styleIndex + castingMode : styleIndex;
		return index >= 0 && index < styles.length ? styles[index] : null;
	}

	private WidgetInfo widgetForIndex(int index)
	{
		switch (index)
		{
			case 0:
				return WidgetInfo.COMBAT_STYLE_ONE;
			case 1:
				return WidgetInfo.COMBAT_STYLE_TWO;
			case 2:
				return WidgetInfo.COMBAT_STYLE_THREE;
			case 3:
				return WidgetInfo.COMBAT_STYLE_FOUR;
			case 4:
				return WidgetInfo.COMBAT_SPELLS;
			case 5:
				return WidgetInfo.COMBAT_DEFENSIVE_SPELL_BOX;
			default:
				return null;
		}
	}

	private TrainingStyle[] getWeaponTypeStyles(int weaponType)
	{
		try
		{
			if (Microbot.getEnum(EnumID.WEAPON_STYLES) == null)
			{
				return new TrainingStyle[0];
			}

			int weaponStyleEnum = Microbot.getEnum(EnumID.WEAPON_STYLES).getIntValue(weaponType);
			if (Microbot.getEnum(weaponStyleEnum) == null)
			{
				return new TrainingStyle[0];
			}

			int[] weaponStyleStructs = Microbot.getEnum(weaponStyleEnum).getIntVals();
			TrainingStyle[] styles = new TrainingStyle[weaponStyleStructs.length];

			for (int i = 0; i < weaponStyleStructs.length; i++)
			{
				if (Microbot.getStructComposition(weaponStyleStructs[i]) == null)
				{
					continue;
				}

				String styleName = Microbot.getStructComposition(weaponStyleStructs[i]).getStringValue(ParamID.ATTACK_STYLE_NAME);
				styles[i] = TrainingStyle.fromName(styleName, i);
			}
			return styles;
		}
		catch (Exception ex)
		{
			return new TrainingStyle[0];
		}
	}

	private void attackNpc()
	{
		if (isSlayerReturnPending()) return;
		if (Rs2Player.isInCombat() || Rs2Player.isInteracting())
		{
            attackPendingUntilMs = 0L;
			return;
		}
        long now = System.currentTimeMillis();
        // Allow the first NPC click to resolve before attempting another.
        // Existing attacks/combat detection still take precedence.
        if (now < attackPendingUntilMs
                || !actionThrottle.ready(KspAioFighterActionThrottle.Action.NPC_SEARCH,
                        now, NPC_SEARCH_INTERVAL_MS)) return;

		if (shouldBlockAttackForLoot())
		{
			return;
		}

		Set<String> npcNames = getConfiguredNpcNames().stream()
				.map(name -> name.toLowerCase(Locale.ENGLISH))
				.collect(Collectors.toSet());
		if (config.useAttackArea() && !hasCompleteAttackArea())
		{
			setStatus("set attack area tile 1 and tile 2");
			return;
		}
		if (npcNames.isEmpty())
		{
			setStatus("enter NPC names");
			return;
		}

		Rs2NpcModel npc = Microbot.getRs2NpcCache().query()
				.where(candidate -> candidate.getName() != null)
				.where(candidate -> npcNames.contains(candidate.getName().toLowerCase(Locale.ENGLISH)))
				.where(candidate -> !candidate.isDead())
				.where(this::isInsidePlayerAttackSquare)
				.where(this::isInsideAttackArea)
				.where(this::canAttackNpc)
				.nearestOnClientThread(config.attackRadius() * 2);

		if (npc == null)
		{
			setStatus("no NPC in range");
			return;
		}

		cachedTargetNpcMaxHit = getNpcMaxHit(npc);
		lastTargetNpcName = npc.getName() == null ? "<unknown>" : npc.getName();
		lastTargetNpcLocation = npc.getWorldLocation();
		lastTargetUpdateMs = System.currentTimeMillis();

		// KspAccountBuilder melee combat does not keep turning the camera at every target.
		// Keep the AccountBuilder start-camera angle stable and let npc.click resolve the attack.
		if (isSlayerReturnPending()) return;
		npc.click("Attack");
        attackPendingUntilMs = System.currentTimeMillis() + NPC_ATTACK_ACK_MS;
		setStatus("attacking " + npc.getName());
	}

	private boolean canAttackNpc(Rs2NpcModel npc)
	{
		if (npc == null)
		{
			return false;
		}

		if (npc.isInteractingWithPlayer())
		{
			return true;
		}

		if (npc.isInteracting())
		{
			return false;
		}

		// KspAccountBuilder uses healthRatio < 0 as the reliable idle/untouched NPC signal.
		return npc.getHealthRatio() < 0;
	}


	private boolean isActivelyFightingForLoot()
    {
        // Loot and attack guards may request the same state several times
        // during a single fighter cycle. Cache the expensive NPC-cache query.
        if (combatCheckedThisLoop) return fightingThisLoop;
        combatCheckedThisLoop = true;
        fightingThisLoop = detectActiveCombatForLoot();
        return fightingThisLoop;
    }

    private boolean detectActiveCombatForLoot()
	{
		Actor interacting = Rs2Player.getInteracting();
		if (interacting != null
				&& interacting.getCombatLevel() > 0
				&& interacting.getHealthRatio() != 0
				&& isInsideAttackArea(interacting.getWorldLocation()))
		{
			return true;
		}

		if (!Rs2Combat.inCombat())
		{
			return false;
		}

		if (!Rs2Player.isAnimating() && !Rs2Player.isInteracting())
		{
			return false;
		}

		WorldPoint playerLocation = Rs2Player.getWorldLocation();
		if (playerLocation == null || !isInsideAttackArea(playerLocation))
		{
			return false;
		}

		return Microbot.getRs2NpcCache().query()
				.where(npc -> npc != null)
				.where(Rs2NpcModel::isInteractingWithPlayer)
				.where(npc -> !npc.isDead())
				.where(npc -> isInsideAttackArea(npc.getWorldLocation()))
				.nearestOnClientThread(config.attackRadius() * 2) != null;
	}

	private boolean shouldBlockAttackForLoot()
	{
		if (!isLootingEnabled() || Rs2Inventory.isFull() || isActivelyFightingForLoot())
		{
			return false;
		}

		if (isLootPickupPending())
		{
			return true;
		}

		Rs2TileItemModel loot = findNextLoot();
		if (loot == null)
		{
			return false;
		}

		String lootName = loot.getName();
		String displayName = lootName == null || lootName.isBlank() ? "item" : lootName;
		setStatus(Rs2Player.isMoving() ? "moving to loot " + displayName : "loot available " + displayName);
		return true;
	}

	private boolean isLootingEnabled() { return config.lootItems() || config.buryBones(); }

	private boolean buryBonesFromInventory()
	{
		if (!config.buryBones() || Rs2Bank.isOpen() || isActivelyFightingForLoot())
		{
			clearPendingBury();
			return false;
		}

		if (isBoneBuryPending()) return true;
		if (Rs2Player.isMoving()) return false;

		Rs2ItemModel bone = getBuryableInventoryBone();
		if (bone == null) return false;

		int before = Rs2Inventory.count(bone.getId());
		String boneName = bone.getName() == null || bone.getName().isBlank() ? "bones" : bone.getName();
		setStatus("burying " + boneName);

		if (!Rs2Inventory.interact(boneName, "Bury", true))
		{
			lastError = "failed to bury " + boneName;
			lastErrorMs = System.currentTimeMillis();
			return false;
		}

		pendingBuryBoneId = bone.getId();
		pendingBuryBoneCount = before;
		pendingBuryAtMs = System.currentTimeMillis();
		return true;
	}

	private boolean isBoneBuryPending()
	{
		if (pendingBuryBoneId < 0 || pendingBuryAtMs <= 0L) return false;

		int currentCount = Rs2Inventory.count(pendingBuryBoneId);
		if (currentCount < pendingBuryBoneCount)
		{
			clearPendingBury();
			return Rs2Player.isAnimating();
		}

		if (Rs2Player.isAnimating()) return true;
		if (System.currentTimeMillis() - pendingBuryAtMs < BONE_BURY_RECOVERY_MS) return true;

		clearPendingBury();
		return false;
	}

	private void clearPendingBury()
	{
		pendingBuryBoneId = -1;
		pendingBuryBoneCount = -1;
		pendingBuryAtMs = 0L;
	}

	private Rs2ItemModel getBuryableInventoryBone()
	{
		List<Rs2ItemModel> bones = Rs2Inventory.getList(this::isBoneInventoryItem);
		return bones.stream()
				.findFirst()
				.orElse(null);
	}

	private boolean isBoneInventoryItem(Rs2ItemModel item)
	{
		if (item == null || item.isNoted())
		{
			return false;
		}

		String itemName = normalizeLootName(item.getName());
		if (!isBoneLootName(itemName))
		{
			return false;
		}

		String[] actions = item.getInventoryActions();
		if (actions == null)
		{
			return false;
		}

		return Arrays.stream(actions)
				.filter(action -> action != null)
				.anyMatch("Bury"::equalsIgnoreCase);
	}

	private boolean loot()
	{
		// Do not block looting only because the player is still flagged as interacting.
		// After an NPC dies that flag can linger for a few ticks, which caused the visible loot delay.
        boolean full = Rs2Inventory.isFull();
        boolean fighting = !full && isActivelyFightingForLoot();
		if (!isLootingEnabled() || full || fighting)
		{
			if (full || fighting)
			{
				clearPendingLoot();
			}
			return false;
		}

		if (isLootPickupPending())
		{
			return true;
		}

		Rs2TileItemModel loot = findNextLoot();
		if (loot == null)
		{
			clearPendingLoot();
			return false;
		}

		String lootName = loot.getName();
		String displayName = lootName == null || lootName.isBlank() ? "item" : lootName;

		setStatus("looting " + displayName);
		boolean clicked = KspLootingHelper.take(loot, log, false, "KSP AIO Fighter loot");
		if (clicked)
		{
			lootCollectedSinceBank = true;
			markLootPickupPending(loot);
		}
		else
		{
			setStatus("loot click unavailable");
		}
		return clicked;
	}

	private boolean isLootPickupPending()
	{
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

		if (!stillOnGround)
		{
			clearPendingLoot();
			return false;
		}

		if (System.currentTimeMillis() >= pendingLootUntilMs)
		{
			// Click did not start or movement stalled. Release the pending state so the
			// next 100 ms loop can retry the still-owned ground item immediately.
			clearPendingLoot();
			return false;
		}

		setStatus(Rs2Player.isMoving() ? "moving to loot pickup" : "waiting for loot pickup");
		return true;
	}

	private void markLootPickupPending(Rs2TileItemModel loot)
	{
		LocalPoint localPoint = loot.getLocalLocation();
		if (localPoint == null)
		{
			clearPendingLoot();
			return;
		}

		pendingLootId = loot.getId();
		pendingLootSceneX = localPoint.getSceneX();
		pendingLootSceneY = localPoint.getSceneY();
		pendingLootWorldViewId = localPoint.getWorldView();
		pendingLootUntilMs = System.currentTimeMillis() + LOOT_PICKUP_RECOVERY_MS;
        lastEmptyAlchScanMs = 0L;
	}

	private void clearPendingLoot()
	{
		pendingLootId = -1;
		pendingLootSceneX = -1;
		pendingLootSceneY = -1;
		pendingLootWorldViewId = -1;
		pendingLootUntilMs = 0L;
	}

    private Rs2TileItemModel findNextLoot()
    {
        if (lootCheckedThisLoop) return lootFoundThisLoop;
        lootCheckedThisLoop = true;

        // When the scene contains no selected ground loot, avoid probing the
        // entire tile-item cache on every 100ms tick. A fresh item is still
        // picked up on the next scan (within 180ms).
        if (!actionThrottle.ready(KspAioFighterActionThrottle.Action.EMPTY_LOOT_SCAN,
                System.currentTimeMillis(), EMPTY_LOOT_SCAN_INTERVAL_MS))
            return null;

        Set<String> configuredNames = getLootNameNeedles();
        int searchRadius = Math.max(1, config.attackRadius());
        lootFoundThisLoop = Microbot.getRs2TileItemCache().query()
                .fromWorldView()
                .where(item -> item != null)
                .where(item -> !item.isDespawned())
                .where(Rs2TileItemModel::isLootAble)
                .where(this::matchesLootOwnership)
                .where(this::canStoreLoot)
                .where(item -> matchesConfiguredLoot(item, configuredNames))
                .within(searchRadius)
                .nearestOnClientThread(searchRadius);

        if (lootFoundThisLoop != null)
            actionThrottle.invalidate(KspAioFighterActionThrottle.Action.EMPTY_LOOT_SCAN);
        return lootFoundThisLoop;
    }

	private boolean matchesLootOwnership(Rs2TileItemModel item) { return !lootOwnOnly() || item.isOwned(); }

	private boolean canStoreLoot(Rs2TileItemModel item)
	{
		if (Rs2Inventory.emptySlotCount() > 0)
		{
			return true;
		}
		return item.isStackable() && Rs2Inventory.hasItem(item.getId());
	}

	private boolean matchesConfiguredLoot(Rs2TileItemModel item, Set<String> configuredNames)
	{
		String itemName = normalizeLootName(item == null ? null : item.getName());
		if (itemName.isEmpty())
		{
			return false;
		}

		// Bury bones is intentionally separate from the custom loot list.
		// Everything else must be an exact configured item-name match. The old
		// contains-based matching made broad entries accidentally loot unrelated items.
		if (config.buryBones() && isBoneLootName(itemName))
		{
			return true;
		}

		return config.lootItems()
				&& !configuredNames.isEmpty()
				&& configuredNames.contains(itemName);
	}

	private boolean isBoneLootName(String itemName)
	{
		return "bones".equals(itemName)
				|| itemName.endsWith(" bones")
				|| itemName.endsWith("bone");
	}

	private String normalizeLootName(String name) { return name == null ? "" : name.trim().toLowerCase(Locale.ENGLISH); }

	private Set<String> getLootNameNeedles()
	{
        String raw = config.itemsToLoot();
        if (raw == null) raw = "";
        if (raw.equals(cachedLootConfig)) return cachedLootNames;
        cachedLootConfig = raw;
        cachedLootNames = new HashSet<>(csv(raw).stream()
                .map(this::normalizeLootName)
                .filter(name -> !name.isEmpty())
                .collect(Collectors.toSet()));
        actionThrottle.invalidate(KspAioFighterActionThrottle.Action.EMPTY_LOOT_SCAN);
        return cachedLootNames;
	}

	private boolean lootOwnOnly() { return config.lootOwnership() == KspLootOwnership.LOOT_OWN; }

    /**
     * Returns true while an eligible High Alch cast is being dispatched or
     * acknowledged so that the same loop never also loots, banks or attacks.
     *
     * The loop runs every 100ms: no ground-loot or task-selection branch can
     * postpone a profitable inventory item. Use only the original
     * Rs2ItemModel::isHaProfitable predicate to preserve profit filtering.
     */
    private boolean highAlch()
    {
        if (!config.highAlchLoot() || Rs2Bank.isOpen())
        {
            return false;
        }

        long now = System.currentTimeMillis();
        boolean combatActive = Rs2Player.isInCombat() || Rs2Combat.inCombat();
        int magicXp = Microbot.getClientThread().runOnClientThreadOptional(() ->
                Microbot.getClient().getSkillExperience(Skill.MAGIC)).orElse(0);
        int inFlightId = highAlchGate.trackedItemId();
        int remaining = inFlightId > 0 ? Rs2Inventory.itemQuantity(inFlightId) : 0;
        KspAioFighterHighAlchGate.Decision decision =
                highAlchGate.inspect(remaining, magicXp, now, combatActive);
        if (decision == KspAioFighterHighAlchGate.Decision.WAIT)
        {
            setStatus("waiting for high alch to finish");
            return true;
        }
        if (decision == KspAioFighterHighAlchGate.Decision.COOLDOWN)
        {
            // A confirmed cast should not prevent normal combat during
            // the remaining cooldown.
            return false;
        }

        // The profitability predicate performs item-price lookups. When it
        // found nothing last pass, avoid repeating it on every 100ms cycle.
        // The 180ms interval still picks up newly looted items promptly.
        if (lastEmptyAlchScanMs > 0L
                && now - lastEmptyAlchScanMs < EMPTY_ALCH_SCAN_INTERVAL_MS)
            return false;

        List<Rs2ItemModel> profitable = Rs2Inventory.getList(Rs2ItemModel::isHaProfitable);
        if (profitable.isEmpty())
        {
            lastEmptyAlchScanMs = now;
            return false;
        }
        lastEmptyAlchScanMs = 0L;

        Rs2ItemModel item = profitable.stream()
                .filter(candidate -> candidate.getId() > 0)
                .filter(candidate -> !highAlchGate.isBackedOffItem(candidate.getId(), now))
                .findFirst().orElse(null);
        if (item == null)
        {
            // A specific item failed repeatedly; don't freeze combat or
            // retry it every tick. Other profitable items may still proceed.
            return false;
        }

        boolean spellReady = getLevel(Skill.MAGIC) >= 55 && hasHighAlchRunes(1)
                && Rs2Magic.canCast(Rs2Spells.HIGH_LEVEL_ALCHEMY);

        // In combat, bypass generic Rs2Magic.alch's tab/setup delays.
        // No check for "not animating" or "not interacting with an NPC":
        // High Alchemy is usable between attacks.
        if (combatActive && spellReady)
        {
            if (lastCombatAlchFailureMs > 0L
                    && now - lastCombatAlchFailureMs < COMBAT_ALCH_FAILURE_RETRY_MS)
                return false;

            int before = Rs2Inventory.itemQuantity(item.getId());
            setStatus("combat high alch " + item.getName());
            if (!castHighAlchDuringCombat(item))
            {
                lastCombatAlchFailureMs = System.currentTimeMillis();
                return false;
            }

            lastCombatAlchFailureMs = 0L;
            highAlchGate.dispatched(item.getId(), before, magicXp, System.currentTimeMillis());
            confirmHighAlchWarning(item);
            return true;
        }

        // Explorer's ring still works without runes, including in combat.
        if (Rs2ExplorersRing.hasRing() && Rs2ExplorersRing.hasCharges())
        {
            setStatus("high alching " + item.getName() + " with Explorer's ring");
            int before = Rs2Inventory.itemQuantity(item.getId());
            if (Rs2ExplorersRing.highAlch(item))
            {
                highAlchGate.dispatched(item.getId(), before, magicXp, now);
                Rs2ExplorersRing.closeInterface();
                return true;
            }
        }

        if (!spellReady)
            return false;

        int before = Rs2Inventory.itemQuantity(item.getId());
        setStatus("high alching " + item.getName());
        // Rs2Magic.alch chooses High Alchemy with Magic >= 55.
        // The shorter built-in interaction delays improve responsiveness;
        // the single-flight gate enforces the spell cooldown separately.
        Rs2Magic.alch(item, 60, 130);
        confirmHighAlchWarning(item);
        highAlchGate.dispatched(item.getId(), before, magicXp, System.currentTimeMillis());
        return true;
    }

    /**
     * Cast between combat attacks without waiting for the fighting animation
     * or active NPC interaction to end. Confirm spell selection before item
     * interaction to prevent accidental ordinary item actions.
     */
    private boolean castHighAlchDuringCombat(Rs2ItemModel item)
    {
        if (item == null || !Rs2Magic.quickCast(Rs2Spells.HIGH_LEVEL_ALCHEMY))
            return false;

        if (!sleepUntil(() -> Microbot.getClientThread()
                .runOnClientThreadOptional(() -> Microbot.getClient().isWidgetSelected())
                .orElse(false), 1_500))
            return false;

        return Rs2Inventory.interact(item, "cast");
    }

    private void confirmHighAlchWarning(Rs2ItemModel item)
    {
        if (item == null || item.getHaPrice() <= Rs2Settings.getMinimumItemValueAlchemyWarning())
            return;
        sleepUntil(() -> Rs2Widget.hasWidget("Proceed to cast High Alchemy on it"), 1_200);
        if (Rs2Widget.hasWidget("Proceed to cast High Alchemy on it"))
            Rs2Keyboard.keyPress('1');
    }

	private List<String> getConfiguredNpcNames() { return csv(config.npcNames()); }

	private List<String> csv(String value)
	{
		if (value == null || value.trim().isEmpty())
		{
			return List.of();
		}

		return Arrays.stream(value.split(","))
				.map(String::trim)
				.filter(entry -> !entry.isEmpty())
				.collect(Collectors.toList());
	}

	private enum TrainingStyle
	{
		ACCURATE(Skill.ATTACK),
		AGGRESSIVE(Skill.STRENGTH),
		DEFENSIVE(Skill.DEFENCE),
		CONTROLLED(Skill.ATTACK, Skill.STRENGTH, Skill.DEFENCE),
		RANGING(Skill.RANGED),
		LONGRANGE(Skill.RANGED, Skill.DEFENCE),
		CASTING(Skill.MAGIC),
		DEFENSIVE_CASTING(Skill.MAGIC, Skill.DEFENCE),
		OTHER;

		private final Skill[] skills;

		TrainingStyle(Skill... skills)
		{
			this.skills = skills;
		}

		private static TrainingStyle fromName(String name, int index)
		{
			if (name == null || name.isEmpty())
			{
				return OTHER;
			}

			try
			{
				TrainingStyle style = TrainingStyle.valueOf(name.toUpperCase(Locale.ENGLISH).replace(' ', '_'));
				if (index == 5 && style == DEFENSIVE)
				{
					return DEFENSIVE_CASTING;
				}
				return style;
			}
			catch (IllegalArgumentException ignored)
			{
				return OTHER;
			}
		}
	}
}


