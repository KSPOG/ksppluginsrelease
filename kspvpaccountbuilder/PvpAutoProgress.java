package net.runelite.client.plugins.microbot.kspvpaccountbuilder;

import net.runelite.api.coords.WorldPoint;

/** Client-thread task lifecycle. Arrival is not task completion; no route is resubmitted every tick. */
final class PvpAutoProgress
{
    interface Actions
    {
        boolean travelling();
        boolean training();
        default String routeBlock(){return "";}
        boolean request(PvpTask task,PvpTask.Waypoint waypoint);
        void cancelTravel(String reason);
        void stopTraining(String reason);
        boolean crabNearby();
        String trainingBlock(PvpTask task);
        void startTraining(PvpTask task);
    }

    private volatile PvpTask task;
    private volatile PvpTask.Waypoint waypoint;
    private volatile String status="Auto progression idle";
    private boolean arrived, requested, trainerAttempted;
    private int batchGoal;
    private PvpBuildConfig.Membership lastMode;
    private boolean lastSprint,lastQuestGuide;
    private String lastGuideQuest="";

    PvpTask task(){return task;}
    PvpTask.Waypoint waypoint(){return waypoint;}
    String status(){return status;}

    void reset(String reason)
    {
        task=null;waypoint=null;arrived=false;requested=false;trainerAttempted=false;batchGoal=0;
        status=reason;
    }

    void resumeAfterInterruption(String reason)
    {
        if(!arrived)requested=false;
        trainerAttempted=false;
        status=reason;
    }

    void adoptWaypoint(PvpTask t,PvpTask.Waypoint wp)
    {
        if(task==t){waypoint=wp;arrived=false;requested=true;status="Travelling to "+wp.label;}
    }

    static boolean crab(PvpTask t)
    {
        return t!=null&&("gemrange".equals(t.id)||"gemstrength".equals(t.id));
    }

    static PvpTask.Waypoint destination(PvpTask t,WorldPoint here)
    {
        // Quest routes are ordered; only the initial waypoint is automated. Collection sites
        // and bank-check sites are alternatives, so favor the closest listed usable site.
        if(here!=null)for(PvpTask.Waypoint wp:t.waypoints)if(wp.reached(here))return wp;
        if(here!=null&&("sprintbank".equals(t.id)||"sprintfund".equals(t.id))) {
            PvpTask.Waypoint best=null;long score=Long.MAX_VALUE;
            for(PvpTask.Waypoint wp:t.waypoints) {
                if("sprintfund".equals(t.id)&&wp.label.equals("Grand Exchange"))continue;
                long d=Math.max(Math.abs((long)here.getX()-wp.point.getX()),Math.abs((long)here.getY()-wp.point.getY()))
                    +20L*Math.abs(here.getPlane()-wp.point.getPlane());
                if(d<score){score=d;best=wp;}
            }
            if(best!=null)return best;
        }
        return t.waypoints.isEmpty()?null:t.waypoints.get(0);
    }

    void tick(PvpProgress.Snapshot s,PvpBuildConfig c,String safety,boolean interfaceOpen,Actions a)
    {
        if(!c.autoAdvance()){status="Auto progression paused";return;}
        if(s==null){status="Waiting for account state";return;}
        if(!s.guard.isEmpty()) {status=s.guard;return;}

        boolean sprint=PvpSprintPolicy.active(c);
        if(lastMode!=c.membership()||lastSprint!=sprint||lastQuestGuide!=c.questGuide()||!java.util.Objects.equals(lastGuideQuest,c.guideQuest())) {
            if(lastMode!=null) {
                if(a.travelling())a.cancelTravel("Account mode changed");
                if(a.training())a.stopTraining("Account mode changed");
                reset("Account mode changed");
            }
            lastMode=c.membership();lastSprint=sprint;lastQuestGuide=c.questGuide();lastGuideQuest=c.guideQuest();
        }
        PvpTask next=PvpProgress.recommend(s,c);
        if(next!=null&&!PvpSprintPolicy.active(c)&&next.category==PvpTask.Category.MONEY&&!next.id.startsWith("sprint")&&s.cash.total()>=c.cashGoal())
            next=null;
        PvpTask current=task;
        // Finish a valid in-flight journey even if a bank mirror/inventory update temporarily
        // changes the recommendation. Protected XP and real task completion remain hard stops.
        if(current!=null&&a.travelling()&&PvpProgress.evaluate(current,s,c).status==PvpProgress.Status.READY)
            next=current;
        // Hold a manual quest or fixed-level starter task until its real completion, even if
        // picking up a feather or receiving intermediate quest XP changes the recommendation.
        if(current!=null&&PvpProgress.evaluate(current,s,c).status==PvpProgress.Status.READY
            &&(current.category==PvpTask.Category.QUEST||"sprintstarter".equals(current.id)||current.id.startsWith("guide_")
                ||!PvpSprintPolicy.active(c)&&current.trainingSkill!=null&&current.category!=PvpTask.Category.MONEY))
            next=current;
        // Do not leave an in-progress bank/GE transaction just because an intermediate
        // inventory update changed the recommendation. Re-evaluate when the interface closes.
        if(interfaceOpen&&current!=null&&current.category==PvpTask.Category.MONEY&&next!=current) {
            status="Finish the current bank/GE interaction";return;
        }

        boolean newBatch=crab(current)&&next==current&&s.level(current.trainingSkill)>=batchGoal;
        if(next!=current||newBatch) {
            if(a.travelling())a.cancelTravel("Progress changed: next task");
            if(a.training())a.stopTraining("Progress changed: next task");
            boolean sharedCrab=crab(current)&&crab(next)&&a.crabNearby();
            task=next;waypoint=next==null?null:destination(next,s.location);
            arrived=next!=null&&(sharedCrab||waypoint==null||waypoint.reached(s.location));
            requested=false;trainerAttempted=false;
            batchGoal=crab(next)?PvpSprintPolicy.milestoneFor(s.level(next.trainingSkill)):0;
            if(next==null){status="No ready progression task";return;}
        }
        if(task==null){status="No ready progression task";return;}
        if(!safety.isEmpty()) {
            if(!arrived)requested=false; // Safety cancellations may be retried after the issue clears.
            status=safety;return;
        }
        if(!arrived&&(waypoint==null||waypoint.reached(s.location)||crab(task)&&a.crabNearby()))arrived=true;
        if(a.travelling()){status=waypoint==null?"Walking to quest step":"Travelling to "+waypoint.label;return;}
        if(interfaceOpen){status="Finish or close the current interface";return;}
        if(!arrived) {
            if(requested){status="Route stopped before arrival. Pause/resume to retry.";return;}
            String routeBlock=a.routeBlock();
            if(!routeBlock.isEmpty()){status=routeBlock;return;}
            requested=true;
            if(a.request(task,waypoint))status="Travelling to "+waypoint.label;
            else status="Route unavailable. Pause/resume to retry.";
            return;
        }

        if(crab(task)) {
            if(a.training()){status="Training "+task.trainingSkill.getName()+" to "+batchGoal;return;}
            if(trainerAttempted){status="Trainer stopped. Check trainer status; pause/resume to retry.";return;}
            String reason=a.trainingBlock(task);
            if(!reason.isEmpty()){status=reason;return;}
            trainerAttempted=true;
            a.startTraining(task);
            status="Training "+task.trainingSkill.getName()+" to "+batchGoal;
        } else {
            // Moving away from the waypoint during a quest or manual task is expected.
            status=waypoint==null?"Complete "+task.name+" using the guide":"At task: "+task.name+" — complete it manually";
        }
    }
}
