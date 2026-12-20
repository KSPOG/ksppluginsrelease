package net.runelite.client.plugins.microbot.kspvpaccountbuilder;

import java.util.List;
import net.runelite.api.Experience;
import net.runelite.api.Skill;
import net.runelite.api.coords.WorldPoint;
import static net.runelite.api.Skill.*;

/** Read-only per-task checklist assembled from the live snapshot and existing guide policies. */
final class PvpTaskDetails
{
    private PvpTaskDetails(){}

    static String describe(PvpTask task,PvpProgress.Snapshot s,PvpBuildConfig c,PvpTask.Waypoint destination,int goal)
    {
        StringBuilder text=new StringBuilder("Completion checklist\n");
        if(goal>0&&task.trainingSkill!=null) {
            Skill skill=task.trainingSkill;
            boolean reached=s!=null&&s.level(skill)>=goal;
            text.append(reached?"✓ ":"• ").append("Reach real ").append(skill.getName()).append(" level ").append(goal).append(".\n");
            if(s!=null&&s.level(skill)>0) {
                Integer xp=s.xp.get(skill),remaining=PvpProgress.remainingTrainingXp(s,skill,goal);
                text.append("Current level: ").append(s.level(skill)).append("\nTarget level: ").append(goal);
                if(xp!=null&&xp>=0&&xp<=Experience.MAX_SKILL_XP)
                    text.append("\nCurrent XP: ").append(number(xp));
                text.append("\nTarget XP: ").append(number(Experience.getXpForLevel(goal)));
                text.append("\nXP remaining: ").append(remaining==null?"Unknown":number(remaining));
                if(s.level(skill)<goal) {
                    int next=s.level(skill)+1;
                    Integer toNext=PvpProgress.remainingTrainingXp(s,skill,next);
                    if(toNext!=null)text.append("\nXP to level ").append(next).append(": ").append(number(toNext));
                }
                text.append("\n");
            }
            if(skill==RANGED||skill==STRENGTH||skill==MAGIC)
                text.append("Overall build target: ").append(skill.getName()).append(" ").append(PvpProgress.target(skill,c)).append("\n");
            if(PvpProgress.sprintMilestoneTask(task,c)&&s!=null&&!c.questGuide())
                text.append(nextSprintMilestone(s,skill,goal)).append("\n");
            text.append("The guide advances after the observed target, or rechecks funding/safety if interrupted.\n");
        } else if(task.quest!=null) {
            text.append(s!=null&&s.completed.contains(task.quest)?"✓ Quest marked complete.\n":"• Finish the quest; the client must mark it complete.\n");
            text.append("Arrival, dialogue or an XP reward alone does not complete the task.\n");
        } else if(task.category==PvpTask.Category.MONEY) {
            text.append(fundingCompletion(task,s,c)).append("\n");
            if(task.trainingSkill!=null)
                text.append("Do not exceed ").append(task.trainingSkill.getName()).append(" build target ").append(PvpProgress.target(task.trainingSkill,c)).append(".\n");
        } else {
            text.append("Complete the instructions; the guide rechecks observed account progress.\n");
        }
        text.append("• Keep Attack, Defence and Prayer XP unchanged.\n");

        text.append("\nRequirements\n").append(task.members?"• Members world and Members mode\n":"• F2P or Members\n");
        if(task.minimumQuestPoints>0)text.append("• Quest points: ").append(s==null||s.questPoints<0?"unknown":s.questPoints).append(" / ").append(task.minimumQuestPoints).append("\n");
        if(task.minimumCash>0)text.append("• Startup funds: ").append(PvpShoppingPlan.gp(task.minimumCash)).append("\n");
        if(!task.manualChecks.isEmpty())text.append("• Manual check: ").append(task.manualChecks).append("\n");
        task.levels.forEach((skill,lvl)->text.append(s==null?"• ":s.level(skill)>=lvl?"✓ ":"✗ ").append(skill.getName()).append(" ")
            .append(s==null?"":s.level(skill)+" / ").append(lvl).append("\n"));
        task.prerequisites.forEach(q->text.append(s==null||!s.known.contains(q)?"? ":s.completed.contains(q)?"✓ ":"✗ ")
            .append(q.getName()).append(s==null?"":s.completed.contains(q)?" (done)":s.known.contains(q)?" (required)":" (state unknown)").append("\n"));
        String items=PvpQuestItems.checklist(task);
        if(!items.isEmpty())text.append("\nQuest materials\n").append(items).append("\n");
        appendQuestStock(text,task,s);

        text.append("\nReward / XP\n").append(task.reward).append("\n");
        if(!task.fixedXp.isEmpty()) {
            text.append("Known fixed XP rewards:\n");
            task.fixedXp.forEach((skill,xp)->{
                if(xp>0) {
                    text.append("• ").append(number(xp)).append(" ").append(skill.getName()).append(" XP");
                    if(s!=null&&s.level(skill)>0&&s.xp.containsKey(skill)&&(task.quest==null||!s.completed.contains(task.quest)))
                        text.append(" (level ").append(s.level(skill)).append(" → ").append(PvpProgress.projectedLevel(s,skill,xp)).append(")");
                    text.append("\n");
                }
            });
        }
        text.append("\nWhat to do\n").append(task.instructions).append("\n");
        if(task.earnsCombatXp||task.trainingSkill==RANGED||task.trainingSkill==STRENGTH||task.trainingSkill==MAGIC)
            appendCombat(text,task,s,c);
        if(task.category==PvpTask.Category.MONEY||task.earnsCombatXp||task.trainingSkill!=null||!PvpQuestItems.exact(task).isEmpty())
            appendFunds(text,task,s,c);

        text.append("\nDestination\n");
        if(destination==null)text.append("No verified starting tile. Use Quest Helper or the linked guide.\n");
        else {
            text.append(destination.label).append("\n").append(coordinates(destination.point)).append("\n");
            if(s!=null&&s.location!=null)text.append(destination.reached(s.location)?"Within arrival radius.\n":"Not at selected waypoint yet.\n");
            text.append("Show path for a visual route; move manually. Arrival radius: ").append(destination.radius).append(" tiles.\n");
        }
        if(task.waypoints.size()>1) {
            text.append("Other listed waypoints:\n");
            for(PvpTask.Waypoint wp:task.waypoints)if(wp!=destination)text.append("• ").append(wp.label).append(" — ").append(coordinates(wp.point)).append("\n");
        }
        text.append("\nSuggested companion\n").append(task.companion).append("\nManual configuration only; never auto-starts other plugins.");
        return text.toString();
    }

    private static String nextSprintMilestone(PvpProgress.Snapshot s,Skill skill,int goal)
    {
        int ranged=skill==RANGED?Math.max(s.level(RANGED),goal):s.level(RANGED);
        int strength=skill==STRENGTH?Math.max(s.level(STRENGTH),goal):s.level(STRENGTH);
        if(ranged>=99&&strength>=99)return "After this: both sprint skill targets reached.";
        int batch=PvpSprintPolicy.milestoneFor(Math.min(ranged,strength));
        Skill next=ranged<batch?RANGED:STRENGTH;
        return "Next planned batch (if supplied): "+next.getName()+" to "+batch+".";
    }

    private static String fundingCompletion(PvpTask task,PvpProgress.Snapshot s,PvpBuildConfig c)
    {
        switch(task.id) {
            case "sprintbank":return "• Open the bank, synchronize stock and withdraw the missing supplies shown below. Close the bank when finished.";
            case "sprintstock":return "• Sell only surplus stock if needed. Buy or withdraw required supplies; close GE/bank so the guide can re-evaluate.";
            case "sprintfund":return "• Gather or sell enough to fund the missing supplies. The target depends on known stock, prices and the next task, not a fixed GP grind.";
            default:
                return "• Reach the configured GP goal: "+PvpShoppingPlan.gp(c.cashGoal())+
                    (s==null?"":s.cash.bankKnown?" (remaining "+PvpShoppingPlan.gp(Math.max(0,c.cashGoal()-s.cash.total()))+")":" (bank unknown; synchronize first)")+".";
        }
    }

    private static void appendQuestStock(StringBuilder text,PvpTask task,PvpProgress.Snapshot s)
    {
        List<PvpQuestItems.Need> needs=PvpQuestItems.exact(task);
        if(needs.isEmpty()||s==null||!s.supplies.known)return;
        text.append("\nKnown item checks (verify alternatives)\n");
        for(PvpQuestItems.Need item:needs) {
            int carried=s.supplies.quantity(item.id),banked=s.cash.bankKnown?s.supplies.banked(item.id):0;
            int missing=Math.max(0,item.quantity-carried-Math.min(item.quantity,banked));
            text.append(carried>=item.quantity?"✓ ":"• ").append(item.name).append(": ").append(carried).append(" / ").append(item.quantity)
                .append(" carried\n  Bank: ").append(s.cash.bankKnown?number(banked):"unknown");
            if(carried<item.quantity) {
                if(banked>0&&s.cash.bankKnown)text.append(" · Withdraw ").append(Math.min(item.quantity-carried,banked));
                if(missing>0)text.append(s.cash.bankKnown?" · Missing "+missing:" · Check bank");
            }
            text.append("\n");
        }
    }

    private static void appendCombat(StringBuilder text,PvpTask task,PvpProgress.Snapshot s,PvpBuildConfig c)
    {
        text.append("\nCombat preparation\n");
        Skill skill=task.trainingSkill;
        String gear=PvpGear.forSkill(s,c,skill);
        if(!gear.isEmpty())text.append(gear).append("\n");
        text.append("Disable auto-retaliate; verify the style after each weapon change. Never bury bones or use Longrange, controlled, accurate melee, defensive, or defensive autocast.\n");
        if(s==null||!s.supplies.known){text.append("Waiting for live supplies.\n");return;}
        boolean members=s.memberWorld&&c.membership()==PvpBuildConfig.Membership.MEMBERS;
        text.append("Recognized carried food: ").append(number(s.supplies.foodCount())).append("\n");
        if(s.cash.bankKnown)text.append("Bank + carried food: ").append(number(s.supplies.withBank().foodCount())).append("\n");
        if(skill==RANGED) {
            text.append("Compatible carried ammo: ").append(number(s.supplies.rangedShots(s.level(RANGED),members))).append("\n");
            if(s.cash.bankKnown)text.append("Bank + carried compatible ammo: ").append(number(s.supplies.withBank().rangedShots(s.level(RANGED),members))).append("\n");
            text.append("Counts are recognized usable stock, not an XP or kill forecast; equip a compatible weapon/ammunition.\n");
        }
        if(!s.guard.isEmpty())text.append("Protected XP lock: ").append(s.guard).append("\n");
        if(!PvpSprintPolicy.active(c))text.append("Configured combat ceiling: ").append(s.combat).append(" / ").append(c.combatCap()).append("\n");
    }

    private static void appendFunds(StringBuilder text,PvpTask task,PvpProgress.Snapshot s,PvpBuildConfig c)
    {
        if(s==null)return;
        text.append("\nBudget & supplies\nInventory: ").append(PvpShoppingPlan.gp(s.cash.carried))
            .append("\nBank: ").append(s.cash.bankKnown?PvpShoppingPlan.gp(s.cash.banked)+(s.cash.bankLive?" (live)":" (last sync)"):"Unknown — open bank")
            .append("\n").append(s.cash.bankKnown?"Total coins: ":"Known coins: ").append(PvpShoppingPlan.gp(s.cash.total())).append("\n");
        boolean sprintFunding=task.id.equals("sprintfund")||task.id.equals("sprintstock")||task.id.equals("sprintbank");
        boolean shop=sprintFunding||!PvpQuestItems.exact(task).isEmpty()||task.category==PvpTask.Category.COMBAT;
        PvpTask context=task;
        if(sprintFunding&&c.questGuide()) {
            PvpTask quest=PvpQuestGuide.plannedQuest(s,c);
            if(quest!=null)context=quest;
        }
        if(shop) {
            PvpShoppingPlan plan=PvpShoppingPlan.recommend(s,c,context);
            if(!PvpQuestItems.exact(context).isEmpty()) {
                long materials=PvpQuestItems.missingPricedCost(context,s.supplies);
                text.append("Known priced material gap: ").append(PvpShoppingPlan.gp(materials))
                    .append(s.cash.bankKnown?"":" (bank unknown)").append("\n");
                if(s.cash.bankKnown)text.append("Extra spendable funds needed: ").append(PvpShoppingPlan.gp(Math.max(0,materials-(plan.total-plan.reserve)))).append("\n");
                text.append("Unpriced, alternative and quest-acquired items are not included in this estimate.\n");
            }
            text.append("Shopping focus: ").append(plan.focus).append("\nTravel reserve: ").append(PvpShoppingPlan.gp(plan.reserve))
                .append("\nEstimated buy total: ").append(PvpShoppingPlan.gp(plan.cost)).append("\n");
            if(plan.cost>s.cash.carried)text.append("Withdraw coins: ").append(PvpShoppingPlan.gp(plan.cost-s.cash.carried)).append("\n");
            for(PvpShoppingPlan.Line line:plan.lines)text.append("• ").append(line.display()).append("\n");
            for(String note:plan.notes)text.append("• ").append(note).append("\n");
            text.append("Prices are estimates; verify GE access and actual offers.\n");
        }
        if(task.category==PvpTask.Category.MONEY||task.id.equals("sprintstarter")) {
            PvpSalePlan sales=s.supplies.sales;
            if(sales.known) {
                text.append("Potential sale value: ").append(PvpShoppingPlan.gp(sales.estimatedGross)).append(" (gross estimate, not coins).\n");
                for(PvpSalePlan.Sale sale:sales.candidates.subList(0,Math.min(5,sales.candidates.size())))
                    text.append("• Review ").append(sale.name).append(": ").append(number(sale.carried)).append(" carried, ")
                        .append(s.cash.bankKnown?number(sale.banked):"unknown").append(" banked; est. ").append(PvpShoppingPlan.gp(sale.value())).append(" gross.\n");
            } else text.append("Sale candidates: waiting for item data.\n");
            text.append("Review the full sale list in Shop; keep quest items and training supplies.\n");
        }
    }

    private static String coordinates(WorldPoint p){return p.getX()+", "+p.getY()+", plane "+p.getPlane();}
    private static String number(long value){return String.format("%,d",value);}
}
