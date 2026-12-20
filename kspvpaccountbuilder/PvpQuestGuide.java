package net.runelite.client.plugins.microbot.kspvpaccountbuilder;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.runelite.api.Quest;
import net.runelite.api.Skill;
import net.runelite.api.coords.WorldPoint;
import static net.runelite.api.Skill.*;

/** Deterministic quest/skill dependency resolver. It observes actual skill and quest completion. */
final class PvpQuestGuide {
    private static final Map<String,PvpTask> REQUIREMENTS=new ConcurrentHashMap<>();
    private PvpQuestGuide(){}

    static PvpTask next(PvpProgress.Snapshot s,PvpBuildConfig c) {
        PvpTask goal=nextQuest(s,c);
        if(goal==null||goal.quest==null)return goal;
        // Exact, positively priced tradeable material gaps are preflighted. Items which
        // are untradeable/unknown or obtained during quests are manual guide checks.
        if(PvpQuestItems.hasBankNeed(goal,s.supplies))return getTask("sprintbank");
        long needed=PvpQuestItems.missingPricedCost(goal,s.supplies);
        if(needed>0){
            if(!s.cash.bankKnown)return getTask("sprintbank");
            long total=s.cash.total(),spendable=total-total/5;
            if(needed<=spendable)return getTask("sprintstock");
            long potential=s.supplies.sales.estimatedGross;
            long projected=potential>Long.MAX_VALUE-total?Long.MAX_VALUE:total+potential;
            if(s.supplies.sales.known&&needed<=projected-projected/5)return getTask("sprintstock");
            return getTask("sprintfund");
        }
        return goal;
    }

    private static PvpTask nextQuest(PvpProgress.Snapshot s,PvpBuildConfig c) {
        if(s==null||!s.guard.isEmpty())return null;
        PvpTask goal=null;
        for(PvpTask t:PvpCatalog.TASKS)if(t.quest!=null&&t.id.equals(c.guideQuest())){goal=t;break;}
        if(goal!=null&&!s.completed.contains(goal.quest)){
            PvpTask dependency=resolve(goal,s,c,EnumSet.noneOf(Quest.class));
            if(dependency!=null)return dependency;
        }
        PvpTask best=null;long bestScore=Long.MAX_VALUE;
        for(PvpTask t:PvpCatalog.TASKS){
            if(t.quest==null||PvpProgress.evaluate(t,s,c).status!=PvpProgress.Status.READY)continue;
            // Access and XP utility first in the sprint; otherwise noncombat, low-dependency
            // and nearer quests first. Avoid claiming this is a globally optimal game route.
            long distance=1000;
            if(s.location!=null&&!t.waypoints.isEmpty()){
                WorldPoint p=t.waypoints.get(0).point;
                distance=Math.min(1000,Math.abs((long)p.getX()-s.location.getX())+Math.abs((long)p.getY()-s.location.getY()));
            }
            long score=(t.earnsCombatXp?2000:0)+t.levels.size()*100L+t.prerequisites.size()*100L+distance;
            long cost=PvpQuestItems.missingPricedCost(t,s.supplies);
            long cash=s.cash.total();
            if(cost>cash-cash/5)score+=5000;
            else if(cost>0)score+=Math.min(500,cost/20);
            if("childrensun".equals(t.id)&&PvpSprintPolicy.active(c))score=-1;
            if(score<bestScore){bestScore=score;best=t;}
        }
        return best;
    }

    static PvpTask plannedQuest(PvpProgress.Snapshot s,PvpBuildConfig c) {
        if(s==null||!c.questGuide())return null;
        PvpTask wanted=nextQuest(s,c);
        return wanted!=null&&wanted.quest!=null?wanted:null;
    }

    private static PvpTask getTask(String id){
        for(PvpTask t:PvpCatalog.TASKS)if(t.id.equals(id))return t;
        return null;
    }

    private static PvpTask resolve(PvpTask goal,PvpProgress.Snapshot s,PvpBuildConfig c,Set<Quest> visiting){
        if(!visiting.add(goal.quest)||goal.members&&(!s.memberWorld||c.membership()!=PvpBuildConfig.Membership.MEMBERS))return null;
        if(!goal.manualChecks.isEmpty())return null;
        if(PvpProgress.evaluate(goal,s,c).status==PvpProgress.Status.READY)return goal;
        for(Quest pre:goal.prerequisites)if(!s.completed.contains(pre)){
            for(PvpTask t:PvpCatalog.TASKS)if(t.quest==pre){
                PvpTask dependency=resolve(t,s,c,visiting);
                if(dependency!=null)return dependency;
            }
            return null;
        }
        for(Map.Entry<Skill,Integer> req:goal.levels.entrySet()){
            Skill sk=req.getKey();int level=req.getValue();
            if(s.level(sk)>=level)continue;
            if(PvpProgress.PROTECTED.contains(sk)||sk==HITPOINTS||sk==STRENGTH&&level>PvpProgress.target(sk,c)
                ||sk==RANGED&&level>PvpProgress.target(sk,c)||sk==MAGIC&&level>PvpProgress.target(sk,c))return null;
            boolean combat=sk==STRENGTH||sk==RANGED||sk==MAGIC;
            if(combat&&s.combat>=PvpProgress.combatCap(c))return null;
            // For combat prerequisites share the sprint supply/funding decisions rather than
            // walking into combat with no food/ammunition. Do not divert to optional quests.
            if(combat&&PvpSprintPolicy.active(c)){
                PvpTask supply=PvpSprintPolicy.recommend(s,c);
                if(supply!=null&&supply.category==PvpTask.Category.MONEY)return supply;
            }
            PvpTask task=requirement(goal,sk,level);
            return PvpProgress.evaluate(task,s,c).status==PvpProgress.Status.READY?task:null;
        }
        return null;
    }

    private static PvpTask requirement(PvpTask goal,Skill skill,int level){
        String id="guide_"+goal.id+"_"+skill.name().toLowerCase(java.util.Locale.ROOT)+"_"+level;
        return REQUIREMENTS.computeIfAbsent(id,key->{
            PvpTask.Waypoint wp=location(skill);
            boolean combat=skill==STRENGTH||skill==RANGED||skill==MAGIC;
            return new PvpTask(key,skill.getName()+" "+level+" for "+goal.name,
                combat?PvpTask.Category.COMBAT:PvpTask.Category.REQUIREMENT,goal.members,null,List.of(),Map.of(),Map.of(),
                skill,level,combat,0,"Train "+skill.getName()+" to "+level+" for "+goal.name+
                ". Use the linked skill guide; no protected XP. Check the Shop tab for supplies. For tools with Attack requirements use them from inventory.",
                "Unlocks the quest requirement","Manual training / eligible KSP companion",
                skill.getName().replace(' ','_')+"_training",wp);
        });
    }

    private static PvpTask.Waypoint location(Skill skill){
        switch(skill){
            case STRENGTH:case RANGED:case MAGIC:return new PvpTask.Waypoint("Lumbridge chickens",3230,3296,0,4);
            case MINING:return new PvpTask.Waypoint("Varrock east mine",3284,3363,0,4);
            case WOODCUTTING:return new PvpTask.Waypoint("Varrock trees",3166,3415,0,5);
            case AGILITY:return new PvpTask.Waypoint("Gnome Stronghold course",2474,3436,0,5);
            case THIEVING:return new PvpTask.Waypoint("Lumbridge",3222,3218,0,4);
            case FISHING:return new PvpTask.Waypoint("Draynor fishing spot",3086,3229,0,4);
            default:return new PvpTask.Waypoint("Grand Exchange supplies",3165,3487,0,4);
        }
    }
}
