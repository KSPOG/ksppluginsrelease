package net.runelite.client.plugins.microbot.kspvpaccountbuilder;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** One owned shortest-path journey; observed arrival, bounded recovery and named cancellations. */
final class PvpTravel implements AutoCloseable
{
    private static final Logger LOG=LoggerFactory.getLogger(PvpTravel.class);
    private static final int MAX_ATTEMPTS=4;
    private static final long RETRY_NS=TimeUnit.SECONDS.toNanos(3);
    private static final long STALL_NS=TimeUnit.SECONDS.toNanos(75);
    private static final long MAX_JOURNEY_NS=TimeUnit.MINUTES.toNanos(15);
    private static final long ARRIVAL_GRACE_NS=TimeUnit.SECONDS.toNanos(8);
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread thread=new Thread(r,"ksp-pvp-account-walker");thread.setDaemon(true);return thread;
    });

    interface Walker
    {
        WorldPoint currentTarget();
        boolean walk(PvpTask.Waypoint waypoint, java.util.function.BooleanSupplier completed);
        void clear(String reason);
    }

    private final Walker walker;
    private final LongSupplier clock;
    private Journey active;
    private String status="Awaiting travel request";
    private boolean closed;

    PvpTravel() {
        this(new Walker(){
            public WorldPoint currentTarget(){return Rs2Walker.getCurrentTarget();}
            public boolean walk(PvpTask.Waypoint waypoint,java.util.function.BooleanSupplier completed){
                return Rs2Walker.walkUntil(waypoint.point,waypoint.radius,completed);
            }
            public void clear(String reason){Rs2Walker.clearWalkingRoute("ksp-pvp-builder:"+reason);}
        });
    }

    PvpTravel(Walker walker){this(walker,System::nanoTime);}
    PvpTravel(Walker walker,LongSupplier clock){this.walker=walker;this.clock=clock;}

    private static final class Journey
    {
        final PvpTask task;
        final PvpTask.Waypoint waypoint;
        final long started;
        long lastMove,arrivalAt;
        WorldPoint lastLocation;
        int attempts;
        volatile long returnedAt;
        volatile boolean cancelled,arrived,returned;
        volatile Thread worker;
        volatile String error;
        Journey(PvpTask task,PvpTask.Waypoint waypoint,WorldPoint here,long now) {
            this.task=task;this.waypoint=waypoint;lastLocation=here;started=lastMove=now;
        }
    }

    synchronized boolean request(PvpTask task,PvpTask.Waypoint waypoint,WorldPoint here)
    {
        if(closed||active!=null)return false;
        if(waypoint.reached(here)){status="Already at "+waypoint.label;return true;}
        if(walker.currentTarget()!=null){status="Waiting for another walker to release its target";return false;}
        Journey j=new Journey(task,waypoint,here,clock.getAsLong());
        active=j;launch(j);return true;
    }

    private void launch(Journey j)
    {
        j.returned=false;j.error=null;j.attempts++;
        j.lastMove=clock.getAsLong();
        status=(j.attempts==1?"Routing":"Retry "+j.attempts+"/"+MAX_ATTEMPTS)+" to "+j.waypoint.label;
        LOG.info("[KSP PvP Builder] {} | task={} target={}",status,j.task.id,j.waypoint.point);
        executor.execute(() -> {
            j.worker=Thread.currentThread();
            try {
                if(!j.cancelled&&!j.arrived)walker.walk(j.waypoint,()->j.cancelled||j.arrived);
            } catch(RuntimeException|LinkageError ex){j.error=ex.getClass().getSimpleName();}
            finally {
                // A finished worker never clears the global walker: another route may own it now.
                j.worker=null;j.returnedAt=clock.getAsLong();j.returned=true;
            }
        });
    }

    synchronized void tick(PvpProgress.Snapshot snapshot,PvpBuildConfig config,String safety)
    {
        Journey j=active;
        if(j==null)return;
        long now=clock.getAsLong();
        if(j.cancelled){if(j.returned)active=null;return;}
        if(snapshot==null||!safety.isEmpty()){cancel(snapshot==null?"Logged out":safety);return;}
        if(j.arrived||j.waypoint.reached(snapshot.location)) {
            if(!j.arrived){j.arrived=true;j.arrivalAt=now;status="Arrived at "+j.waypoint.label;}
            if(j.returned){active=null;return;}
            // Signal normal completion instead of interrupting the pathfinder at the arrival radius.
            if(now-j.arrivalAt>=ARRIVAL_GRACE_NS)cancel("Arrived at "+j.waypoint.label+"; walker cleanup");
            return;
        }
        if(PvpProgress.evaluate(j.task,snapshot,config).status!=PvpProgress.Status.READY){
            cancel("Task no longer ready: "+j.task.name);return;
        }
        if(snapshot.location!=null&&!snapshot.location.equals(j.lastLocation)){
            j.lastLocation=snapshot.location;j.lastMove=now;
        }
        if(now-j.started>=MAX_JOURNEY_NS){cancel("Journey time limit reached");return;}
        if(!j.returned) {
            // The core may use intermediate targets for banked transports and door recovery.
            // Do not mistake a different target or a temporarily null target for cancellation.
            if(now-j.lastMove>=STALL_NS)cancel("No movement for 75 seconds; inspect route");
            return;
        }
        if(walker.currentTarget()!=null) {
            status="Waiting for the walker to release its target";
            if(now-j.returnedAt>=STALL_NS){status="Walker still busy; pause/resume after it stops";active=null;}
            return;
        }
        if(now-j.returnedAt<RETRY_NS) {
            status="Route interrupted; recovering in a moment";return;
        }
        if(j.attempts>=MAX_ATTEMPTS) {
            status="Route ended before arrival after "+j.attempts+" attempts"+(j.error==null?"":": "+j.error);
            LOG.warn("[KSP PvP Builder] {} | target={}",status,j.waypoint.point);active=null;return;
        }
        launch(j);
    }

    synchronized void cancel(String reason)
    {
        Journey j=active;
        if(j==null){status=reason;return;}
        if(j.cancelled)return;
        status=reason;j.cancelled=true;
        LOG.info("[KSP PvP Builder] Cancel route | reason={} task={} target={}",reason,j.task.id,j.waypoint.point);
        Thread worker=j.worker;
        // Only a live, owned target may be cleared, once. Never clear a foreign or completed route.
        try {
            if(worker!=null&&!j.returned&&j.waypoint.point.equals(walker.currentTarget()))
                walker.clear(reason);
        } catch(RuntimeException|LinkageError ex) {
            LOG.warn("[KSP PvP Builder] Route clear failed: {}",ex.toString());
        } finally {
            if(worker!=null)worker.interrupt();
        }
        if(j.returned)active=null;
    }

    synchronized boolean busy(){return active!=null;}
    synchronized String status(){return status;}
    @Override public synchronized void close(){
        closed=true;cancel("Plugin stopped");executor.shutdownNow();
    }
}
