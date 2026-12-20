package net.runelite.client.plugins.microbot.kspvpaccountbuilder;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.runelite.api.Experience;
import net.runelite.api.Quest;
import net.runelite.api.Skill;
import net.runelite.api.coords.WorldPoint;
import static net.runelite.api.Skill.*;

/** Pure policy: never modifies the client or starts another plugin. */
final class PvpProgress
{
    static final List<Skill> PROTECTED = List.of(ATTACK, DEFENCE, PRAYER);

    enum Status { READY, COMPLETE, LOCKED }

    static final class Result
    {
        final Status status;
        final String detail;
        Result(Status status, String detail) { this.status=status; this.detail=detail; }
    }

    static final class Snapshot
    {
        final Map<Skill,Integer> levels, xp;
        final Set<Quest> completed, known;
        final boolean memberWorld;
        final int combat,questPoints;
        final PvpCashBalance cash;
        final String guard;
        final WorldPoint location;
        final PvpSprintSupplies supplies;

        Snapshot(Map<Skill,Integer> levels, Map<Skill,Integer> xp, Set<Quest> completed, Set<Quest> known,
            boolean memberWorld, PvpCashBalance cash, int combat, String guard, WorldPoint location)
        {
            this(levels,xp,completed,known,memberWorld,cash,combat,guard,location,PvpSprintSupplies.UNKNOWN);
        }

        Snapshot(Map<Skill,Integer> levels, Map<Skill,Integer> xp, Set<Quest> completed, Set<Quest> known,
            boolean memberWorld, PvpCashBalance cash, int combat, String guard, WorldPoint location,PvpSprintSupplies supplies)
        {
            this(levels,xp,completed,known,memberWorld,cash,combat,guard,location,supplies,-1);
        }

        Snapshot(Map<Skill,Integer> levels, Map<Skill,Integer> xp, Set<Quest> completed, Set<Quest> known,
            boolean memberWorld, PvpCashBalance cash, int combat, String guard, WorldPoint location,
            PvpSprintSupplies supplies,int questPoints)
        {
            this.supplies=supplies;this.questPoints=questPoints;
            this.levels=Map.copyOf(levels); this.xp=Map.copyOf(xp);
            this.completed=Set.copyOf(completed); this.known=Set.copyOf(known);
            this.memberWorld=memberWorld; this.cash=cash; this.combat=combat;
            this.guard=guard; this.location=location;
        }
        int level(Skill skill) { return levels.getOrDefault(skill,0); }
    }

    static Result evaluate(PvpTask task, Snapshot s, PvpBuildConfig config)
    {
        if (s == null) return locked("Log in to load real levels and quest state.");
        if (task.quest != null && s.completed.contains(task.quest)) return new Result(Status.COMPLETE,"Quest complete");
        if (task.members && (config.membership()!=PvpBuildConfig.Membership.MEMBERS || !s.memberWorld))
            return locked("Requires members mode and a members world.");
        if (task.quest != null && !s.known.contains(task.quest)) return locked("Quest state is unavailable.");
        List<String> missing = new ArrayList<>();
        if(task.minimumQuestPoints>0&&(s.questPoints<task.minimumQuestPoints))
            missing.add("Quest points: "+(s.questPoints<0?"unknown":s.questPoints)+"/"+task.minimumQuestPoints);
        if(!task.manualChecks.isEmpty())missing.add("Manual check: "+task.manualChecks);
        for (Quest q : task.prerequisites)
            if (!s.completed.contains(q)) missing.add("Quest: " + q.getName());
        for (Map.Entry<Skill,Integer> e : task.levels.entrySet())
            if (s.level(e.getKey()) < e.getValue()) missing.add(e.getKey().getName() + " " + s.level(e.getKey()) + "/" + e.getValue());
        for (Skill skill : PROTECTED)
            if (task.fixedXp.getOrDefault(skill,0)>0 || task.trainingSkill==skill)
                return locked("Protected skill XP is not allowed: "+skill.getName());
            else if (task.levels.getOrDefault(skill,0)>s.level(skill))
                return locked("Never train a protected skill for a requirement.");
        if (!missing.isEmpty()) return locked(String.join("; ",missing));
        if (task.trainingSkill!=null && task.category!=PvpTask.Category.MONEY)
        {
            int target=task.goalLevel>0?task.goalLevel:target(task.trainingSkill,config);
            if (s.level(task.trainingSkill)>=target) return new Result(Status.COMPLETE,"Target reached: "+target);
        }
        if (!s.guard.isEmpty()) return locked(s.guard);
        if (task.earnsCombatXp || task.fixedXp.containsKey(MAGIC) || task.fixedXp.containsKey(RANGED) || task.fixedXp.containsKey(STRENGTH))
        {
            if (s.combat>=combatCap(config)) return locked("Combat ceiling reached.");
            for (Skill sk : List.of(MAGIC,RANGED,STRENGTH))
            {
                int reward=task.fixedXp.getOrDefault(sk,0);
                if (reward>0 && projectedLevel(s,sk,reward)>target(sk,config))
                    return locked("Fixed "+sk.getName()+" reward exceeds configured target.");
            }
            if (task.trainingSkill!=null && s.level(task.trainingSkill)>=target(task.trainingSkill,config))
                return locked("Configured "+task.trainingSkill.getName()+" target reached.");
            int projected = Experience.getCombatLevel(s.level(ATTACK), projectedLevel(s,STRENGTH,task.fixedXp.getOrDefault(STRENGTH,0)),
                s.level(DEFENCE), s.level(HITPOINTS), projectedLevel(s,MAGIC,task.fixedXp.getOrDefault(MAGIC,0)),
                projectedLevel(s,RANGED,task.fixedXp.getOrDefault(RANGED,0)),s.level(PRAYER));
            if (projected>combatCap(config)) return locked("Fixed XP would exceed combat ceiling (HP gains excluded).");
        }
        if (task.minimumCash>0 && s.cash.total()<task.minimumCash) return locked("Requires startup supplies/GP. Check banked coins or collect funds first.");
        return new Result(Status.READY,task.waypoints.isEmpty()?"Requirements met; open Quest Helper (start tile not verified)":"Ready (verify supplies and combat style)");
    }

    static int projectedLevel(Snapshot s, Skill skill, int xp)
    {
        return Math.max(s.level(skill), Math.min(99, Experience.getLevelForXp((int)Math.min(Experience.MAX_SKILL_XP, (long)s.xp.getOrDefault(skill,0)+xp))));
    }

    static int target(Skill skill,PvpBuildConfig c)
    {
        if(PvpSprintPolicy.active(c)&&(skill==STRENGTH||skill==RANGED))return 99;
        switch(skill) { case STRENGTH:return c.strength(); case RANGED:return c.ranged(); case MAGIC:return c.magic(); default:return 99; }
    }

    /** A task's actionable stopping point, distinct from the final account target. */
    static boolean sprintMilestoneTask(PvpTask task,PvpBuildConfig c)
    {
        return task!=null&&task.category!=PvpTask.Category.MONEY&&task.goalLevel==0
            &&PvpSprintPolicy.active(c)&&(task.trainingSkill==RANGED||task.trainingSkill==STRENGTH);
    }

    static int trainingGoal(PvpTask task,Snapshot s,PvpBuildConfig c)
    {
        if(task==null||task.trainingSkill==null||task.category==PvpTask.Category.MONEY)return 0;
        if(task.goalLevel>0)return task.goalLevel;
        if(sprintMilestoneTask(task,c))
            return s==null?0:PvpSprintPolicy.milestoneFor(s.level(task.trainingSkill));
        return target(task.trainingSkill,c);
    }

    /** Null means XP is unavailable; never substitute an assumed level-start XP value. */
    static Integer remainingTrainingXp(Snapshot s,Skill skill,int goal)
    {
        if(s==null||skill==null||goal<1||goal>99||s.level(skill)<1)return null;
        if(s.level(skill)>=goal)return 0;
        Integer current=s.xp.get(skill);
        if(current==null||current<0||current>Experience.MAX_SKILL_XP)return null;
        return Math.max(0,Experience.getXpForLevel(goal)-current);
    }

    static int combatCap(PvpBuildConfig c){return PvpSprintPolicy.active(c)?126:c.combatCap();}

    static String freezeViolation(Map<Skill,Integer> baseline, Map<Skill,Integer> actual)
    {
        for (Skill skill : PROTECTED)
        {
            Integer before=baseline.get(skill),now=actual.get(skill);
            if (before==null || now==null || before<0 || now<0) return "Protected XP baseline unavailable.";
            if (now>before) return skill.getName()+" XP increased by "+(now-before)+"; travel locked.";
            if (now<before) return "Protected XP baseline does not match this account.";
        }
        return "";
    }

    /** Exact, profile-bound acknowledgement of one already-observed accidental gain. */
    static final class XpAcknowledgement
    {
        final String profile;
        final Skill skill;
        final Map<Skill,Integer> prior, replacement;
        final int before, after;

        private XpAcknowledgement(String profile,Skill skill,Map<Skill,Integer> prior,Map<Skill,Integer> replacement)
        {
            this.profile=profile;this.skill=skill;this.prior=Map.copyOf(prior);this.replacement=Map.copyOf(replacement);
            before=prior.get(skill);after=replacement.get(skill);
        }

        boolean matches(XpAcknowledgement other)
        {
            return other!=null&&profile.equals(other.profile)&&skill==other.skill&&prior.equals(other.prior)
                &&replacement.equals(other.replacement);
        }
    }

    static XpAcknowledgement xpAcknowledgement(String profile,Map<Skill,Integer> baseline,Map<Skill,Integer> actual)
    {
        if(profile==null||profile.isBlank()||baseline==null||actual==null)return null;
        Map<Skill,Integer> prior=new EnumMap<>(Skill.class);
        Map<Skill,Integer> replacement=new EnumMap<>(Skill.class);
        Skill changed=null;
        for(Skill skill:PROTECTED) {
            Integer before=baseline.get(skill),now=actual.get(skill);
            if(before==null||now==null||before<0||now<0
                ||before>Experience.MAX_SKILL_XP||now>Experience.MAX_SKILL_XP||now<before)return null;
            if(now>before) {
                // Acknowledge one accidental Attack or Prayer gain only. Defence and
                // simultaneous protected-skill changes remain locked.
                if(changed!=null||skill==DEFENCE)return null;
                changed=skill;
            }
            prior.put(skill,before);replacement.put(skill,now);
        }
        return changed==null?null:new XpAcknowledgement(profile,changed,prior,replacement);
    }

    static Map<Skill,Integer> parseBaseline(String value)
    {
        Map<Skill,Integer> result=new EnumMap<>(Skill.class);
        if (value==null) return result;
        String[] parts=value.split(",",-1);
        if(parts.length!=3) return result;
        try { for(int i=0;i<3;i++) result.put(PROTECTED.get(i),Integer.parseInt(parts[i])); }
        catch(NumberFormatException ex) { result.clear(); }
        return result;
    }

    static String encodeBaseline(Map<Skill,Integer> xp)
    {
        return xp.get(ATTACK)+","+xp.get(DEFENCE)+","+xp.get(PRAYER);
    }

    static PvpTask recommend(Snapshot s,PvpBuildConfig c)
    {
        if(s==null || !s.guard.isEmpty()) return null;
        if(c.questGuide()){
            if(!s.supplies.known)return null;
            PvpTask guide=PvpQuestGuide.next(s,c);
            if(guide!=null)return guide;
        }
        if(PvpSprintPolicy.active(c))return PvpSprintPolicy.recommend(s,c);
        PvpTask best=null; int bestPriority=Integer.MAX_VALUE;
        for(PvpTask task:PvpCatalog.TASKS)
        {
            if(task.id.startsWith("sprint")||!task.autoEligible)continue;
            if(evaluate(task,s,c).status!=Status.READY) continue;
            int priority;
            if(task.category==PvpTask.Category.MONEY) priority=s.cash.total()<c.cashGoal()?0:5;
            else if(task.category==PvpTask.Category.QUEST) priority=1;
            else if(task.category==PvpTask.Category.REQUIREMENT) priority=2;
            else priority=3;
            if(priority<bestPriority) { best=task;bestPriority=priority; }
        }
        return best;
    }

    private static Result locked(String detail) { return new Result(Status.LOCKED,detail); }
}
