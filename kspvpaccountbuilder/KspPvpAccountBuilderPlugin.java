package net.runelite.client.plugins.microbot.kspvpaccountbuilder;

import com.google.inject.Provides;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.BasicStroke;
import java.awt.image.BufferedImage;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import net.runelite.api.*;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.StatChanged;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;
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
    public static final String VERSION="1.0.0";
    private static final String BASELINE="protectedXpV1";
    // Verified against Rs2Combat#setAutoRetaliate in Microbot 2.6.74: varp 172 = 1 when off.
    private static final int AUTO_RETALIATE_VARP=172;

    @Inject private Client client;
    @Inject private ClientThread clientThread;
    @Inject private ConfigManager configManager;
    @Inject private PvpBuildConfig config;
    @Inject private ClientToolbar toolbar;

    private volatile PvpBuildPanel panel;
    private volatile PvpTravel travel;
    private volatile boolean running;
    private NavigationButton navigation;
    private String profile;
    private Map<Skill,Integer> baseline=Map.of();
    private volatile PvpProgress.Snapshot snapshot;
    private volatile String safety="Log in";
    private boolean refreshPending;

    @Provides PvpBuildConfig provideConfig(ConfigManager manager) { return manager.getConfig(PvpBuildConfig.class); }

    @Override protected void startUp()
    {
        running=true;
        travel=new PvpTravel();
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
        PvpTravel old=travel;
        travel=null;
        if(old!=null) old.close();
        snapshot=null;profile=null;baseline=Map.of();safety="Stopped";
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
            PvpTravel t=travel;if(t!=null)t.cancel(safety);
            publish();
        }
    }

    @Subscribe public void onStatChanged(StatChanged event)
    {
        if(!running || profile==null || !PvpProgress.PROTECTED.contains(event.getSkill())) return;
        Integer old=baseline.get(event.getSkill());
        if(old!=null && event.getXp()>old) {
            PvpTravel t=travel;if(t!=null)t.cancel(event.getSkill().getName()+" XP increased; protected baseline violated.");
        }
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
                profile=null;baseline=Map.of();guard="Waiting for RuneScape profile; protected XP baseline not yet established.";
            } else if(!key.equals(profile)) {
                PvpTravel t=travel;if(t!=null)t.cancel("Account/profile changed; select travel again.");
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
            Set<Quest> known=EnumSet.noneOf(Quest.class), done=EnumSet.noneOf(Quest.class);
            for(PvpTask task:PvpCatalog.TASKS) {
                if(task.quest!=null) readQuest(task.quest,known,done);
                for(Quest q:task.prerequisites)readQuest(q,known,done);
            }
            ItemContainer inventory=client.getItemContainer(InventoryID.INVENTORY);
            int coins=inventory==null?0:inventory.count(995);
            Set<WorldType> world=client.getWorldType();
            snapshot=new PvpProgress.Snapshot(levels,xp,done,known,world.contains(WorldType.MEMBERS),coins,
                client.getLocalPlayer().getCombatLevel(),guard,client.getLocalPlayer().getWorldLocation());
            safety=travelSafety(guard,world);
            PvpTravel t=travel;
            if(t!=null)t.tick(snapshot,config,safety);
        } catch(RuntimeException ex) {
            snapshot=null;safety="Could not read account state: "+ex.getClass().getSimpleName();
            PvpTravel t=travel;if(t!=null)t.cancel(safety);
        }
        publish();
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
            refresh();
            PvpTravel t=travel;
            if(t==null)return;
            if(snapshot==null || !safety.isEmpty()) { t.cancel(safety); }
            else {
                PvpProgress.Result result=PvpProgress.evaluate(task,snapshot,config);
                if(result.status!=PvpProgress.Status.READY) t.cancel(result.detail);
                else t.request(task,waypoint,snapshot.location);
            }
            publish();
        });
    }

    void setMembership(PvpBuildConfig.Membership membership)
    {
        clientThread.invokeLater(() -> {
            if(!running)return;
            PvpTravel t=travel;if(t!=null)t.cancel("Account mode changed; select travel again.");
            configManager.setConfiguration(PvpBuildConfig.GROUP,"membership",membership);
            if(client.getGameState()==GameState.LOGGED_IN)refresh();else publish();
        });
    }

    void stopTravel()
    {
        clientThread.invokeLater(() -> { PvpTravel t=travel;if(t!=null)t.cancel("Travel stopped by user");publish(); });
    }

    private synchronized void publish()
    {
        if(refreshPending)return;
        refreshPending=true;
        SwingUtilities.invokeLater(() -> {
            synchronized(this) { refreshPending=false; }
            PvpBuildPanel p=panel;PvpTravel t=travel;
            if(running && p!=null && t!=null)p.update(snapshot,safety,t.status(),t.busy());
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
