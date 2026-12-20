package net.runelite.client.plugins.microbot.kspvpaccountbuilder;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;

/** Single owned shortest-path journey. A walker result alone is not proof of arrival. */
final class PvpTravel implements AutoCloseable
{
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread thread=new Thread(r,"ksp-pvp-account-walker"); thread.setDaemon(true); return thread;
    });
    interface Walker
    {
        WorldPoint currentTarget();
        boolean walk(PvpTask.Waypoint waypoint, java.util.function.BooleanSupplier cancelled);
        void clear();
    }

    private final Walker walker;

    PvpTravel() {
        this(new Walker(){
            public WorldPoint currentTarget(){return Rs2Walker.getCurrentTarget();}
            public boolean walk(PvpTask.Waypoint waypoint,java.util.function.BooleanSupplier cancelled){
                return Rs2Walker.walkUntil(waypoint.point,waypoint.radius,cancelled);
            }
            public void clear(){Rs2Walker.setTarget(null);}
        });
    }

    PvpTravel(Walker walker) { this.walker=walker; }

    private Journey active;
    private String status="Awaiting travel request";
    private boolean closed;

    private static final class Journey
    {
        final PvpTask task;
        final PvpTask.Waypoint waypoint;
        final long started=System.nanoTime();
        volatile boolean cancelled;
        volatile Thread worker;
        volatile boolean returned;
        volatile boolean accepted;
        volatile String error;
        Journey(PvpTask task,PvpTask.Waypoint waypoint) { this.task=task; this.waypoint=waypoint; }
    }

    synchronized boolean request(PvpTask task,PvpTask.Waypoint waypoint,WorldPoint here)
    {
        if(closed || active!=null) return false;
        if(waypoint.reached(here)) { status="Already at "+waypoint.label; return true; }
        if(walker.currentTarget()!=null) { status="Another walker target is active. Stop it first.";return false; }
        Journey journey=new Journey(task,waypoint); active=journey;
        status="Routing to "+waypoint.label;
        executor.execute(() -> {
            journey.worker=Thread.currentThread();
            try {
                if(!journey.cancelled) journey.accepted=walker.walk(waypoint,()->journey.cancelled);
            } catch(RuntimeException ex) { journey.error=ex.getClass().getSimpleName(); }
            finally {
                if(journey.cancelled) clearOwned(journey);
                journey.returned=true;
                journey.worker=null;
            }
        });
        return true;
    }

    synchronized void tick(PvpProgress.Snapshot snapshot,PvpBuildConfig config,String safety)
    {
        Journey j=active;
        if(j==null) return;
        if(j.cancelled) {
            clearOwned(j);
            if(j.returned) active=null;
            return;
        }
        if(snapshot==null || !safety.isEmpty()) { cancel(snapshot==null?"Logged out":safety);return; }
        if(PvpProgress.evaluate(j.task,snapshot,config).status!=PvpProgress.Status.READY) { cancel("Task no longer ready");return; }
        if(j.waypoint.reached(snapshot.location)) { cancel("Arrived at "+j.waypoint.label);return; }
        WorldPoint global=walker.currentTarget();
        if(global!=null && !global.equals(j.waypoint.point)) { cancel("Walker target changed by another action");return; }
        if(j.returned) {
            // A successful submission is not arrival. Keep observing if the owned target is still active.
            if(j.error!=null || !j.accepted || global==null) {
                cancel(j.error!=null?"Walker error: "+j.error:"Route ended before arrival; check access and retry");
            }
        }
        if(!j.cancelled && System.nanoTime()-j.started>180_000_000_000L) cancel("Travel timed out; inspect path and retry");
    }

    synchronized void cancel(String reason)
    {
        status=reason;
        Journey j=active;
        if(j==null) return;
        j.cancelled=true;
        Thread worker=j.worker;
        if(worker!=null) worker.interrupt();
        clearOwned(j);
        if(j.returned) active=null;
    }

    private void clearOwned(Journey j)
    {
        // Do not clear an unrelated plugin's target.
        if(j.waypoint.point.equals(walker.currentTarget())) walker.clear();
    }

    synchronized boolean busy() { return active!=null; }
    synchronized String status() { return status; }
    @Override public synchronized void close() {
        closed=true;cancel("Stopped");executor.shutdownNow();
    }
}
