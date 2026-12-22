package net.runelite.client.plugins.microbot.kspaiofighter;

import net.runelite.client.plugins.microbot.kspsupport.KspBreakService;
import com.google.inject.Provides;
import javax.inject.Inject;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import net.runelite.api.GameState;
import net.runelite.api.VarPlayer;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.MenuEntryAdded;
import net.runelite.api.events.VarbitChanged;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.game.ItemManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.PluginConstants;
import net.runelite.client.plugins.microbot.kspmule.KspMuleWorkerService;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.overlay.OverlayManager;

@PluginDescriptor(
		name = PluginConstants.KSP + "KSP AIO Fighter",
		description = "Configurable AIO fighter with side-panel start controls, Explv-style map area selection, equipment and inventory loadouts, optional level targets, looting, bone burying, high alchemy, and optional Slayer task completion banking.",
		tags = {"ksp", "aio", "fighter", "combat", "loot", "equipment", "inventory", "map"},
		authors = {"KSP"},
		version = KspAioFighterPlugin.version,
		minClientVersion = "2.1.32",
		enabledByDefault = PluginConstants.DEFAULT_ENABLED,
		isExternal = PluginConstants.IS_EXTERNAL
)
public class KspAioFighterPlugin extends Plugin
{
    private final KspBreakService breaks = new KspBreakService();

	static final String version = "1.9.31";
	private static final String WALK_HERE = "Walk here";
	private static final String SET_SAFE_SPOT = "Set Safe Spot";
	private static final String AREA_TILE_TARGET = "KSP AIO Fighter";
	private static final String RESET_AREAS_CONFIG_KEY = "resetAreas";
	private static volatile Runnable resetAreaCallback;

	static void requestAreaReset()
	{
		Runnable callback = resetAreaCallback;
		if (callback != null) callback.run();
	}

	@Inject private KspAioFighterScript script;
	@Inject private KspAioFighterPaint paint;
	@Inject private OverlayManager overlayManager;
	@Inject private ConfigManager configManager;
	@Inject private KspAioFighterConfig config;
	@Inject private ClientToolbar clientToolbar;
	@Inject private ItemManager itemManager;
	@Inject private KspAioFighterEquipmentSettings equipmentSettings;
	@Inject private KspAioFighterEquipmentIndex equipmentIndex;
	@Inject private KspAioFighterInventorySettings inventorySettings;
	@Inject private KspAioFighterInventoryLoader inventoryLoader;
	@Inject private KspAioFighterLevelTargetSettings levelTargetSettings;
	private final KspMuleWorkerService muleService = new KspMuleWorkerService("AIO Fighter");
	private volatile boolean automationRunning;
	private volatile boolean preparingStart;
	private volatile boolean inventoryLoadInProgress;
	private volatile boolean stoppingAutomation;
	private long startGeneration;
	private KspAioFighterEquipmentPanel equipmentPanel;
	private KspAioFighterTrainingPanel trainingPanel;
	private KspAioFighterInventoryPanel inventoryPanel;
	private NavigationButton navigationButton;

	@Provides
	KspAioFighterConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(KspAioFighterConfig.class);
	}

	@Override
	protected void startUp()
	{
        // An enabled side-panel is not an active fighter session.
        breaks.start(config, () -> automationRunning);
		automationRunning = false;
		preparingStart = false;
		inventoryLoadInProgress = false;
		startGeneration = 0L;
		// If the client/plugin was interrupted during a run with targets disabled,
		// restore the user's real configured target values before showing the idle panel.
		levelTargetSettings.restoreAfterRun();
		resetAreaCallback = this::resetAttackArea;
		script.setStopPluginCallback(this::stopAutomationFromScript);
		equipmentSettings.syncPanelGearToRuntime();
		addEquipmentPanel();
		Microbot.status = "KSP AIO Fighter: ready - press Start in the side panel";
	}

	@Override
	protected void shutDown()
	{
        try
        {
            resetAreaCallback = null;
            stopAutomation();
            removeEquipmentPanel();
        }
        finally
        {
            breaks.shutdown();
        }
    }

	private void startAutomation()
	{
		final long generation;
		final KspAioFighterGearStyle startStyle;
		synchronized (this)
		{
			if (automationRunning || preparingStart || inventoryLoadInProgress) return;
			preparingStart = true;
			generation = ++startGeneration;

			// Resolve the next combat setup before prepareForRun() mutates target values.
			// Otherwise disabling level targets temporarily sets every target to 99 and
			// can make the inventory loader incorrectly fall back to the Attack setup.
			startStyle = inventoryLoader.activeStyle();

			// The side-panel slot selections are authoritative. Refresh the legacy CSV
			// compatibility mirror immediately before every run so stale hidden settings
			// can never make the fighter request old equipment.
			equipmentSettings.syncPanelGearToRuntime();
			levelTargetSettings.prepareForRun();
			Microbot.status = "KSP AIO Fighter: preparing saved inventory setup";
			refreshPanelAutomationState();
		}

		Thread loaderThread = new Thread(() ->
		{
			boolean loaded;
			String error = "";
			try
			{
				loaded = startStyle == null || inventoryLoader.load(startStyle);
				if (!loaded) error = inventoryLoader.getLastError();
			}
			catch (Exception ex)
			{
				loaded = false;
				error = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
			}

			final boolean success = loaded;
			final String finalError = error;
			SwingUtilities.invokeLater(() -> completeStart(generation, success, finalError));
		}, "KSP-AIO-Fighter-Inventory-Prepare");
		loaderThread.setDaemon(true);
		loaderThread.start();
	}

	private synchronized void completeStart(long generation, boolean inventoryReady, String inventoryError)
	{
		if (generation != startGeneration || !preparingStart)
		{
			levelTargetSettings.restoreAfterRun();
			refreshPanelAutomationState();
			return;
		}

		preparingStart = false;
		if (!inventoryReady)
		{
			levelTargetSettings.restoreAfterRun();
			String reason = inventoryError == null || inventoryError.isBlank()
					? "Could not load the enabled inventory setup."
					: inventoryError;
			Microbot.status = "KSP AIO Fighter: start cancelled - " + reason;
			refreshPanelAutomationState();
			JOptionPane.showMessageDialog(
				null,
				reason,
				"KSP AIO Fighter - Inventory Setup",
				JOptionPane.ERROR_MESSAGE);
			return;
		}

		automationRunning = true;
		try
		{
			overlayManager.add(paint);
			muleService.start(config);
			script.run();
			Microbot.status = "KSP AIO Fighter: running";
		}
		catch (Exception ex)
		{
			automationRunning = false;
			script.shutdown();
			muleService.shutdown();
			overlayManager.remove(paint);
			levelTargetSettings.restoreAfterRun();
			Microbot.status = "KSP AIO Fighter: failed to start - "
					+ (ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage());
		}
		refreshPanelAutomationState();
	}

	private synchronized void stopAutomation()
	{
		stoppingAutomation = true;
		try
		{
			boolean wasRunning = automationRunning || preparingStart;
			startGeneration++;
			preparingStart = false;
			automationRunning = false;
			script.shutdown();
			muleService.shutdown();
			overlayManager.remove(paint);
			levelTargetSettings.restoreAfterRun();
			if (wasRunning) Microbot.status = "KSP AIO Fighter: stopped";
			refreshPanelAutomationState();
		}
		finally
		{
			stoppingAutomation = false;
		}
	}

	/** Read-only cooperative hand-off signal for KSP PvP Account Builder. */
	public boolean isPvpBuilderBusy()
	{
		return automationRunning || preparingStart || inventoryLoadInProgress || stoppingAutomation
			|| (script != null && script.isRunning());
	}

	/**
	 * Stop only an active fighter session, not this plugin or its settings.
	 * Inventory preparation/loading must finish before another plugin can own movement.
	 */
	public void requestPvpBuilderHandoff()
	{
		SwingUtilities.invokeLater(() ->
		{
			if (automationRunning && !preparingStart && !inventoryLoadInProgress && !stoppingAutomation)
				stopAutomation();
		});
	}

	private void stopAutomationFromScript() { SwingUtilities.invokeLater(this::stopAutomation); }

	private boolean isAutomationRunning() { return automationRunning || preparingStart; }

	private void loadInventorySetup(KspAioFighterGearStyle style)
	{
		synchronized (this)
		{
			if (automationRunning || preparingStart)
			{
				Microbot.status = "KSP AIO Fighter: stop the fighter before manually loading an inventory setup";
				return;
			}
			if (inventoryLoadInProgress) return;
			inventoryLoadInProgress = true;
		}

		Thread loaderThread = new Thread(() ->
		{
			boolean loaded;
			String error = "";
			try
			{
				loaded = inventoryLoader.load(style);
				if (!loaded) error = inventoryLoader.getLastError();
			}
			catch (Exception ex)
			{
				loaded = false;
				error = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
			}

			final boolean success = loaded;
			final String finalError = error;
			SwingUtilities.invokeLater(() ->
			{
				synchronized (KspAioFighterPlugin.this)
				{
					inventoryLoadInProgress = false;
				}
				if (!success)
				{
					String reason = finalError == null || finalError.isBlank()
							? "Could not load the saved inventory setup."
							: finalError;
					Microbot.status = "KSP AIO Fighter: " + reason;
					JOptionPane.showMessageDialog(
						null,
						reason,
						"KSP AIO Fighter - Inventory Setup",
						JOptionPane.ERROR_MESSAGE);
				}
				else if (inventoryPanel != null)
				{
					inventoryPanel.refresh();
				}
			});
		}, "KSP-AIO-Fighter-Inventory-Load");
		loaderThread.setDaemon(true);
		loaderThread.start();
	}

	private void setLevelTargetsEnabled(boolean enabled)
	{
		levelTargetSettings.setEnabled(enabled);
		if (automationRunning)
		{
			if (enabled) levelTargetSettings.restoreAfterRun();
			else levelTargetSettings.prepareForRun();
		}
		KspAioFighterTrainingPanel panel = trainingPanel;
		if (panel != null) panel.refresh();
	}

	private void refreshPanelAutomationState()
	{
		KspAioFighterEquipmentPanel panel = equipmentPanel;
		if (panel == null) return;
		if (SwingUtilities.isEventDispatchThread()) panel.refreshAutomationState();
		else SwingUtilities.invokeLater(panel::refreshAutomationState);
	}

	private void addEquipmentPanel()
	{
		if (navigationButton != null) return;
		equipmentPanel = new KspAioFighterEquipmentPanel(
			equipmentSettings,
			equipmentIndex,
			itemManager,
			this::startAutomation,
			this::stopAutomation,
			this::isAutomationRunning,
			this::getAreaMapCentre,
			this::getConfiguredAttackArea,
			this::isAttackAreaEnabled,
			this::setAttackAreaFromMap,
			this::resetAttackArea);
		trainingPanel = new KspAioFighterTrainingPanel(levelTargetSettings::isEnabled, this::setLevelTargetsEnabled);
		inventoryPanel = new KspAioFighterInventoryPanel(inventorySettings, itemManager, this::loadInventorySetup);
		equipmentPanel.add(trainingPanel);
		equipmentPanel.add(inventoryPanel);
		equipmentPanel.revalidate();
		equipmentPanel.repaint();
		navigationButton = NavigationButton.builder()
				.tooltip("KSP AIO Fighter")
				.priority(8)
				.icon(createEquipmentIcon())
				.panel(equipmentPanel)
				.build();
		clientToolbar.addNavigation(navigationButton);
	}

	private void removeEquipmentPanel()
	{
		if (navigationButton != null)
		{
			clientToolbar.removeNavigation(navigationButton);
			navigationButton = null;
		}
		inventoryPanel = null;
		trainingPanel = null;
		equipmentPanel = null;
	}

	private static BufferedImage createEquipmentIcon()
	{
		BufferedImage source = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = source.createGraphics();
		try
		{
			graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			graphics.setColor(new java.awt.Color(210, 210, 210));
			graphics.fillRoundRect(13, 3, 6, 20, 3, 3);
			graphics.fillRoundRect(7, 20, 18, 5, 3, 3);
			graphics.setColor(new java.awt.Color(145, 105, 55));
			graphics.fillRoundRect(14, 24, 4, 6, 2, 2);
		}
		finally
		{
			graphics.dispose();
		}
		return resize(source, 16, 16);
	}

	private static BufferedImage resize(BufferedImage source, int width, int height)
	{
		BufferedImage scaled = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = scaled.createGraphics();
		try
		{
			graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
			graphics.drawImage(source, 0, 0, width, height, null);
		}
		finally
		{
			graphics.dispose();
		}
		return scaled;
	}

	@Subscribe
	private void onMenuEntryAdded(MenuEntryAdded event)
	{
		if (!WALK_HERE.equals(event.getOption()) || !event.getTarget().isEmpty()) return;
		if (isUseSafeSpotEnabled()) createTileMenuEntry(event, SET_SAFE_SPOT).onClick(entry -> setSafeSpotFromMenuEntry());
	}

	private MenuEntry createTileMenuEntry(MenuEntryAdded event, String option)
	{
		return Microbot.getClient().createMenuEntry(1)
				.setOption(option)
				.setTarget(AREA_TILE_TARGET)
				.setParam0(event.getActionParam0())
				.setParam1(event.getActionParam1())
				.setIdentifier(event.getIdentifier())
				.setType(MenuAction.RUNELITE);
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		observeSlayerAssignment();
	}

	@Subscribe
	public void onVarbitChanged(VarbitChanged event)
	{
		// React to the count update itself, without waiting for the next fighter loop.
		if (event.getVarpId() == VarPlayer.SLAYER_TASK_SIZE)
			observeSlayerAssignment();
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		// Do not mistake login/hop varp resets for a completed task. Preserve a
		// confirmed bank trip across ordinary logout breaks and region loads.
		if (automationRunning && event.getGameState() != GameState.LOGGED_IN
				&& event.getGameState() != GameState.LOADING)
			script.forgetSlayerAssignment();
	}

	private void observeSlayerAssignment()
	{
		if (!automationRunning || !config.walkToBankWhenSlayerTaskDone()) return;
		if (Microbot.getClient() == null || Microbot.getClient().getGameState() != GameState.LOGGED_IN
				|| Microbot.getClient().getLocalPlayer() == null) return;

		// Both subscribers run on the client thread. This is the same server-backed
		// remaining-count varp (394) used by RuneLite's Slayer plugin.
		script.observeSlayerAssignment(Microbot.getClient().getVarpValue(VarPlayer.SLAYER_TASK_SIZE));
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (!KspAioFighterConfig.GROUP.equals(event.getGroup())) return;
		if ("walkToBankWhenSlayerTaskDone".equals(event.getKey()))
			script.resetSlayerCompletionTracking();

		if (RESET_AREAS_CONFIG_KEY.equals(event.getKey())
				&& Boolean.TRUE.equals(configManager.getConfiguration(
					KspAioFighterConfig.GROUP, RESET_AREAS_CONFIG_KEY, Boolean.class)))
		{
			resetAttackArea();
			configManager.setConfiguration(KspAioFighterConfig.GROUP, RESET_AREAS_CONFIG_KEY, false);
		}

		if (event.getKey() != null && (event.getKey().startsWith("attackAreaTile") || "useAttackArea".equals(event.getKey())))
		{
			KspAioFighterEquipmentPanel panel = equipmentPanel;
			if (panel != null) SwingUtilities.invokeLater(panel::refreshAreaStatus);
		}

		if (event.getKey() != null && event.getKey().startsWith("inventorySetup"))
		{
			KspAioFighterInventoryPanel panel = inventoryPanel;
			if (panel != null) SwingUtilities.invokeLater(panel::refresh);
		}

		if ("useLevelTargets".equals(event.getKey()))
		{
			KspAioFighterTrainingPanel panel = trainingPanel;
			if (panel != null) SwingUtilities.invokeLater(panel::refresh);
		}
	}

	private void setSafeSpotFromMenuEntry()
	{
		WorldPoint safeSpot = getSelectedWorldPoint();
		if (safeSpot == null)
		{
			Microbot.status = "KSP AIO Fighter: could not read selected safe spot tile";
			return;
		}
		setConfiguredPoint("safeSpot", safeSpot);
		Microbot.status = "KSP AIO Fighter: safe spot set to " + formatPoint(safeSpot);
	}

	private boolean isUseSafeSpotEnabled() { return Boolean.TRUE.equals(configManager.getConfiguration(KspAioFighterConfig.GROUP, "useSafeSpot", Boolean.class)); }

	private boolean isAttackAreaEnabled()
	{
		return Boolean.TRUE.equals(configManager.getConfiguration(KspAioFighterConfig.GROUP, "useAttackArea", Boolean.class));
	}

	private void setAttackAreaFromMap(WorldPoint first, WorldPoint second)
	{
		if (!isConfiguredTileValid(first) || !isConfiguredTileValid(second))
		{
			Microbot.status = "KSP AIO Fighter: invalid attack area selection";
			return;
		}
		if (first.getPlane() != second.getPlane())
		{
			Microbot.status = "KSP AIO Fighter: attack area corners must be on the same plane";
			return;
		}

		setConfiguredPoint("attackAreaTile1", first);
		setConfiguredPoint("attackAreaTile2", second);
		configManager.setConfiguration(KspAioFighterConfig.GROUP, "useAttackArea", true);
		Microbot.status = "KSP AIO Fighter: attack area set from " + formatPoint(first) + " to " + formatPoint(second);
	}

	private void resetAttackArea()
	{
		configManager.setConfiguration(KspAioFighterConfig.GROUP, "useAttackArea", false);
		setConfiguredPoint("attackAreaTile1", new WorldPoint(0, 0, 0));
		setConfiguredPoint("attackAreaTile2", new WorldPoint(0, 0, 0));
		Microbot.status = "KSP AIO Fighter: attack area reset";
	}

	private WorldPoint[] getConfiguredAttackArea()
	{
		return new WorldPoint[] {
			getConfiguredPoint("attackAreaTile1"),
			getConfiguredPoint("attackAreaTile2")
		};
	}

	private WorldPoint getAreaMapCentre()
	{
		WorldPoint[] area = getConfiguredAttackArea();
		if (isConfiguredTileValid(area[0]) && isConfiguredTileValid(area[1]) && area[0].getPlane() == area[1].getPlane())
		{
			return new WorldPoint(
				(area[0].getX() + area[1].getX()) / 2,
				(area[0].getY() + area[1].getY()) / 2,
				area[0].getPlane());
		}

		WorldPoint player = Microbot.getClientThread().runOnClientThreadOptional(() ->
		{
			if (Microbot.getClient() == null || Microbot.getClient().getLocalPlayer() == null) return null;
			return Microbot.getClient().getLocalPlayer().getWorldLocation();
		}).orElse(null);
		if (isConfiguredTileValid(player)) return player;
		return new WorldPoint(3244, 3468, 0);
	}

	private void setConfiguredPoint(String prefix, WorldPoint point)
	{
		configManager.setConfiguration(KspAioFighterConfig.GROUP, prefix + "X", point.getX());
		configManager.setConfiguration(KspAioFighterConfig.GROUP, prefix + "Y", point.getY());
		configManager.setConfiguration(KspAioFighterConfig.GROUP, prefix + "Plane", point.getPlane());
	}

	private WorldPoint getConfiguredPoint(String prefix)
	{
		Integer x = configManager.getConfiguration(KspAioFighterConfig.GROUP, prefix + "X", Integer.class);
		Integer y = configManager.getConfiguration(KspAioFighterConfig.GROUP, prefix + "Y", Integer.class);
		Integer plane = configManager.getConfiguration(KspAioFighterConfig.GROUP, prefix + "Plane", Integer.class);
		return x == null || y == null || plane == null ? null : new WorldPoint(x, y, plane);
	}

	private boolean isConfiguredTileValid(WorldPoint point) { return point != null && point.getX() > 0 && point.getY() > 0; }

	private String formatPoint(WorldPoint point) { return "(" + point.getX() + ", " + point.getY() + ", " + point.getPlane() + ")"; }

	private WorldPoint getSelectedWorldPoint()
	{
		var worldView = Microbot.getClient().getTopLevelWorldView();
		var selectedTile = worldView.getSelectedSceneTile();
		if (selectedTile == null) return null;
		return worldView.isInstance()
				? WorldPoint.fromLocalInstance(Microbot.getClient(), selectedTile.getLocalLocation())
				: selectedTile.getWorldLocation();
	}
    public void prepareHotUnload() throws Exception
    {
        shutDown();
    }
}

