package net.runelite.client.plugins.microbot.kspvpaccountbuilder;

import java.util.concurrent.Future;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.plugins.microbot.shortestpath.ShortestPathConfig;
import net.runelite.client.plugins.microbot.shortestpath.ShortestPathPlugin;
import net.runelite.client.plugins.microbot.shortestpath.pathfinder.Pathfinder;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;

/** Owns a visual Shortest Path target only. Never starts, stops or retries a walker. */
final class PvpTravel implements AutoCloseable
{
    interface Preview
    {
        String availability();
        boolean externalWalking();
        Object marker();
        boolean unmarkedRoute();
        void show(WorldPoint point);
        void hide();
        String routeStatus(WorldPoint point);
    }

    private final Preview preview;
    private PvpTask task;
    private PvpTask.Waypoint waypoint;
    private Object ownedMarker;
    private String status="No path selected";
    private boolean closed;

    PvpTravel(PluginManager manager,ConfigManager configs){this(new NativePreview(manager,configs));}
    PvpTravel(Preview preview){this.preview=preview;}

    synchronized String blockReason()
    {
        String unavailable=preview.availability();
        if(!unavailable.isEmpty())return unavailable;
        if(preview.externalWalking())return "Another walker is active — wait before showing a path";
        Object marker=preview.marker();
        if(marker!=null&&marker!=ownedMarker||marker==null&&preview.unmarkedRoute())
            return "Another Shortest Path target is active — clear it to show the guide path";
        return "";
    }

    synchronized boolean request(PvpTask next,PvpTask.Waypoint wp,WorldPoint here)
    {
        if(closed||next==null||wp==null||here==null)return false;
        if(wp.reached(here)){cancel("Already at "+wp.label);return true;}
        String blocked=blockReason();
        if(!blocked.isEmpty()){status=blocked;return false;}
        if(ownedMarker!=null&&ownedMarker==preview.marker()&&wp.point.equals(waypoint.point)){
            task=next;waypoint=wp;return true;
        }
        try {
            // setTarget is the native visual pin/pathfinder API, not the Walk menu action.
            preview.show(wp.point);
            ownedMarker=preview.marker();
            if(ownedMarker==null){task=null;waypoint=null;status="Path unavailable — try Show path";return false;}
            task=next;waypoint=wp;status="Calculating path to "+wp.label;return true;
        } catch(RuntimeException|LinkageError ex) {
            abandon("Path preview unavailable: "+ex.getClass().getSimpleName());return false;
        }
    }

    synchronized void tick(PvpProgress.Snapshot snapshot,PvpBuildConfig config,String safety)
    {
        if(ownedMarker==null)return;
        if(snapshot==null||!safety.isEmpty()){cancel(snapshot==null?"Logged out":safety);return;}
        if(waypoint.reached(snapshot.location)){cancel("Arrived at "+waypoint.label);return;}
        if(PvpProgress.evaluate(task,snapshot,config).status!=PvpProgress.Status.READY){
            cancel("Task no longer ready: "+task.name);return;
        }
        if(preview.externalWalking()||preview.marker()!=ownedMarker){
            abandon("Path changed or cleared — use Show path to restore");return;
        }
        String unavailable=preview.availability();
        if(!unavailable.isEmpty()){cancel(unavailable);return;}
        status=preview.routeStatus(waypoint.point)+" · "+waypoint.label;
    }

    private void abandon(String reason)
    {
        ownedMarker=null;task=null;waypoint=null;status=reason;
    }

    synchronized void cancel(String reason)
    {
        try {
            // Do not clear the shared pathfinder if the player/another plugin has taken over.
            if(ownedMarker!=null&&preview.marker()==ownedMarker&&!preview.externalWalking())preview.hide();
        } catch(RuntimeException|LinkageError ex) {
            reason+=" (could not hide preview)";
        } finally {abandon(reason);}
    }

    synchronized boolean busy(){return ownedMarker!=null;}
    synchronized String status(){return status;}
    @Override public synchronized void close(){closed=true;cancel("Plugin stopped");}

    private static final class NativePreview implements Preview
    {
        private final PluginManager manager;
        private final ConfigManager configs;
        NativePreview(PluginManager manager,ConfigManager configs){this.manager=manager;this.configs=configs;}

        private ShortestPathPlugin core()
        {
            for(Plugin plugin:manager.getPlugins())
                if(plugin instanceof ShortestPathPlugin&&manager.isPluginActive(plugin))return (ShortestPathPlugin)plugin;
            return null;
        }
        public String availability()
        {
            if(core()==null||ShortestPathPlugin.getPathfinderConfig()==null)return "Enable Microbot Shortest Path to show routes";
            ShortestPathConfig settings=configs.getConfig(ShortestPathConfig.class);
            if(!settings.drawTiles()&&!settings.drawMinimap()&&!settings.drawMap())return "Enable a Shortest Path drawing overlay";
            return "";
        }
        public boolean externalWalking(){return Rs2Walker.getCurrentTarget()!=null;}
        public Object marker(){return ShortestPathPlugin.getMarker();}
        public boolean unmarkedRoute(){
            Future<?> pending=ShortestPathPlugin.getPathfinderFuture();
            return ShortestPathPlugin.isStartPointSet()||ShortestPathPlugin.getPathfinder()!=null||pending!=null&&!pending.isDone();
        }
        public void show(WorldPoint point){
            ShortestPathPlugin plugin=core();
            if(plugin==null)throw new IllegalStateException("Shortest Path disabled");
            plugin.setTarget(point);
        }
        public void hide(){ShortestPathPlugin plugin=core();if(plugin!=null)plugin.setTarget(null);}
        public String routeStatus(WorldPoint point)
        {
            Pathfinder path=ShortestPathPlugin.getPathfinder();
            if(path==null||!path.getTargets().contains(point)||!path.isDone())return "Calculating shortest path";
            java.util.List<WorldPoint> points=path.getPath();
            if(points==null||points.isEmpty())return "No complete route found";
            if(!point.equals(points.get(points.size()-1)))return "Partial path — verify access and transports";
            return "Follow highlighted path manually";
        }
    }
}
