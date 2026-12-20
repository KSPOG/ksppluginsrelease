package net.runelite.client.plugins.microbot.kspvpaccountbuilder;

import net.runelite.api.Quest;
import net.runelite.api.Skill;
import net.runelite.api.coords.WorldPoint;
import static net.runelite.api.Skill.*;

/** Membership-time optimization: fund necessities, one access quest, train both skills in batches. */
final class PvpSprintPolicy
{
    private static final int[] MILESTONES={10,20,40,50,60,70,80,90,99};
    private PvpSprintPolicy() {}

    static boolean active(PvpBuildConfig c){return c.membership()==PvpBuildConfig.Membership.MEMBERS&&c.membershipSprint();}
    static boolean allowedTask(PvpTask t) {
        return t.id.equals("childrensun")||t.id.equals("gemrange")||t.id.equals("gemstrength")
            ||t.id.equals("sprintstarter")||t.id.equals("sprintfund")||t.id.equals("sprintstock")||t.id.equals("sprintbank")
            ||t.id.equals("ranged")||t.id.equals("strength")||t.id.equals("sandcrabs")||t.id.equals("sandstrength");
    }

    static int nextMilestone(PvpProgress.Snapshot s)
    {
        int low=Math.min(s.level(RANGED),s.level(STRENGTH));
        for(int m:MILESTONES)if(low<m)return m;
        return 99;
    }

    static int milestoneFor(int level) { for(int m:MILESTONES)if(level<m)return m;return 99; }

    static Skill nextSkill(PvpProgress.Snapshot s)
    {
        int m=nextMilestone(s);
        // Ranged first in each batch, then Strength, so the two remain balanced without changing every level.
        return s.level(RANGED)<m?RANGED:STRENGTH;
    }

    static PvpTask recommend(PvpProgress.Snapshot s,PvpBuildConfig c)
    {
        if(s==null||!s.guard.isEmpty()||!s.memberWorld)return null;
        if(s.level(RANGED)>=99&&s.level(STRENGTH)>=99)return null;
        Skill skill=nextSkill(s);
        PvpSprintSupplies supplies=s.supplies;
        if(!supplies.known)return null;
        boolean unlocked=s.completed.contains(Quest.CHILDREN_OF_THE_SUN);
        boolean inCrabArea=inCrabArea(s.location);
        // Don't travel away to restock when a usable local alternative exists.
        int shots=supplies.rangedShots(s.level(RANGED));
        int preferredBuffer=inCrabArea?1:100;
        boolean rangedReady=shots>=preferredBuffer;
        boolean food=supplies.hasFood();
        PvpSprintSupplies.Offer purchase=supplies.ammunition(s.level(RANGED),s.cash.total());
        boolean canFund= purchase!=null || s.cash.total()>=1000 || supplies.hasSaleableLoot();

        if(!food || skill==RANGED&&!rangedReady)
        {
            if(canFund) return ready("sprintstock",s,c);
            // Do not assume a closed, never-synchronized bank is empty.
            if(!s.cash.bankKnown)return ready("sprintbank",s,c);
            // Fresh accounts can train free Strength and collect food/feathers before buying ammo.
            if(!unlocked&&s.level(STRENGTH)<10) return ready("sprintstarter",s,c);
            // If safely stocked with food in the rainforest, keep training Strength rather than wasting that trip.
            if(inCrabArea&&food&&s.level(STRENGTH)<99)return ready("gemstrength",s,c);
            return ready("sprintfund",s,c);
        }
        if(!unlocked)
        {
            PvpTask quest=ready("childrensun",s,c);
            // If the quest state is unavailable, use accessible no-quest crab methods instead.
            if(quest!=null)return quest;
            PvpTask sand=ready(skill==RANGED?"sandcrabs":"sandstrength",s,c);
            return sand!=null?sand:ready(skill==RANGED?"ranged":"strength",s,c);
        }
        return ready(skill==RANGED?"gemrange":"gemstrength",s,c);
    }

    static boolean inCrabArea(WorldPoint p)
    {
        // Broad staging vicinity; never used as proof of a valid combat target.
        return p!=null&&p.getPlane()==0&&p.getX()>=1210&&p.getX()<=1335&&p.getY()>=3100&&p.getY()<=3235;
    }

    static String advice(PvpProgress.Snapshot s)
    {
        if(s==null)return "Log in for live supply advice.";
        if(!s.supplies.known)return "Waiting for inventory and equipment.";
        int shots=s.supplies.rangedShots(s.level(RANGED));
        PvpSprintSupplies.Offer offer=s.supplies.ammunition(s.level(RANGED),s.cash.total());
        return "Usable ranged ammo: "+String.format("%,d",shots)+"; food: "+(s.supplies.hasFood()?"yes":"needed")
            +". "+(offer==null?"Check cheaper arrows/darts or collect drops if ammunition runs out.":"Affordable batch: "+offer.description()+". Confirm actual GE price.")
            +" Keep cash for food and travel."
            +(!s.cash.bankKnown?" Open your bank to include its coins.":s.cash.banked>0?" Withdraw banked GP before purchases.":"");
    }

    private static PvpTask ready(String id,PvpProgress.Snapshot s,PvpBuildConfig c)
    {
        for(PvpTask task:PvpCatalog.TASKS)if(task.id.equals(id))
            return PvpProgress.evaluate(task,s,c).status==PvpProgress.Status.READY?task:null;
        return null;
    }
}
