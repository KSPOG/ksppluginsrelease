package net.runelite.client.plugins.microbot.kspvpaccountbuilder;

import com.google.inject.Provides;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.BasicStroke;
import java.awt.image.BufferedImage;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import net.runelite.api.*;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.StatChanged;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.events.MenuOpened;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetInfo;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.game.ItemManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.inventory.Rs2ItemModel;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;

@PluginDescriptor(
    name = "[KSP] PvP Account Builder",
    description = "Pure account progression, protected XP monitoring, quests, requirements, funding and shortest-path travel.",
    tags = {"ksp","pvp","pure","account","quest","shortest path"},
    authors = {"KSP"},
    version = KspPvpAccountBuilderPlugin.VERSION,
    minClientVersion = "2.6.74",
    enabledByDefault = false,
    isExternal = true
)
public class KspPvpAccountBuilderPlugin extends Plugin
{
    public static final String VERSION="1.1.7";
    private static final String BASELINE="protectedXpV1";
    // Verified against Rs2Combat#setAutoRetaliate in Microbot 2.6.74: varp 172 = 1 when off.
    private static final int AUTO_RETALIATE_VARP=172;

    @Inject private Client client;
    @Inject private ClientThread clientThread;
    @Inject private ConfigManager configManager;
    @Inject private PvpBuildConfig config;
    @Inject private ClientToolbar toolbar;
    @Inject private PluginManager pluginManager;
    @Inject private ItemManager itemManager;
    private final PvpCrabTrainer trainer=new PvpCrabTrainer();
    private final PvpAutoProgress auto=new PvpAutoProgress();
    private final PvpLampHandler lamps=new PvpLampHandler();
    private final PvpLiveBank liveBank=new PvpLiveBank();
    private final PvpBankAssistant bankAssistant=new PvpBankAssistant();
    private volatile String preventiveStatus="XP blocker: waiting for login",lastBlocked="";
    private long nextBlockMessage;
    private PvpCompanionHandoff companion;
    private boolean autoWasEnabled;
    private Map<Integer,Long> prices=Map.of();
    private long nextPriceRefresh;
    private Map<Integer,Integer> saleInventory=Map.of(),saleBank=Map.of();
    private Set<Integer> saleEquipped=Set.of();
    private Map<Integer,Long> salePrices=Map.of();
    private PvpSalePlan cachedSales=PvpSalePlan.UNKNOWN;


    private volatile PvpBuildPanel panel;
    private volatile PvpTravel travel;
    private volatile boolean running;
    private NavigationButton navigation;
    private String profile;
    private Map<Skill,Integer> baseline=Map.of();
    private volatile PvpProgress.Snapshot snapshot;
    private volatile PvpProgress.XpAcknowledgement xpAcknowledgement;
    private volatile String xpAcknowledgementStatus="";
    private volatile String safety="Log in";
    private boolean refreshPending;

    @Provides PvpBuildConfig provideConfig(ConfigManager manager) { return manager.getConfig(PvpBuildConfig.class); }

    @Override protected void startUp()
    {
        running=true;
        autoWasEnabled=config.autoAdvance();
        auto.reset("Waiting for account state");lamps.reset();
        travel=new PvpTravel();
        companion=new PvpCompanionHandoff(pluginManager);
        SwingUtilities.invokeLater(() -> {
            if(!running) return;
            panel=new PvpBuildPanel(this,config);
            navigation=NavigationButton.builder().tooltip("KSP PvP Builder").priority(7).icon(icon()).panel(panel).build();
            toolbar.addNavigation(navigation);
        });
    }

    @Override protected void shutDown()
    {
        running=false;
        liveBank.reset();bankAssistant.reset();lastBlocked="";
        auto.reset("Stopped");lamps.reset();
        if(companion!=null)companion.reset();
        trainer.stop("Trainer stopped");
        PvpTravel old=travel;
        travel=null;
        if(old!=null) old.close();
        snapshot=null;profile=null;baseline=Map.of();safety="Stopped";
        xpAcknowledgement=null;xpAcknowledgementStatus="";
        SwingUtilities.invokeLater(() -> {
            if(navigation!=null) toolbar.removeNavigation(navigation);
            navigation=null;panel=null;
        });
    }

    public void prepareHotUnload() { shutDown(); }

    @Subscribe public void onGameTick(GameTick event) { if(running) refresh(); }

    @Subscribe public void onGameStateChanged(GameStateChanged event)
    {
        if(!running) return;
        if(event.getGameState()!=GameState.LOGGED_IN) {
            profile=null;baseline=Map.of();snapshot=null;safety="Not logged in";
            liveBank.reset();bankAssistant.reset();lastBlocked="";preventiveStatus="XP blocker: waiting for login";
            xpAcknowledgement=null;xpAcknowledgementStatus="";
            auto.reset(safety);lamps.reset();
            if(companion!=null)companion.reset();
            trainer.stop(safety);
            PvpTravel t=travel;if(t!=null)t.cancel(safety);
            publish();
        }
    }

    @Subscribe public void onStatChanged(StatChanged event)
    {
        if(!running || profile==null || !PvpProgress.PROTECTED.contains(event.getSkill())) return;
        Integer old=baseline.get(event.getSkill());
        if(old!=null && event.getXp()>old) {
            trainer.stop(event.getSkill().getName()+" XP increased; protected baseline violated.");
            PvpTravel t=travel;if(t!=null)t.cancel(event.getSkill().getName()+" XP increased; protected baseline violated.");
        }
    }

    @Subscribe(priority=1000)
    public void onMenuOptionClicked(MenuOptionClicked event)
    {
        if(!running||!config.preventProtectedXp()||client.getGameState()!=GameState.LOGGED_IN)return;
        String reason;
        try { reason=PvpXpGuard.blockClick(client,event); }
        catch(RuntimeException|LinkageError e) {
            // A recognizable high-risk action must fail closed even if metadata becomes unavailable.
            String action=PvpXpGuard.normalized(event.getMenuOption());
            if(!Set.of("attack","bury","scatter","cast","offer","sacrifice","worship","cremate").contains(action))return;
            event.consume();reason="Could not verify protected XP safety.";
        }
        if(reason.isEmpty())return;
        lastBlocked=reason;
        long now=System.nanoTime();
        if(now-nextBlockMessage>=0){
            nextBlockMessage=now+3_000_000_000L;
            try {client.addChatMessage(ChatMessageType.GAMEMESSAGE,"","[KSP XP Guard] "+reason,null);}catch(RuntimeException ignored){}
        }
        publish();
    }

    @Subscribe(priority=-1000)
    public void onMenuOpened(MenuOpened event)
    {
        if(!running||!config.preventProtectedXp()||client.getGameState()!=GameState.LOGGED_IN)return;
        try {
            MenuEntry[] current=client.getMenuEntries();
            MenuEntry[] filtered=PvpXpGuard.filter(client,current);
            if(filtered!=current){client.setMenuEntries(filtered);event.setMenuEntries(filtered);}
        }catch(RuntimeException|LinkageError ignored){/* final click guard remains active */}
    }

    private void refresh()
    {
        if(client.getGameState()!=GameState.LOGGED_IN || client.getLocalPlayer()==null) return;
        try {
            Map<Skill,Integer> xp=new EnumMap<>(Skill.class), levels=new EnumMap<>(Skill.class);
            for(Skill skill:Skill.values()) {
                if(skill==Skill.OVERALL)continue;
                xp.put(skill,client.getSkillExperience(skill));
                levels.put(skill,client.getRealSkillLevel(skill));
            }
            String key=configManager.getRSProfileKey();
            String guard="";
            if(key==null || key.isBlank()) {
                profile=null;baseline=Map.of();xpAcknowledgementStatus="";liveBank.reset();bankAssistant.reset();
                guard="Waiting for RuneScape profile; protected XP baseline not yet established.";
            } else if(!key.equals(profile)) {
                PvpTravel t=travel;if(t!=null)t.cancel("Account/profile changed; select travel again.");
                trainer.stop("Account/profile changed");
                auto.reset("Account/profile changed");lamps.reset();
                if(companion!=null)companion.reset();
                xpAcknowledgement=null;xpAcknowledgementStatus="";
                liveBank.reset();bankAssistant.reset();lastBlocked="";
                profile=key;
                String stored=configManager.getRSProfileConfiguration(PvpBuildConfig.GROUP,BASELINE);
                if(stored==null) {
                    // Establish the baseline only once per authenticated profile, with real skill data loaded.
                    boolean valid=true;
                    for(Skill skill:PvpProgress.PROTECTED) valid &= levels.get(skill)>0 && xp.get(skill)>=0;
                    if(!valid)profile=null;
                    if(valid) {
                        stored=PvpProgress.encodeBaseline(xp);
                        configManager.setRSProfileConfiguration(PvpBuildConfig.GROUP,BASELINE,stored);
                        // Verify persisted value before enabling travel.
                        stored=configManager.getRSProfileConfiguration(PvpBuildConfig.GROUP,BASELINE);
                    }
                }
                baseline=PvpProgress.parseBaseline(stored);
            }
            if(guard.isEmpty()) guard=PvpProgress.freezeViolation(baseline,xp);
            xpAcknowledgement=PvpProgress.xpAcknowledgement(profile,baseline,xp);
            Set<Quest> known=EnumSet.noneOf(Quest.class), done=EnumSet.noneOf(Quest.class);
            for(PvpTask task:PvpCatalog.TASKS) {
                if(task.quest!=null) readQuest(task.quest,known,done);
                for(Quest q:task.prerequisites)readQuest(q,known,done);
            }
            ItemContainer inventory=client.getItemContainer(InventoryID.INVENTORY);
            Map<Integer,Integer> bankStock=new HashMap<>();
            PvpCashBalance cash=readCash(inventory,bankStock);
            Set<WorldType> world=client.getWorldType();
            snapshot=new PvpProgress.Snapshot(levels,xp,done,known,world.contains(WorldType.MEMBERS),cash,
                client.getLocalPlayer().getCombatLevel(),guard,client.getLocalPlayer().getWorldLocation(),readSupplies(inventory,bankStock),client.getVarpValue(net.runelite.api.VarPlayer.QUEST_POINTS));
            safety=travelSafety(guard,world);
            String style=PvpXpGuard.currentStyle(client);
            preventiveStatus=config.preventProtectedXp()?"XP blocker: active · "+(style.isEmpty()?"Unknown style":style.replace('_',' ')):"XP blocker: disabled";
            PvpTravel t=travel;
            if(config.autoAdvance()!=autoWasEnabled) {
                autoWasEnabled=config.autoAdvance();
                auto.reset(autoWasEnabled?"Auto progression resumed":"Auto progression paused");lamps.reset();
                if(t!=null)t.cancel("Auto progression mode changed");
                trainer.stop("Auto progression mode changed");
            }
            // The starter/funding companion may run while doing its own task, but never
            // while this builder is walking or using its own crab trainer.
            boolean exclusive=t!=null&&t.busy()||trainer.active();
            String handoff=exclusive&&companion!=null?companion.block(config.autoAdvance()):"";
            if(!handoff.isEmpty()) {
                if(t!=null&&t.busy())t.cancel("Companion hand-off: "+handoff);
                if(trainer.active())trainer.stop("Companion hand-off");
                auto.resumeAfterInterruption(handoff);
            }
            if(t!=null)t.tick(snapshot,config,safety);
            boolean rewardOpen=PvpLampHandler.rewardOpen(client);
            if(rewardOpen&&t!=null&&t.busy()) {
                t.cancel("XP reward interface open");
                auto.resumeAfterInterruption("Waiting for XP reward");
            }
            if(!rewardOpen&&handoff.isEmpty())trainer.tick(client,snapshot,config,safety,t!=null&&t.busy());
            boolean otherFighter=companion!=null&&companion.busy();
            boolean lampBusy=otherFighter&&rewardOpen;
            if(lampBusy&&config.autoAdvance()&&config.autoXpLamps()&&companion!=null)companion.block(true);
            if(!lampBusy)lampBusy=lamps.tick(client,snapshot,config,safety,t!=null&&t.busy(),trainer.active()||otherFighter,interfaceOpen());
            if(!lampBusy&&t!=null&&config.autoAdvance()){
                bankAssistant.tick(client,snapshot,config,auto.task(),PvpProgress.recommend(snapshot,config),
                    safety.isEmpty()&&!t.busy()&&!trainer.active()&&!otherFighter&&handoff.isEmpty());
                auto.tick(snapshot,config,safety,interfaceOpen(),autoActions(t));
            }else bankAssistant.reset();
        } catch(RuntimeException ex) {
            snapshot=null;xpAcknowledgement=null;safety="Could not read account state: "+ex.getClass().getSimpleName();
            auto.reset(safety);
            trainer.stop(safety);
            PvpTravel t=travel;if(t!=null)t.cancel(safety);
        }
        publish();
    }

    private boolean visible(WidgetInfo id)
    {
        Widget w=client.getWidget(id);
        return w!=null&&!w.isHidden();
    }

    private boolean interfaceOpen()
    {
        return visible(WidgetInfo.BANK_CONTAINER)||visible(WidgetInfo.GRAND_EXCHANGE_WINDOW_CONTAINER)
            ||visible(WidgetInfo.DIALOG_OPTION)||visible(WidgetInfo.DIALOG_NPC_TEXT)
            ||visible(WidgetInfo.DIALOG_PLAYER_TEXT)||visible(WidgetInfo.DIALOG_SPRITE_TEXT)
            ||visible(WidgetInfo.LEVEL_UP);
    }

    private PvpAutoProgress.Actions autoActions(PvpTravel t)
    {
        return new PvpAutoProgress.Actions() {
            public boolean travelling(){return t.busy();}
            public boolean training(){return trainer.active();}
            public String routeBlock() {
                String handoff=companion==null?"":companion.block(true);
                if(!handoff.isEmpty())return handoff;
                if(Rs2Walker.getCurrentTarget()!=null)return "Waiting for another walker to release its target";
                return "";
            }
            public boolean request(PvpTask task,PvpTask.Waypoint wp) {
                return snapshot!=null&&safety.isEmpty()&&PvpProgress.evaluate(task,snapshot,config).status==PvpProgress.Status.READY
                    &&t.request(task,wp,snapshot.location);
            }
            public void cancelTravel(String reason){t.cancel(reason);}
            public void stopTraining(String reason){trainer.stop(reason);}
            public boolean crabNearby() {
                return snapshot!=null&&PvpSprintPolicy.inCrabArea(snapshot.location)&&PvpCrabTrainer.nearby(client,snapshot.location);
            }
            public String trainingBlock(PvpTask task) {
                String handoff=companion==null?"":companion.block(true);
                if(!handoff.isEmpty())return handoff;
                if(snapshot==null||!snapshot.supplies.known)return "Waiting for supplies";
                if(!snapshot.supplies.hasFood())return "Bring food before training";
                String passive=PvpXpGuard.passivePrayerRisk(client);if(!passive.isEmpty())return passive;
                if(!PvpCrabTrainer.nearby(client,snapshot.location))return "Move within reach of a Gemstone Crab or its cave";
                if(task.trainingSkill==Skill.RANGED&&snapshot.supplies.rangedShots(snapshot.level(Skill.RANGED))==0)
                    return "Equip usable Ranged ammunition";
                if(!PvpCrabTrainer.safeStyle(task.trainingSkill,PvpCrabTrainer.style(client)))
                    return task.trainingSkill==Skill.RANGED?"Equip ranged gear and select Rapid/Accurate (not Longrange)"
                        :"Equip a Strength weapon and select Aggressive (Strength-only)";
                return "";
            }
            public void startTraining(PvpTask task) {
                trainer.start(task.trainingSkill,snapshot,config);
                trainer.tick(client,snapshot,config,safety,false);
            }
        };
    }

    /** Use Microbot's existing per-profile bank mirror; never add a live bank container to it. */
    private PvpCashBalance readCash(ItemContainer inventory,Map<Integer,Integer> stock)
    {
        long carried=0;
        if(inventory!=null)for(Item item:inventory.getItems())
            if(item!=null&&item.getId()==ItemID.COINS&&item.getQuantity()>0)carried+=item.getQuantity();
        if(profile==null||!profile.equals(configManager.getRSProfileKey()))
            return new PvpCashBalance(carried,0,false);
        try {
            boolean bankOpen=visible(WidgetInfo.BANK_CONTAINER);
            boolean captured=bankOpen&&liveBank.capture(profile,client.getItemContainer(InventoryID.BANK));
            PvpCashBalance current=liveBank.balance(profile,carried,stock,captured);
            if(current!=null){
                if(!profile.equals(configManager.getRSProfileKey())){stock.clear();return new PvpCashBalance(carried,0,false);}
                return current;
            }
            // In 2.6.74 this checks the active RuneScape profile and world profile type,
            // restores persisted data if necessary, and is a no-op on an already loaded mirror.
            Rs2Bank.restoreBankMirrorCache();
            if(!Rs2Bank.hasBankMirrorSnapshot())return new PvpCashBalance(carried,0,false);
            long banked=0;
            for(Rs2ItemModel item:Rs2Bank.bankItems()) {
                if(item==null||item.getId()<=0||item.getQuantity()<=0)continue;
                if(item.getId()==ItemID.COINS)banked+=item.getQuantity();
                else stock.merge(item.getId(),item.getQuantity(),(a,b)->(int)Math.min(Integer.MAX_VALUE,(long)a+b));
            }
            if(!profile.equals(configManager.getRSProfileKey())){stock.clear();return new PvpCashBalance(carried,0,false);}
            return new PvpCashBalance(carried,banked,true);
        } catch(RuntimeException|LinkageError ex) {
            // Bank cache unavailable: retain inventory funds, never invent a bank balance.
            stock.clear();
            return new PvpCashBalance(carried,0,false);
        }
    }

    private PvpSprintSupplies readSupplies(ItemContainer inventory,Map<Integer,Integer> bankStock)
    {
        ItemContainer equipment=client.getItemContainer(InventoryID.EQUIPMENT);
        if(inventory==null||equipment==null)return PvpSprintSupplies.UNKNOWN;
        Map<Integer,Integer> items=new HashMap<>(),inventoryOnly=new HashMap<>();
        Set<Integer> equipped=new HashSet<>();
        for(ItemContainer container:new ItemContainer[]{inventory,equipment})
            for(Item item:container.getItems())if(item!=null&&item.getId()>0&&item.getQuantity()>0) {
                items.merge(item.getId(),item.getQuantity(),(a,b)->(int)Math.min(Integer.MAX_VALUE,(long)a+b));
                if(container==inventory)inventoryOnly.merge(item.getId(),item.getQuantity(),(a,b)->(int)Math.min(Integer.MAX_VALUE,(long)a+b));
                else equipped.add(item.getId());
            }
        long now=System.nanoTime();
        Set<Integer> priced=new HashSet<>(PvpShoppingPlan.PRICE_IDS);
        priced.addAll(inventoryOnly.keySet());priced.addAll(bankStock.keySet());priced.remove(ItemID.COINS);
        if(prices.isEmpty()||now-nextPriceRefresh>=0||!prices.keySet().containsAll(priced)) {
            Map<Integer,Long> fresh=now-nextPriceRefresh>=0?new HashMap<>():new HashMap<>(prices);
            for(int id:priced)if(!fresh.containsKey(id)) {
                try {
                    // Unknown/untradeable quest items remain checklist entries only.
                    net.runelite.api.ItemComposition definition=client.getItemDefinition(id);
                    fresh.put(id,definition!=null&&definition.isGeTradeable()?(long)Math.max(0,itemManager.getItemPrice(id)):0L);
                }
                catch(RuntimeException ignored) {fresh.put(id,0L);}
            }
            prices=Map.copyOf(fresh);if(now-nextPriceRefresh>=0)nextPriceRefresh=now+30_000_000_000L;
        }
        if(!cachedSales.known||salePrices!=prices||!saleInventory.equals(inventoryOnly)||!saleBank.equals(bankStock)||!saleEquipped.equals(equipped)) {
            cachedSales=PvpSalePlan.inspect(client,inventoryOnly,bankStock,equipped,prices);
            saleInventory=Map.copyOf(inventoryOnly);saleBank=Map.copyOf(bankStock);saleEquipped=Set.copyOf(equipped);salePrices=prices;
        }
        return new PvpSprintSupplies(items,prices,true,bankStock,cachedSales);
    }

    private void readQuest(Quest q,Set<Quest> known,Set<Quest> done)
    {
        if(known.contains(q))return;
        try {
            QuestState state=q.getState(client);
            if(state!=null) { known.add(q);if(state==QuestState.FINISHED)done.add(q); }
        } catch(RuntimeException ignored) { /* Unknown quest state remains locked. */ }
    }

    private String travelSafety(String guard,Set<WorldType> world)
    {
        if(!guard.isEmpty())return guard;
        if(WorldType.isPvpWorld(world) || WorldType.isDeadmanWorld(world) || WorldType.isHighRiskWorld(world)
            || world.contains(WorldType.BOUNTY) || world.contains(WorldType.PVP_ARENA) || world.contains(WorldType.LAST_MAN_STANDING))
            return "Travel disabled in PvP/high-risk worlds.";
        if(client.getVarbitValue(Varbits.IN_WILDERNESS)>0)return "Travel disabled while in Wilderness.";
        if(client.getVarpValue(AUTO_RETALIATE_VARP)!=1)return "Disable auto-retaliate before travel.";
        if(Rs2Walker.config==null || !Rs2Walker.config.avoidWilderness())return "Enable Avoid Wilderness in Shortest Path.";
        return "";
    }

    // EDT calls are forwarded to the client thread; always validate a fresh snapshot first.
    void requestTravel(PvpTask task,PvpTask.Waypoint waypoint)
    {
        clientThread.invokeLater(() -> {
            if(!running)return;
            pauseAuto("Manual travel");
            trainer.stop("Trainer stopped for travel");
            refresh();
            PvpTravel t=travel;
            if(t==null)return;
            if(snapshot==null || !safety.isEmpty()) { t.cancel(safety); }
            else if(companion!=null&&companion.busy()) {t.cancel("Stop KSP AIO Fighter before manual travel");}
            else {
                PvpProgress.Result result=PvpProgress.evaluate(task,snapshot,config);
                if(result.status!=PvpProgress.Status.READY) t.cancel(result.detail);
                else t.request(task,waypoint,snapshot.location);
            }
            publish();
        });
    }

    void setQuestGuide(boolean enable,PvpTask target)
    {
        clientThread.invokeLater(() -> {
            if(!running)return;
            PvpTravel t=travel;if(t!=null)t.cancel("Quest guide changed");
            trainer.stop("Quest guide changed");auto.reset("Quest guide changed");
            configManager.setConfiguration(PvpBuildConfig.GROUP,"guideQuest",target!=null&&target.quest!=null?target.id:"");
            configManager.setConfiguration(PvpBuildConfig.GROUP,"questGuide",enable);
            if(enable){configManager.setConfiguration(PvpBuildConfig.GROUP,"autoAdvance",true);autoWasEnabled=true;}
            if(client.getGameState()==GameState.LOGGED_IN)refresh();else publish();
        });
    }

    void walkQuestHelperStep(PvpTask task)
    {
        clientThread.invokeLater(() -> {
            if(!running||task==null||task.quest==null)return;
            boolean follow=config.autoAdvance()&&auto.task()==task;
            if(!follow)pauseAuto("Manual quest step travel");
            refresh();
            PvpTravel t=travel;if(t==null||t.busy())return;
            if(snapshot==null||!safety.isEmpty()||PvpProgress.evaluate(task,snapshot,config).status!=PvpProgress.Status.READY) {
                t.cancel("Quest requirements or travel safety not satisfied");publish();return;
            }
            if(companion!=null&&companion.busy()){t.cancel("Stop KSP AIO Fighter before quest step travel");publish();return;}
            try {
                PvpTask.Waypoint wp=PvpQuestHelperBridge.resolve(pluginManager,client,task);
                if(t.request(task,wp,snapshot.location)&&follow)auto.adoptWaypoint(task,wp);
            } catch(RuntimeException|LinkageError ex){t.cancel(ex.getMessage()==null?"Quest Helper step unavailable":ex.getMessage());}
            publish();
        });
    }

    void setMembership(PvpBuildConfig.Membership membership)
    {
        clientThread.invokeLater(() -> {
            if(!running)return;
            PvpTravel t=travel;if(t!=null)t.cancel("Account mode changed; select travel again.");
            trainer.stop("Account mode changed");
            auto.reset("Account mode changed");
            configManager.setConfiguration(PvpBuildConfig.GROUP,"membership",membership);
            if(client.getGameState()==GameState.LOGGED_IN)refresh();else publish();
        });
    }

    void setSprint(boolean enabled)
    {
        clientThread.invokeLater(() -> {
            if(!running)return;
            trainer.stop("Sprint mode changed.");
            auto.reset("Sprint mode changed.");
            PvpTravel t=travel;if(t!=null)t.cancel("Sprint mode changed.");
            configManager.setConfiguration(PvpBuildConfig.GROUP,"membershipSprint",enabled);
            if(enabled)configManager.setConfiguration(PvpBuildConfig.GROUP,"membership",PvpBuildConfig.Membership.MEMBERS);
            if(client.getGameState()==GameState.LOGGED_IN)refresh();else publish();
        });
    }

    void startTrainer(PvpTask task)
    {
        clientThread.invokeLater(() -> {
            if(!running)return;
            pauseAuto("Manual trainer");
            trainer.stop("Checking trainer prerequisites");
            refresh();
            PvpTravel t=travel;
            if(snapshot==null||!safety.isEmpty()||t==null||t.busy()||companion!=null&&companion.busy()
                ||task==null||!("gemrange".equals(task.id)||"gemstrength".equals(task.id))
                ||PvpProgress.evaluate(task,snapshot,config).status!=PvpProgress.Status.READY) {
                trainer.stop("Trainer unavailable: "+(safety.isEmpty()?"check selected crab task and travel":safety));
            } else {
                trainer.start(task.trainingSkill,snapshot,config);
                trainer.tick(client,snapshot,config,safety,false);
            }
            publish();
        });
    }

    void acknowledgeProtectedXp(PvpProgress.XpAcknowledgement confirmed)
    {
        clientThread.invokeLater(() -> {
            if(!running)return;
            if(confirmed==null||client.getGameState()!=GameState.LOGGED_IN||client.getLocalPlayer()==null
                ||!confirmed.profile.equals(profile)||!confirmed.profile.equals(configManager.getRSProfileKey())) {
                xpAcknowledgementStatus="XP acknowledgement rejected: account changed or logged out.";
                publish();return;
            }
            try {
                // Use the explicitly captured profile key so another account cannot be modified.
                String stored=configManager.getConfiguration(PvpBuildConfig.GROUP,confirmed.profile,BASELINE);
                Map<Skill,Integer> persisted=PvpProgress.parseBaseline(stored);
                Map<Skill,Integer> live=new EnumMap<>(Skill.class);
                for(Skill skill:PvpProgress.PROTECTED)live.put(skill,client.getSkillExperience(skill));
                PvpProgress.XpAcknowledgement fresh=PvpProgress.xpAcknowledgement(confirmed.profile,persisted,live);
                if(!confirmed.matches(fresh)||!confirmed.prior.equals(baseline)
                    ||!confirmed.profile.equals(configManager.getRSProfileKey())) {
                    xpAcknowledgementStatus="XP or profile changed. Review the current values and confirm again.";
                    refresh();return;
                }
                String replacement=PvpProgress.encodeBaseline(confirmed.replacement);
                configManager.setConfiguration(PvpBuildConfig.GROUP,confirmed.profile,BASELINE,replacement);
                String saved=configManager.getConfiguration(PvpBuildConfig.GROUP,confirmed.profile,BASELINE);
                if(!replacement.equals(saved)) {
                    xpAcknowledgementStatus="Could not verify the saved protected XP baseline. Progress remains locked.";
                    publish();return;
                }
                if(!confirmed.profile.equals(configManager.getRSProfileKey())) {
                    xpAcknowledgementStatus="Saved for the confirmed account; active profile changed.";
                    publish();return;
                }
                baseline=Map.copyOf(confirmed.replacement);
                xpAcknowledgement=null;
                String skill=confirmed.skill.getName();
                xpAcknowledgementStatus="Accepted "+confirmed.after+" "+skill+" XP. Further gains remain blocked.";
                auto.resumeAfterInterruption(skill+" XP acknowledged; re-evaluating progression");
                trainer.stop(skill+" XP acknowledged");
                PvpTravel t=travel;if(t!=null)t.cancel(skill+" XP acknowledged");
                refresh();
            } catch(RuntimeException ex) {
                xpAcknowledgementStatus="XP acknowledgement failed: "+ex.getClass().getSimpleName();
                publish();
            }
        });
    }

    void setAutoAdvance(boolean enabled)
    {
        clientThread.invokeLater(() -> {
            if(!running)return;
            if(!enabled)pauseAuto("Auto progression paused by user");
            else {
                configManager.setConfiguration(PvpBuildConfig.GROUP,"autoAdvance",true);
                autoWasEnabled=true;auto.reset("Auto progression resumed");lamps.reset();
                PvpTravel t=travel;if(t!=null)t.cancel("Automatic route restart");
                trainer.stop("Automatic trainer restart");
            }
            if(client.getGameState()==GameState.LOGGED_IN)refresh();else publish();
        });
    }

    private void pauseAuto(String reason)
    {
        if(config.autoAdvance())configManager.setConfiguration(PvpBuildConfig.GROUP,"autoAdvance",false);
        autoWasEnabled=false;
        auto.reset(reason);lamps.reset();
        PvpTravel t=travel;if(t!=null)t.cancel(reason);
        trainer.stop(reason);
    }

    void stopTrainer()
    {
        clientThread.invokeLater(() -> {
            if(config.autoAdvance())pauseAuto("Auto progression paused by user");
            trainer.stop("Trainer stopped by user; disengage if needed.");publish();
        });
    }

    void stopTravel()
    {
        clientThread.invokeLater(() -> {
            if(config.autoAdvance())pauseAuto("Auto progression paused by user");
            PvpTravel t=travel;if(t!=null)t.cancel("Travel stopped by user");publish();
        });
    }

    private synchronized void publish()
    {
        if(refreshPending)return;
        refreshPending=true;
        SwingUtilities.invokeLater(() -> {
            synchronized(this) { refreshPending=false; }
            PvpBuildPanel p=panel;PvpTravel t=travel;
            if(running && p!=null && t!=null)p.update(snapshot,safety,t.status(),t.busy(),trainer.status(),trainer.active(),auto.task(),auto.waypoint(),bankAssistant.status().isEmpty()?auto.status():bankAssistant.status(),xpAcknowledgement,xpAcknowledgementStatus,lamps.status(),preventiveStatus+(lastBlocked.isEmpty()?"":"<br>Last blocked: "+lastBlocked));
        });
    }

    private static BufferedImage icon()
    {
        BufferedImage image=new BufferedImage(24,24,BufferedImage.TYPE_INT_ARGB);
        Graphics2D g=image.createGraphics();
        try {
            g.setColor(new Color(220,178,101));
            g.setStroke(new BasicStroke(2.6f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
            g.drawLine(4,4,19,19);g.drawLine(20,4,5,19);
            g.drawLine(2,7,7,2);g.drawLine(17,2,22,7);
            g.drawLine(3,16,8,21);g.drawLine(16,21,21,16);
        } finally { g.dispose(); }
        return image;
    }
}
