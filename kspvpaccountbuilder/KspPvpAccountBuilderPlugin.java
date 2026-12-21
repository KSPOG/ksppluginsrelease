package net.runelite.client.plugins.microbot.kspvpaccountbuilder;

import com.google.inject.Provides;
import java.awt.BasicStroke;
import java.awt.Desktop;
import java.net.URI;
import javax.swing.JOptionPane;
import javax.swing.JTextField;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.EnumMap;
import java.util.Map;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.MenuEntry;
import net.runelite.api.Skill;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.MenuOpened;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.events.StatChanged;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.microbot.PluginConstants;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;

/** The original entry point and config group are retained for Source Loader upgrades. */
@PluginDescriptor(
        name = PluginConstants.KSP + "PvP XP Guard",
        description = "Prevents known unwanted Attack, Defence and Prayer XP actions; monitors exact protected XP per account.",
        tags = {"ksp","pvp","pure","xp","guard","attack styles"},
        authors = {"KSP"},
        version = KspPvpAccountBuilderPlugin.VERSION,
        minClientVersion = "2.6.74",
        enabledByDefault = PluginConstants.DEFAULT_ENABLED,
        isExternal = PluginConstants.IS_EXTERNAL
)
public class KspPvpAccountBuilderPlugin extends Plugin
{
    public static final String VERSION="1.2.4";
    private final PvpTrackerSnapshot trackerSnapshot=new PvpTrackerSnapshot();
    private volatile PvpTrackerBridge trackerBridge;
    @Inject private Client client;
    @Inject private ClientThread clientThread;
    @Inject private ConfigManager configManager;
    @Inject private PvpBuildConfig config;
    @Inject private ClientToolbar toolbar;

    private volatile boolean running;
    private volatile long lifecycle;
    private volatile PvpXpGuardPanel panel;
    private NavigationButton navigation;
    private String profile;
    private Map<Skill,Integer> baseline=Map.of(),lastObserved=Map.of();
    private String lastBlocked="",notice="";
    private long blockedClicks,nextBlockMessage;
    private volatile View view=View.waiting();

    @Provides PvpBuildConfig provideConfig(ConfigManager manager){return manager.getConfig(PvpBuildConfig.class);}

    @Override protected void startUp(){
        running=true;long generation=++lifecycle;
        resetAccount();view=View.waiting();
        SwingUtilities.invokeLater(()->{
            if(!running||lifecycle!=generation)return;
            PvpXpGuardPanel next=new PvpXpGuardPanel(this);
            panel=next;
            navigation=NavigationButton.builder().tooltip("KSP PvP XP Guard").priority(7).icon(icon()).panel(next).build();
            toolbar.addNavigation(navigation);
            next.update(view);
        });
        clientThread.invokeLater(()->{if(running&&lifecycle==generation)refresh();});
    }

    @Override protected void shutDown(){
        running=false;++lifecycle;stopTracker();resetAccount();view=View.waiting();
        PvpXpGuardPanel old=panel;panel=null;
        SwingUtilities.invokeLater(()->{
            if(old!=null&&navigation!=null&&navigation.getPanel()==old){toolbar.removeNavigation(navigation);navigation=null;}
        });
    }

    public void prepareHotUnload(){shutDown();}

    private void resetAccount(){
        profile=null;baseline=Map.of();lastObserved=Map.of();lastBlocked="";notice="";blockedClicks=0;nextBlockMessage=0;
        trackerSnapshot.reset();
    }

    @Subscribe public void onGameTick(GameTick event){if(running)refresh();}
    @Subscribe public void onGameStateChanged(GameStateChanged event){
        if(!running)return;
        if(event.getGameState()!=GameState.LOGGED_IN){
            // Region loading is not a new account/session. Preserve the observed XP and counter.
            if(event.getGameState()!=GameState.LOADING)resetAccount();
            publish(View.waiting());
        }
    }
    @Subscribe public void onStatChanged(StatChanged event){
        if(running&&PvpXpBaseline.PROTECTED.contains(event.getSkill()))refresh();
    }

    private boolean loggedIn(){return running&&client.getGameState()==GameState.LOGGED_IN;}

    /** Independent of baseline, sidebar, configuration of the old builder, and other plugins. */
    @Subscribe(priority=1000)
    public void onMenuOptionClicked(MenuOptionClicked event){
        if(!loggedIn())return;
        String reason=PvpXpGuard.blockClick(client,event,config.allowSafeAutoRetaliate());
        if(reason.isEmpty())return;
        blockedClicks++;lastBlocked=reason;
        long now=System.nanoTime();
        if(nextBlockMessage==0||now-nextBlockMessage>=0){nextBlockMessage=now+3_000_000_000L;chat("Blocked: "+reason);}
        refresh();
    }

    @Subscribe(priority=-1000)
    public void onMenuOpened(MenuOpened event){
        if(!loggedIn()||!config.hideUnsafeOptions())return;
        try {
            MenuEntry[] current=client.getMenuEntries();
            MenuEntry[] filtered=PvpXpGuard.filter(client,current,config.allowSafeAutoRetaliate());
            // Never make unsafe entries visible just because every supplied entry was rejected.
            if(filtered!=current){client.setMenuEntries(filtered);event.setMenuEntries(filtered);}
        }catch(RuntimeException|LinkageError ignored){/* final click guard remains available */}
    }

    private Map<Skill,Integer> protectedXp(){
        if(client.getLocalPlayer()==null)return Map.of();
        Map<Skill,Integer> xp=new EnumMap<>(Skill.class);
        for(Skill skill:PvpXpBaseline.PROTECTED){
            int level=client.getRealSkillLevel(skill),value=client.getSkillExperience(skill);
            if(level<1||value<0)return Map.of();
            xp.put(skill,value);
        }
        return PvpXpBaseline.valid(xp)?Map.copyOf(xp):Map.of();
    }

    private void refresh(){
        if(!loggedIn()){publish(View.waiting());return;}
        try {
            String key=configManager.getRSProfileKey();Map<Skill,Integer> xp=protectedXp();
            if(key==null||key.isBlank()||!PvpXpBaseline.valid(xp)){
                publish(new View(true,"Waiting for account XP",false,"",false,Map.of(),Map.of(),null,blockedClicks,lastBlocked,notice));return;
            }
            if(!key.equals(profile)){
                resetAccount();profile=key;
                String stored=configManager.getRSProfileConfiguration(PvpBuildConfig.GROUP,PvpXpBaseline.KEY);
                if(stored==null){
                    configManager.setRSProfileConfiguration(PvpBuildConfig.GROUP,PvpXpBaseline.KEY,PvpXpBaseline.encode(xp));
                    stored=configManager.getRSProfileConfiguration(PvpBuildConfig.GROUP,PvpXpBaseline.KEY);
                }
                baseline=PvpXpBaseline.parse(stored);
                lastObserved=baseline;
            }
            // Compare against the last tick as well as the persistent baseline; a real increase is
            // reported even if the player already acknowledged an older incident.
            if(PvpXpBaseline.matchesOrIncreased(lastObserved,xp)){
                String change=PvpXpBaseline.changes(lastObserved,xp);
                if(!change.isEmpty())chat("WARNING: "+change+". XP cannot be undone. Check your actions and style.");
            }
            lastObserved=xp;
            String style=PvpXpGuard.currentStyle(client);
            boolean retaliation=PvpXpGuard.retaliationOn(client);
            String risk=PvpXpGuard.combatRisk(client,"",config.allowSafeAutoRetaliate());
            if(retaliation&&!risk.isEmpty())risk="Auto-retaliate ON: stop combat and turn it off. "+risk;
            publish(new View(true,style.isEmpty()?"Unknown":style.replace('_',' '),retaliation,risk,true,
                baseline,xp,PvpXpBaseline.acknowledgement(profile,baseline,xp),blockedClicks,lastBlocked,notice));
        }catch(RuntimeException|LinkageError failure){
            publish(new View(true,"Unavailable",false,"Cannot verify combat or account state. Recheck before fighting.",false,
                Map.of(),Map.of(),null,blockedClicks,lastBlocked,notice));
        }
    }

    private void chat(String message){
        if(config.chatWarnings())try{client.addChatMessage(ChatMessageType.GAMEMESSAGE,"","[KSP XP Guard] "+message,null);}catch(RuntimeException ignored){}
    }

    /** Only an explicit user acknowledgement of the exact displayed incident updates a baseline. */
    void acknowledge(PvpXpBaseline.Acknowledgement expected){
        if(expected==null)return;
        long generation=lifecycle;
        clientThread.invokeLater(()->{
            if(!loggedIn()||lifecycle!=generation)return;
            try {
                String key=configManager.getRSProfileKey();Map<Skill,Integer> xp=protectedXp();
                Map<Skill,Integer> persisted=PvpXpBaseline.parse(configManager.getRSProfileConfiguration(PvpBuildConfig.GROUP,PvpXpBaseline.KEY));
                if(!expected.matches(key,persisted,xp)||!key.equals(profile)){
                    notice="XP or account changed. Review the current incident and try again.";refresh();return;
                }
                configManager.setRSProfileConfiguration(PvpBuildConfig.GROUP,PvpXpBaseline.KEY,PvpXpBaseline.encode(xp));
                baseline=PvpXpBaseline.parse(configManager.getRSProfileConfiguration(PvpBuildConfig.GROUP,PvpXpBaseline.KEY));
                notice=baseline.equals(xp)?"Incident acknowledged. Protection remains active.":"Unable to verify the saved baseline.";
                refresh();
            }catch(RuntimeException failure){notice="Unable to save acknowledgement.";refresh();}
        });
    }

    private void publish(View next){
        view=next;PvpXpGuardPanel target=panel;
        if(target!=null)target.enqueue(next);
        PvpTrackerBridge bridge=trackerBridge;
        if(bridge!=null){
            // Publish on the client thread; HTTP handlers only read immutable JSON snapshots.
            if(!next.loggedIn||!next.verified){bridge.clear();return;}
            try {
                String json=trackerSnapshot.capture(client,configManager,profile,baseline,next);
                if(json==null)bridge.clear();else bridge.publish(json,System.currentTimeMillis());
            }catch(RuntimeException|LinkageError failure){bridge.clear();}
        }
    }

    /** Local server starts only in response to the explicit panel button. */
    synchronized void openTracker(){
        if(!running)return;
        try {
            if(trackerBridge==null)trackerBridge=new PvpTrackerBridge();
            PvpTrackerBridge link=trackerBridge;URI uri=link.browserUri();
            trackerStatus("Local tracker running on port "+PvpTrackerBridge.PORT+". Opening browser…",true);
            clientThread.invokeLater(()->{if(running&&trackerBridge==link)refresh();});
            Thread opener=new Thread(()->{
                if(!running||trackerBridge!=link)return;
                try {
                    if(!Desktop.isDesktopSupported()||!Desktop.getDesktop().isSupported(Desktop.Action.BROWSE))throw new UnsupportedOperationException("Browser unavailable");
                    Desktop.getDesktop().browse(uri);
                    if(running&&trackerBridge==link)trackerStatus("Local tracker running. Reopen to reconnect.",true);
                }catch(Exception|LinkageError unavailable){
                    SwingUtilities.invokeLater(()->{
                        if(!running||trackerBridge!=link)return;
                        JTextField field=new JTextField(uri.toString(),26);field.setEditable(false);field.selectAll();
                        JOptionPane.showMessageDialog(panel,new Object[]{"Copy this private local link into your browser:",field},"Open PvP Progress Tracker",JOptionPane.INFORMATION_MESSAGE);
                        trackerStatus("Local tracker running. Open again for private link.",true);
                    });
                }
            },"ksp-pvp-tracker-browser");opener.setDaemon(true);opener.start();
        }catch(Exception|LinkageError failure){
            // Keep the preventive guard active if the local port or HTTP runtime is unavailable.
            trackerStatus("Could not start local tracker. Check port 8768 or use the manual HTML.",false);
        }
    }

    synchronized void stopTracker(){
        PvpTrackerBridge existing=trackerBridge;trackerBridge=null;
        if(existing!=null)existing.close();
        trackerSnapshot.reset();trackerStatus("Local tracker stopped. HTML progress is retained.",false);
    }

    private void trackerStatus(String text,boolean active){
        PvpXpGuardPanel target=panel;
        if(target!=null)SwingUtilities.invokeLater(()->{if(panel==target)target.trackerStatus(text,active);});
    }

    static final class View {
        final boolean loggedIn,verified,retaliation;
        final String style,risk,lastBlocked,notice;
        final Map<Skill,Integer> baseline,xp;
        final PvpXpBaseline.Acknowledgement acknowledgement;
        final long blockedClicks;
        View(boolean loggedIn,String style,boolean retaliation,String risk,boolean verified,Map<Skill,Integer> baseline,
             Map<Skill,Integer> xp,PvpXpBaseline.Acknowledgement acknowledgement,long blockedClicks,String lastBlocked,String notice){
            this.loggedIn=loggedIn;this.style=style;this.retaliation=retaliation;this.risk=risk;this.verified=verified;
            this.baseline=Map.copyOf(baseline);this.xp=Map.copyOf(xp);this.acknowledgement=acknowledgement;
            this.blockedClicks=blockedClicks;this.lastBlocked=lastBlocked;this.notice=notice;
        }
        static View waiting(){return new View(false,"Not logged in",false,"",false,Map.of(),Map.of(),null,0,"","");}
    }

    private static BufferedImage icon(){
        BufferedImage image=new BufferedImage(24,24,BufferedImage.TYPE_INT_ARGB);Graphics2D g=image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(81,172,111));g.setStroke(new BasicStroke(2.2f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
        g.drawPolygon(new int[]{12,21,19,12,5,3},new int[]{2,5,15,22,15,5},6);
        g.drawLine(7,12,10,15);g.drawLine(10,15,17,8);g.dispose();return image;
    }
}
