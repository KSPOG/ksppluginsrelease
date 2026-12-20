package net.runelite.client.plugins.microbot.kspvpaccountbuilder;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.awt.Dimension;
import java.awt.Point;
import javax.swing.*;
import javax.swing.text.DefaultCaret;
import java.util.function.BooleanSupplier;
import net.runelite.api.Experience;
import net.runelite.api.Client;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.ItemComposition;
import net.runelite.api.InventoryID;
import net.runelite.api.EnumComposition;
import net.runelite.api.StructComposition;
import net.runelite.api.Varbits;
import net.runelite.api.VarPlayer;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.widgets.Widget;
import net.runelite.api.gameval.InterfaceID;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import net.runelite.api.Quest;
import net.runelite.api.Skill;
import net.runelite.api.coords.WorldPoint;
import static net.runelite.api.Skill.*;
import static net.runelite.api.ItemID.*;
import static net.runelite.client.plugins.microbot.kspvpaccountbuilder.PvpProgress.Status.*;

public final class PvpBuilderRegression
{
    private static int assertions;
    private static final PvpBuildConfig F2P=new PvpBuildConfig(){};
    private static final PvpBuildConfig MEMBERS=new PvpBuildConfig(){
        @Override public Membership membership(){return Membership.MEMBERS;}
    };
    public static void main(String[] args) throws Exception
    {
        Set<String> ids=new HashSet<>();
        for(PvpTask t:PvpCatalog.TASKS) {
            check(ids.add(t.id),"unique task id");
            for(Skill protectedSkill:PvpProgress.PROTECTED){
                check(t.fixedXp.getOrDefault(protectedSkill,0)==0,"safe fixed rewards");
                check(t.trainingSkill!=protectedSkill,"safe training skill");
                check(!t.levels.containsKey(protectedSkill),"no protected prerequisites");
            }
        }
        check(PvpProgress.evaluate(task("impcatcher"),state(false,1,1,1,1,1,100,Set.of(),""),F2P).status==READY,"imp available");
        check(PvpProgress.evaluate(task("dwarf"),state(true,1,1,1,1,1,100,Set.of(),""),F2P).status==LOCKED,"mode gate");
        check(PvpProgress.evaluate(task("dwarf"),state(false,1,1,1,1,1,100,Set.of(),""),MEMBERS).status==LOCKED,"world gate");
        check(PvpProgress.evaluate(task("dwarf"),state(true,1,1,1,1,1,100,Set.of(),""),MEMBERS).status==READY,"members ready");
        check(PvpProgress.evaluate(task("knights"),state(false,1,1,1,1,1,0,Set.of(),""),F2P).status==LOCKED,"mining level gate");
        check(PvpProgress.evaluate(task("knights"),state(false,1,1,1,10,1,0,Set.of(),""),F2P).status==READY,"mining level ready");
        check(PvpProgress.evaluate(task("client"),state(true,1,1,1,1,1,0,Set.of(),""),MEMBERS).status==LOCKED,"quest prereq gate");
        check(PvpProgress.evaluate(task("client"),state(true,1,1,1,1,1,0,Set.of(Quest.X_MARKS_THE_SPOT),""),MEMBERS).status==READY,"quest prereq complete");
        check(PvpProgress.evaluate(task("xmarks"),state(false,1,1,1,1,1,0,Set.of(Quest.X_MARKS_THE_SPOT),""),F2P).status==COMPLETE,"quest completed");
        check(PvpProgress.evaluate(task("horror"),state(true,20,20,20,1,34,0,Set.of(Quest.ALFRED_GRIMHANDS_BARCRAWL),""),MEMBERS).status==LOCKED,"agility req");
        check(PvpProgress.evaluate(task("horror"),state(true,20,20,20,1,35,0,Set.of(Quest.ALFRED_GRIMHANDS_BARCRAWL),""),MEMBERS).status==READY,"horror prereqs ready");
        check(PvpProgress.evaluate(task("magic"),state(false,40,1,1,1,1,0,Set.of(),""),F2P).status==COMPLETE,"target reached");
        PvpBuildConfig lowTarget=new PvpBuildConfig(){@Override public int magic(){return 2;}};
        check(PvpProgress.evaluate(task("impcatcher"),state(false,1,1,1,1,1,0,Set.of(),""),lowTarget).status==LOCKED,"quest target overshoot");
        check(PvpProgress.evaluate(task("alch"),state(false,55,1,1,1,1,500,Set.of(),""),F2P).status==LOCKED,"alch cannot overtrain magic");
        check(PvpProgress.evaluate(task("flip"),state(false,1,1,1,1,1,0,Set.of(),""),F2P).status==LOCKED,"no capital");
        check(PvpProgress.recommend(state(false,1,1,1,1,1,0,Set.of(),""),F2P).id.equals("loot"),"zero capital method first");
        check(PvpProgress.evaluate(task("loot"),state(false,1,1,1,1,1,100,Set.of(),"Prayer XP increased"),F2P).status==LOCKED,"freeze blocks travel");
        check(PvpProgress.freezeViolation(PvpProgress.parseBaseline("0,0,0"),Map.of(ATTACK,0,DEFENCE,0,PRAYER,0)).isEmpty(),"baseline stable");
        check(PvpProgress.freezeViolation(PvpProgress.parseBaseline("0,0,0"),Map.of(ATTACK,1,DEFENCE,0,PRAYER,0)).contains("Attack"),"one XP detected");
        check(!PvpProgress.freezeViolation(PvpProgress.parseBaseline("broken"),Map.of(ATTACK,0,DEFENCE,0,PRAYER,0)).isEmpty(),"malformed baseline fails closed");
        check(PvpProgress.freezeViolation(PvpProgress.parseBaseline("0,0,0"),Map.of(ATTACK,0,DEFENCE,0,PRAYER,0,HITPOINTS,2000)).isEmpty(),"HP allowed");
        check(task("impcatcher").waypoints.get(0).reached(new WorldPoint(3103,3163,2)),"arrival on correct plane");
        check(!task("impcatcher").waypoints.get(0).reached(new WorldPoint(3103,3163,0)),"wrong plane not arrival");
        testSprint();
        testBankBudget();
        testQuestGuideShopping();
        testAutoProgress();
        testXpAcknowledgement();
        testXpLamps();
        testPreventiveGuard();
        testLiveBankAndWithdrawals();
        testLampDialogFlow();
        testTravel();
        testScrollPreservation();
        testRouteRecovery();
        System.out.println("PASS: "+assertions+" assertions");
    }

    private static void testSprint()
    {
        PvpSprintSupplies empty=new PvpSprintSupplies(Map.of(),Map.of(IRON_DART,5L,STEEL_DART,15L),true);
        PvpSprintSupplies armed=new PvpSprintSupplies(Map.of(IRON_DART,800,COOKED_CHICKEN,4),Map.of(IRON_DART,5L),true);
        PvpProgress.Snapshot fresh=withSupplies(state(true,1,1,1,1,1,0,Set.of(),""),empty);
        check(PvpProgress.recommend(fresh,MEMBERS).id.equals("sprintstarter"),"fresh account trains strength and earns supplies");
        check(PvpProgress.recommend(withSupplies(state(true,1,1,1,1,1,3000,Set.of(),""),empty),MEMBERS).id.equals("sprintstock"),"funded account restocks");
        check(PvpProgress.recommend(withSupplies(fresh,armed),MEMBERS).id.equals("childrensun"),"stocked account prioritizes access quest");
        Set<Quest> unlocked=Set.of(Quest.CHILDREN_OF_THE_SUN);
        check(PvpProgress.recommend(withSupplies(state(true,1,1,1,1,1,0,unlocked,""),armed),MEMBERS).id.equals("gemrange"),"unlocked ranged training without GP grind");
        check(PvpProgress.recommend(withSupplies(state(true,1,1,10,1,1,0,unlocked,""),armed),MEMBERS).id.equals("gemstrength"),"balanced strength milestone");
        check(PvpProgress.recommend(withSupplies(state(true,1,10,10,1,1,0,unlocked,""),armed),MEMBERS).id.equals("gemrange"),"next ranged batch");
        check(PvpProgress.target(STRENGTH,MEMBERS)==99&&PvpProgress.target(RANGED,MEMBERS)==99,"sprint overrides normal target");
        check(PvpProgress.combatCap(MEMBERS)==126&&PvpProgress.combatCap(F2P)==40,"no configured sprint cap; F2P unchanged");
        check(PvpProgress.evaluate(task("gemstrength"),withSupplies(state(true,1,70,70,1,1,0,unlocked,""),armed),MEMBERS).status==READY,"high-skill sprint continues");
        check(PvpProgress.recommend(withSupplies(state(true,1,1,1,1,1,0,unlocked,"Prayer XP increased"),armed),MEMBERS)==null,"sprint protected XP gate");
        check(PvpProgress.recommend(state(true,1,1,1,1,1,0,unlocked,""),MEMBERS)==null,"unknown supplies wait");
        check(empty.ammunition(1,0)==null,"zero-capital supply offer");
        PvpSprintSupplies.Offer offer=empty.ammunition(5,2000);
        check(offer!=null&&offer.cost()<=1600&&offer.name.equals("Iron darts"),"affordable bulk and reserve");
        check(armed.rangedShots(1)==800&&armed.hasFood(),"recognize carried supplies");
        check(PvpSprintSupplies.UNKNOWN.ammunition(20,100000)==null,"unknown prices not invented");
        check(PvpCrabTrainer.safeStyle(STRENGTH,"AGGRESSIVE"),"strength-only style");
        check(PvpCrabTrainer.safeStyle(RANGED,"RANGING"),"ranged-only style");
        for(String style:java.util.List.of("ACCURATE","CONTROLLED","DEFENSIVE","LONGRANGE","CASTING","OTHER"))
            check(!PvpCrabTrainer.safeStyle(STRENGTH,style)&&!PvpCrabTrainer.safeStyle(RANGED,style),"reject unsafe style "+style);
        check(!PvpCrabTrainer.safeStyle(RANGED,null),"unknown style rejected");
        check(PvpCrabTrainer.actionIndex(new String[]{null,"Attack","Examine"},"Attack",5)==1,"exact action resolved");
        check(PvpCrabTrainer.actionIndex(new String[]{"Attack other"},"Attack",5)==-1,"reject inexact actions");
    }

    private static PvpProgress.Snapshot withSupplies(PvpProgress.Snapshot s,PvpSprintSupplies supplies)
    {
        return new PvpProgress.Snapshot(s.levels,s.xp,s.completed,s.known,s.memberWorld,s.cash,s.combat,s.guard,s.location,supplies);
    }

    private static void testBankBudget()
    {
        PvpCashBalance split=new PvpCashBalance(150,1850,true);
        check(split.total()==2000&&split.carried==150&&split.banked==1850,"inventory plus bank coins");
        check(new PvpCashBalance(1150,850,true).total()==split.total(),"withdrawal preserves total; no double counting");
        check(new PvpCashBalance(0,2000,true).total()==split.total(),"deposit preserves total");
        check(new PvpCashBalance(150,1850,false).total()==150,"unknown bank excluded from known funds");
        check(new PvpCashBalance(0,0,true).bankKnown,"verified empty bank is known");
        check(new PvpCashBalance(Integer.MAX_VALUE,Integer.MAX_VALUE,true).total()==4294967294L,"large combined balance does not overflow int");
        check(new PvpCashBalance(Long.MAX_VALUE,100,true).total()==Long.MAX_VALUE,"saturating balance");
        PvpSprintSupplies empty=new PvpSprintSupplies(Map.of(),Map.of(IRON_DART,5L),true);
        PvpProgress.Snapshot fresh=withSupplies(state(true,1,1,1,1,1,0,Set.of(),""),empty);
        PvpProgress.Snapshot bankFunded=withCash(fresh,new PvpCashBalance(0,3000,true));
        check(PvpProgress.recommend(bankFunded,MEMBERS).id.equals("sprintstock"),"bank-funded account restocks instead of grinding");
        check(empty.ammunition(1,bankFunded.cash.total())!=null,"banked GP contributes to affordable ammo");
        check(PvpProgress.recommend(withCash(fresh,new PvpCashBalance(0,0,false)),MEMBERS).id.equals("sprintbank"),"unknown bank checked first");
        check(PvpProgress.recommend(withCash(fresh,new PvpCashBalance(0,0,true)),MEMBERS).id.equals("sprintstarter"),"known empty bank can fund from scratch");
        PvpProgress.Snapshot f2p=withCash(state(false,1,1,1,1,1,0,Set.of(),""),new PvpCashBalance(0,20000,true));
        check(PvpProgress.evaluate(task("flip"),f2p,F2P).status==READY,"normal task capital check uses banked GP");
        check(!PvpProgress.recommend(f2p,F2P).id.equals("loot"),"standard cash goal uses total GP");
    }

    private static PvpProgress.Snapshot withCash(PvpProgress.Snapshot s,PvpCashBalance cash)
    {
        return new PvpProgress.Snapshot(s.levels,s.xp,s.completed,s.known,s.memberWorld,cash,s.combat,s.guard,s.location,s.supplies);
    }

    private static void testQuestGuideShopping()
    {
        PvpBuildConfig cook=new PvpBuildConfig(){
            @Override public boolean questGuide(){return true;}
            @Override public String guideQuest(){return "cook";}
        };
        Map<Integer,Long> prices=Map.of(1927,100L,1944,50L,1933,50L);
        PvpProgress.Snapshot fresh=withSupplies(state(false,1,1,1,1,1,0,Set.of(),""),new PvpSprintSupplies(Map.of(),prices,true));
        check(PvpQuestGuide.next(fresh,cook).id.equals("sprintfund"),"quest lacking money routes to funding");
        PvpProgress.Snapshot funded=withCash(fresh,new PvpCashBalance(0,1000,true));
        check(PvpQuestGuide.next(funded,cook).id.equals("sprintstock"),"quest funded by bank routes to shopping");
        PvpShoppingPlan shopping=PvpShoppingPlan.recommend(funded,cook,task("cook"));
        check(shopping.cost==200&&shopping.reserve==200&&shopping.lines.size()==3,"exact quest quantities and prices");
        PvpProgress.Snapshot banked=withSupplies(funded,new PvpSprintSupplies(Map.of(),prices,true,Map.of(1927,1,1944,1,1933,1)));
        check(PvpQuestGuide.next(banked,cook).id.equals("sprintbank"),"owned banked quest items are withdrawn before buying");
        PvpShoppingPlan bankPlan=PvpShoppingPlan.recommend(banked,cook,task("cook"));
        check(bankPlan.cost==0&&bankPlan.lines.size()==3&&bankPlan.lines.stream().noneMatch(l->l.buy),"no duplicate purchases");
        PvpProgress.Snapshot carried=withSupplies(funded,new PvpSprintSupplies(Map.of(1927,1,1944,1,1933,1),prices,true));
        check(PvpQuestGuide.next(carried,cook).id.equals("cook"),"owned materials unlock quest route");
        PvpProgress.Snapshot done=withSupplies(state(false,1,1,1,1,1,0,Set.of(Quest.COOKS_ASSISTANT),""),carried.supplies);
        check(PvpQuestGuide.next(done,cook)==null||!PvpQuestGuide.next(done,cook).id.equals("cook"),"completed quest advances");
        PvpBuildConfig horror=new PvpBuildConfig(){
            @Override public Membership membership(){return Membership.MEMBERS;}
            @Override public boolean questGuide(){return true;}
            @Override public String guideQuest(){return "horror";}
        };
        PvpProgress.Snapshot h=withSupplies(state(true,1,1,1,1,1,10000,Set.of(),""),new PvpSprintSupplies(Map.of(),Map.of(),true));
        check(PvpQuestGuide.next(h,horror).id.equals("barcrawl"),"quest prerequisite first");
        h=withSupplies(state(true,1,1,1,1,1,10000,Set.of(Quest.ALFRED_GRIMHANDS_BARCRAWL),""),h.supplies);
        PvpTask skill=PvpQuestGuide.next(h,horror);
        check(skill.trainingSkill==AGILITY&&skill.goalLevel==35,"missing skill requirement generated");
        h=withSupplies(state(true,1,1,1,1,35,10000,Set.of(Quest.ALFRED_GRIMHANDS_BARCRAWL),""),h.supplies);
        check(PvpQuestGuide.next(h,horror).id.equals("horror"),"verified skill milestone advances to quest");
        check(!PvpSalePlan.eligible(COINS,true,new String[0],Set.of()),"coins not listed as saleable stock");
        check(!PvpSalePlan.eligible(IRON_DART,true,new String[]{"Wield"},Set.of()),"training equipment protected");
        check(PvpSalePlan.eligible(COWHIDE,true,new String[0],Set.of()),"raw drops sale candidate");
        PvpSalePlan sales=new PvpSalePlan(List.of(new PvpSalePlan.Sale(COWHIDE,"Cowhide",2,3,100)),true);
        check(sales.estimatedGross==500,"carried and banked sales estimated together");
        PvpProgress.Snapshot saleFunded=withSupplies(fresh,new PvpSprintSupplies(Map.of(),prices,true,Map.of(),sales));
        check(PvpQuestGuide.next(saleFunded,cook).id.equals("sprintstock")&&saleFunded.cash.total()==0,"sale candidate routes to stock without crediting unrealized cash");
        PvpShoppingPlan f2p=PvpShoppingPlan.recommend(withSupplies(state(false,1,40,1,1,1,10000,Set.of(),""),new PvpSprintSupplies(Map.of(),Map.of(IRON_DART,1L,SHORTBOW,5L,IRON_ARROW,5L),true)),F2P,null);
        check(f2p.lines.stream().noneMatch(l->l.id==IRON_DART),"F2P excludes members darts");
        check(f2p.cost<=f2p.total-f2p.reserve,"purchases respect reserve");
    }

    private static void testAutoProgress()
    {
        PvpSprintSupplies empty=new PvpSprintSupplies(Map.of(),Map.of(IRON_DART,5L),true);
        PvpSprintSupplies starterLoot=new PvpSprintSupplies(Map.of(FEATHER,20),Map.of(IRON_DART,5L),true);
        PvpSprintSupplies stocked=new PvpSprintSupplies(Map.of(IRON_DART,800,COOKED_CHICKEN,4),Map.of(IRON_DART,5L),true);
        PvpProgress.Snapshot fresh=withSupplies(state(true,1,1,1,1,1,0,Set.of(),""),empty);
        PvpAutoProgress auto=new PvpAutoProgress();
        FakeAutoActions a=new FakeAutoActions();
        auto.tick(fresh,MEMBERS,"Disable auto-retaliate",false,a);
        check(auto.task().id.equals("sprintstarter")&&a.routes==0,"select first task even while travel blocked");
        auto.tick(fresh,MEMBERS,"",false,a);
        check(a.routes==1&&a.travelling,"start initial route automatically");
        auto.tick(fresh,MEMBERS,"",false,a);
        check(a.routes==1,"do not duplicate active route");
        PvpProgress.Snapshot atChicken=at(fresh,task("sprintstarter").waypoints.get(0).point);
        a.travelling=false;
        auto.tick(atChicken,MEMBERS,"",false,a);
        check(auto.task().id.equals("sprintstarter")&&a.routes==1,"arrival not completion");
        auto.tick(at(withSupplies(fresh,starterLoot),atChicken.location),MEMBERS,"",false,a);
        check(auto.task().id.equals("sprintstarter"),"starter remains until level ten despite loot");
        PvpProgress.Snapshot readyStock=at(withSupplies(state(true,1,10,1,1,1,0,Set.of(),""),starterLoot),atChicken.location);
        auto.tick(readyStock,MEMBERS,"",false,a);
        check(auto.task().id.equals("sprintstock")&&a.routes==2,"starter completion automatically selects restock");
        a.travelling=false;
        PvpProgress.Snapshot atGe=at(readyStock,task("sprintstock").waypoints.get(0).point);
        auto.tick(atGe,MEMBERS,"",false,a);
        PvpProgress.Snapshot supplies=withSupplies(atGe,stocked);
        auto.tick(supplies,MEMBERS,"",true,a);
        check(auto.task().id.equals("sprintstock")&&a.routes==2,"do not interrupt open GE interface");
        auto.tick(supplies,MEMBERS,"",false,a);
        check(auto.task().id.equals("childrensun")&&a.routes==3,"restock completion advances to access quest");
        a.travelling=false;
        auto.tick(at(supplies,task("childrensun").waypoints.get(0).point),MEMBERS,"",false,a);
        auto.tick(at(supplies,new WorldPoint(3230,3430,0)),MEMBERS,"",false,a);
        check(a.routes==3&&auto.task().id.equals("childrensun"),"arrived quest never routes back to start");
        Set<Quest> done=Set.of(Quest.CHILDREN_OF_THE_SUN);
        PvpProgress.Snapshot questDone=withSupplies(state(true,1,10,1,1,1,0,done,""),stocked);
        auto.tick(questDone,MEMBERS,"",false,a);
        check(auto.task().id.equals("gemrange")&&a.routes==4,"completed quest automatically routes to crab");
        a.travelling=false;
        a.nearby=true;
        a.trainingBlock="Select Rapid";
        PvpProgress.Snapshot crab=at(questDone,task("gemrange").waypoints.get(0).point);
        auto.tick(crab,MEMBERS,"",false,a);
        check(a.starts==0&&auto.status().contains("Rapid"),"wait for verified style");
        a.trainingBlock="";
        auto.tick(crab,MEMBERS,"",false,a);
        check(a.starts==1&&a.training,"auto-start eligible crab trainer");
        auto.tick(crab,MEMBERS,"",false,a);
        check(a.starts==1,"no duplicate trainer start");
        PvpProgress.Snapshot reachedRanged=at(withSupplies(state(true,1,10,10,1,1,0,done,""),stocked),crab.location);
        auto.tick(reachedRanged,MEMBERS,"",false,a);
        // Both reached 10; next balanced batch favors Ranged to 20 without another journey.
        check(auto.task().id.equals("gemrange")&&a.starts==2&&a.routes==4,"same skill next batch restarts without travel");
        PvpProgress.Snapshot reached20=at(withSupplies(state(true,1,10,20,1,1,0,done,""),stocked),crab.location);
        a.trainingBlock="Select Aggressive";
        auto.tick(reached20,MEMBERS,"",false,a);
        check(auto.task().id.equals("gemstrength")&&a.routes==4&&a.starts==2,"next skill selected in place; wait for gear");
        a.trainingBlock="";
        auto.tick(reached20,MEMBERS,"",false,a);
        check(a.starts==3,"automatically starts next eligible strength batch");
        a.training=false;
        auto.tick(reached20,MEMBERS,"",false,a);
        check(a.starts==3,"unexpected trainer stop does not loop");
        PvpAutoProgress failed=new PvpAutoProgress(); FakeAutoActions f=new FakeAutoActions();f.accept=false;
        failed.tick(fresh,MEMBERS,"",false,f);
        failed.tick(fresh,MEMBERS,"",false,f);
        check(f.routes==1,"failed route requires explicit retry");
        failed.reset("Retry");failed.tick(fresh,MEMBERS,"",false,f);
        check(f.routes==2,"explicit retry allowed");
        PvpAutoProgress paused=new PvpAutoProgress();FakeAutoActions p=new FakeAutoActions();
        PvpBuildConfig disabled=new PvpBuildConfig(){public Membership membership(){return Membership.MEMBERS;}public boolean autoAdvance(){return false;}};
        paused.tick(fresh,disabled,"",false,p);
        check(p.routes==0&&p.starts==0,"paused auto progression takes no actions");
        PvpProgress.Snapshot violation=withSupplies(state(true,1,1,1,1,1,0,Set.of(),"Prayer XP increased"),empty);
        paused.tick(violation,MEMBERS,"Prayer XP increased",false,p);
        check(p.routes==0,"protected XP guard prevents auto travel");

        PvpAutoProgress handoff=new PvpAutoProgress();
        FakeAutoActions h=new FakeAutoActions();
        h.routeBlock="Waiting for KSP AIO Fighter to stop";
        handoff.tick(readyStock,MEMBERS,"",false,h);
        check(h.routes==0&&handoff.status().contains("AIO Fighter"),"fighter hand-off blocks route");
        h.routeBlock="Waiting for another walker";
        handoff.tick(readyStock,MEMBERS,"",false,h);
        check(h.routes==0,"foreign route blocks request");
        h.routeBlock="";
        handoff.tick(readyStock,MEMBERS,"",false,h);
        check(h.routes==1,"route starts after hand-off");
        handoff.tick(supplies,MEMBERS,"",false,h);
        check(handoff.task().id.equals("sprintstock")&&h.routes==1&&h.travelling,"in-flight restock survives changing supply recommendation");
        check(PvpCompanionHandoff.fighterScript("net.runelite.client.plugins.microbot.kspaiofighter.KspAioFighterScript"),"identify only exact fighter");
        check(!PvpCompanionHandoff.fighterScript("net.runelite.client.plugins.microbot.other.KspAioFighterScript"),"do not confuse other scripts");
    }

    private static PvpProgress.Snapshot at(PvpProgress.Snapshot s,WorldPoint point)
    {
        return new PvpProgress.Snapshot(s.levels,s.xp,s.completed,s.known,s.memberWorld,s.cash,s.combat,s.guard,point,s.supplies);
    }

    private static final class FakeAutoActions implements PvpAutoProgress.Actions {
        boolean travelling,training,nearby,accept=true;
        int routes,starts;
        String trainingBlock="",routeBlock="";
        public String routeBlock(){return routeBlock;}
        public boolean travelling(){return travelling;}
        public boolean training(){return training;}
        public boolean request(PvpTask t,PvpTask.Waypoint wp){routes++;travelling=accept;return accept;}
        public void cancelTravel(String reason){travelling=false;}
        public void stopTraining(String reason){training=false;}
        public boolean crabNearby(){return nearby;}
        public String trainingBlock(PvpTask t){return trainingBlock;}
        public void startTraining(PvpTask t){starts++;training=true;}
    }

    private static void testXpAcknowledgement()
    {
        Map<Skill,Integer> prior=Map.of(ATTACK,0,DEFENCE,0,PRAYER,0);
        Map<Skill,Integer> buried=Map.of(ATTACK,0,DEFENCE,0,PRAYER,4);
        PvpProgress.XpAcknowledgement confirmed=PvpProgress.xpAcknowledgement("account-a",prior,buried);
        check(confirmed!=null&&confirmed.before==0&&confirmed.after==4,"present exact accidental Prayer XP");
        check(confirmed.replacement.equals(buried)&&confirmed.prior.equals(prior),"only prayer baseline changes");
        check(PvpProgress.freezeViolation(confirmed.replacement,buried).isEmpty(),"accepted prayer gain unlocks progression");
        check(PvpProgress.freezeViolation(confirmed.replacement,Map.of(ATTACK,0,DEFENCE,0,PRAYER,5)).contains("Prayer"),"further prayer XP locks again");
        check(PvpProgress.freezeViolation(confirmed.replacement,Map.of(ATTACK,1,DEFENCE,0,PRAYER,4)).contains("Attack"),"attack remains protected");
        check(PvpProgress.freezeViolation(confirmed.replacement,Map.of(ATTACK,0,DEFENCE,1,PRAYER,4)).contains("Defence"),"defence remains protected");
        check(confirmed.matches(PvpProgress.xpAcknowledgement("account-a",prior,buried)),"exact confirmation revalidates");
        check(!confirmed.matches(PvpProgress.xpAcknowledgement("account-b",prior,buried)),"reject account switch");
        check(!confirmed.matches(PvpProgress.xpAcknowledgement("account-a",prior,Map.of(ATTACK,0,DEFENCE,0,PRAYER,5))),"reject extra XP after prompt");
        check(!confirmed.matches(PvpProgress.xpAcknowledgement("account-a",Map.of(ATTACK,0,DEFENCE,0,PRAYER,1),buried)),"reject baseline change while prompt open");
        check(PvpProgress.xpAcknowledgement("account-a",prior,prior)==null,"no acknowledgement when unchanged");
        check(PvpProgress.xpAcknowledgement("account-a",prior,Map.of(ATTACK,1,DEFENCE,0,PRAYER,4))==null,"cannot accept attack gain with prayer gain");
        check(PvpProgress.xpAcknowledgement("account-a",prior,Map.of(ATTACK,0,DEFENCE,1,PRAYER,4))==null,"cannot accept defence gain with prayer gain");
        check(PvpProgress.xpAcknowledgement("account-a",Map.of(ATTACK,0,DEFENCE,0,PRAYER,5),buried)==null,"reject lower XP");
        check(PvpProgress.xpAcknowledgement("account-a",Map.of(),buried)==null,"reject missing baseline");
        check(PvpProgress.xpAcknowledgement(null,prior,buried)==null,"reject absent account identity");
        check(PvpProgress.xpAcknowledgement("account-a",prior,Map.of(ATTACK,0,DEFENCE,0,PRAYER,-1))==null,"reject invalid XP");
        check(PvpProgress.encodeBaseline(confirmed.replacement).equals("0,0,4"),"persist only explicit prayer adjustment");
        Map<Skill,Integer> hit=Map.of(ATTACK,8,DEFENCE,0,PRAYER,4);
        PvpProgress.XpAcknowledgement attack=PvpProgress.xpAcknowledgement("account-a",buried,hit);
        check(attack!=null&&attack.skill==ATTACK&&attack.before==0&&attack.after==8,"present exact accidental 8 Attack XP");
        check(attack.replacement.equals(hit)&&attack.prior.equals(buried),"only Attack baseline changes");
        check(PvpProgress.freezeViolation(attack.replacement,hit).isEmpty(),"accepted Attack gain unlocks progression");
        check(Experience.getLevelForXp(8)==1,"8 total Attack XP remains level 1");
        check(PvpProgress.freezeViolation(attack.replacement,Map.of(ATTACK,9,DEFENCE,0,PRAYER,4)).contains("Attack"),"next Attack XP increase locks again");
        check(PvpProgress.freezeViolation(attack.replacement,Map.of(ATTACK,8,DEFENCE,1,PRAYER,4)).contains("Defence"),"Defence stays protected");
        check(PvpProgress.freezeViolation(attack.replacement,Map.of(ATTACK,8,DEFENCE,0,PRAYER,5)).contains("Prayer"),"Prayer stays protected");
        check(!attack.matches(PvpProgress.xpAcknowledgement("account-b",buried,hit)),"Attack acceptance rejects account switch");
        check(!attack.matches(PvpProgress.xpAcknowledgement("account-a",buried,Map.of(ATTACK,9,DEFENCE,0,PRAYER,4))),"Attack acceptance rejects extra XP");
        check(PvpProgress.xpAcknowledgement("account-a",prior,Map.of(ATTACK,0,DEFENCE,2,PRAYER,0))==null,"Defence alone cannot be acknowledged");
        check(PvpProgress.xpAcknowledgement("account-a",prior,Map.of(ATTACK,8,DEFENCE,1,PRAYER,0))==null,"Attack plus Defence cannot be acknowledged");
        check(PvpProgress.encodeBaseline(attack.replacement).equals("8,0,4"),"persist only explicit Attack adjustment");
    }

    private static void testXpLamps()
    {
        PvpProgress.Snapshot fresh=state(true,1,1,1,1,1,0,Set.of(),"");
        check(PvpLampHandler.knownItem(LAMP)&&PvpLampHandler.rewardXp(LAMP,10)==100,"genie lamp");
        check(PvpLampHandler.knownItem(BOOK_OF_KNOWLEDGE)&&PvpLampHandler.rewardXp(BOOK_OF_KNOWLEDGE,10)==150,"knowledge book");
        check(PvpLampHandler.rewardXp(ANTIQUE_LAMP_23072,1)==300,"X Marks the Spot lamp");
        check(PvpLampHandler.rewardXp(ANTIQUE_LAMP_21262,1)==500,"Client of Kourend lamp");
        check(PvpLampHandler.rewardXp(ANTIQUE_LAMP_13145,29)==0,"minimum lamp skill requirement");
        check(!PvpLampHandler.knownItem(MAGIC_LAMP_PRAYER)&&!PvpLampHandler.knownItem(BLESSED_LAMP),"unknown and fixed prayer lamps never auto-open");
        check(PvpLampHandler.priorities(fresh).get(0)==RANGED,"sprint favors next ranged batch");
        check(PvpLampHandler.priorities(state(true,1,1,10,1,1,0,Set.of(),"")).get(0)==STRENGTH,"sprint favors strength when ranged batch reached");
        check(PvpLampHandler.eligible(fresh,MEMBERS,RANGED,LAMP)&&PvpLampHandler.eligible(fresh,MEMBERS,STRENGTH,LAMP),"sprint combat lamps allowed");
        check(!PvpLampHandler.eligible(fresh,MEMBERS,MAGIC,LAMP),"magic deferred in sprint");
        check(PvpLampHandler.eligible(fresh,F2P,MAGIC,LAMP),"magic permitted in standard mode");
        check(PvpLampHandler.eligible(fresh,MEMBERS,RANGED,-1)&&!PvpLampHandler.eligible(fresh,F2P,RANGED,-1),"unknown opened lamp only in uncapped sprint");
        check(!PvpLampHandler.eligible(fresh,MEMBERS,RANGED,MAGIC_LAMP_PRAYER),"fixed prayer lamp not eligible");
        check(!PvpLampHandler.eligible(state(true,1,1,1,1,1,0,Set.of(),"Prayer XP increased"),MEMBERS,RANGED,LAMP),"protected violation blocks lamps");
        check(!PvpLampHandler.eligible(state(true,1,1,99,1,1,0,Set.of(),""),MEMBERS,RANGED,LAMP),"maxed skill skipped");
        for(Skill skill:PvpProgress.PROTECTED){
            check(!PvpLampHandler.allowedSkill(skill)&&PvpLampHandler.skillWidget(skill)==-1,"protected skill never selected");
            check(!PvpLampHandler.exactConfirm("Confirm: "+skill.getName(),skill),"protected confirmation rejected");
            check(!PvpLampHandler.eligible(fresh,MEMBERS,skill,LAMP),"protected skill ineligible");
        }
        check(PvpLampHandler.exactConfirm("<col=ffff00>Confirm: Ranged</col>",RANGED),"exact skill-specific confirm");
        check(!PvpLampHandler.exactConfirm("Confirm",RANGED),"generic confirm rejected");
        check(!PvpLampHandler.exactConfirm("Confirm: Prayer",RANGED),"mismatched confirmation rejected");
        check(!PvpLampHandler.exactConfirm("Confirm: Strength",RANGED),"other allowed but unselected skill rejected");
        check(PvpLampHandler.skillWidget(RANGED)==net.runelite.api.gameval.InterfaceID.Xpreward.RANGED,"current named ranged widget");
    }

    private static <T> T stub(Class<T> type,java.lang.reflect.InvocationHandler h){
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{type},h));
    }

    private static ItemContainer container(Item... items){
        return stub(ItemContainer.class,(obj,m,args)->{
            switch(m.getName()){
                case "getItems":return items;
                case "count":if(args!=null&&args.length==1){int id=(int)args[0];return java.util.Arrays.stream(items).filter(i->i.getId()==id).mapToInt(Item::getQuantity).sum();}return items.length;
                case "contains":return java.util.Arrays.stream(items).anyMatch(i->i.getId()==(int)args[0]);
                default:return defaultValue(m.getReturnType());
            }
        });
    }

    private static MenuEntry entry(MenuAction type,String option,String target,int widget,int item,int itemOp){
        return stub(MenuEntry.class,(obj,m,args)->{
            switch(m.getName()){
                case "getType":return type;
                case "getOption":return option;
                case "getTarget":return target;
                case "getParam1":return widget;
                case "getItemId":return item;
                case "isItemOp":return itemOp>0;
                case "getItemOp":return itemOp;
                default:return defaultValue(m.getReturnType());
            }
        });
    }

    private static void testPreventiveGuard(){
        final int[] current={0,0,1,1}; // style index, defensive cast, auto-retaliate-off, weapon type
        final boolean[] passive={false};
        final String[] styles={"Accurate","Aggressive","Ranging","Longrange","Casting","Defensive"};
        final Widget[] selected={null};
        Client c=stub(Client.class,(obj,m,args)->{
            switch(m.getName()){
                case "getVarpValue": return (int)args[0]==VarPlayer.ATTACK_STYLE?current[0]:current[2];
                case "getVarbitValue":return (int)args[0]==Varbits.EQUIPPED_WEAPON_TYPE?current[3]:current[1];
                case "getEnum":return stub(EnumComposition.class,(e,method,a)->{
                    if(method.getName().equals("getIntValue"))return current[3]==22||current[3]==30||current[3]==99?-1:123;
                    if(method.getName().equals("getIntVals"))return new int[]{1,2,3,4,5,6};
                    return defaultValue(method.getReturnType());
                });
                case "getStructComposition":int index=(int)args[0]-1;return stub(StructComposition.class,(e,method,a)->
                    method.getName().equals("getStringValue")?styles[index]:defaultValue(method.getReturnType()));
                case "getItemContainer":return args[0]==InventoryID.INVENTORY&&passive[0]?container(new Item(BONECRUSHER,1)):container();
                case "getSelectedWidget":return selected[0];
                case "getItemDefinition":int id=(int)args[0];return stub(ItemComposition.class,(e,method,a)->{
                    if(method.getName().equals("getInventoryActions"))return id==BONES?new String[]{"Bury",null,null,null,"Drop"}:new String[]{"Rub",null,null,null,"Drop"};
                    if(method.getName().equals("getName"))return id==BONES?"Bones":"Lamp";
                    return defaultValue(method.getReturnType());
                });
                default:return defaultValue(m.getReturnType());
            }
        });
        MenuEntry attack=entry(MenuAction.NPC_SECOND_OPTION,"Attack","Goblin",0,-1,0);
        MenuEntry talk=entry(MenuAction.NPC_FIRST_OPTION,"Talk-to","Cook",0,-1,0);
        MenuEntry bury=entry(MenuAction.CC_OP,"Bury","Bones",0,BONES,1);
        MenuEntry walk=entry(MenuAction.WALK,"Walk here","",0,-1,0);
        MenuOptionClicked click=new MenuOptionClicked(attack);
        check(!PvpXpGuard.blockClick(c,click).isEmpty()&&click.isConsumed(),"unsafe Attack click consumed");
        check(PvpXpGuard.filter(c,new MenuEntry[]{walk,attack,talk,bury}).length==2,"unsafe attack and bury removed, walk and talk retained");
        check(PvpXpGuard.reason(c,talk).isEmpty(),"conversation untouched");
        current[0]=1;
        click=new MenuOptionClicked(attack);check(PvpXpGuard.blockClick(c,click).isEmpty()&&!click.isConsumed(),"Aggressive Strength attack allowed");
        current[0]=2;check(PvpXpGuard.reason(c,attack).isEmpty(),"Ranging allowed");
        current[0]=3;check(!PvpXpGuard.reason(c,attack).isEmpty(),"Longrange blocked");
        current[0]=4;check(PvpXpGuard.reason(c,attack).isEmpty(),"normal staff autocast allowed");
        current[1]=1;check(!PvpXpGuard.reason(c,attack).isEmpty()&&PvpXpGuard.currentStyle(c).equals("DEFENSIVE_CASTING"),"defensive autocast blocked using actual varbit");
        current[1]=0;current[3]=22;check(PvpXpGuard.currentStyle(c).equals("CASTING"),"legacy staff fallback casting");
        current[1]=1;check(!PvpXpGuard.reason(c,attack).isEmpty(),"legacy staff defensive casting blocked");
        current[3]=99;check(!PvpXpGuard.reason(c,attack).isEmpty(),"unknown weapon style fails closed");
        current[3]=1;current[0]=1;current[1]=0;
        check(!PvpXpGuard.reason(c,entry(MenuAction.CC_OP,"Select","Chop",InterfaceID.CombatInterface._0,-1,0)).isEmpty(),"unsafe style change blocked");
        check(PvpXpGuard.reason(c,entry(MenuAction.CC_OP,"Select","Slash",InterfaceID.CombatInterface._1,-1,0)).isEmpty(),"safe style selection allowed");
        check(!PvpXpGuard.reason(c,entry(MenuAction.CC_OP,"Auto Cast","",InterfaceID.CombatInterface.AUTOCAST_DEFENSIVE,-1,0)).isEmpty(),"defensive autocast button blocked");
        check(!PvpXpGuard.reason(c,entry(MenuAction.CC_OP,"Auto Retaliate","",InterfaceID.CombatInterface.RETALIATE,-1,0)).isEmpty(),"turning auto-retaliate on blocked");
        current[2]=0;check(PvpXpGuard.reason(c,entry(MenuAction.CC_OP,"Auto Retaliate","",InterfaceID.CombatInterface.RETALIATE,-1,0)).isEmpty(),"turning auto-retaliate off allowed");current[2]=1;
        check(!PvpXpGuard.reason(c,bury).isEmpty(),"bone burial blocked");
        check(!PvpXpGuard.reason(c,entry(MenuAction.CC_OP,"Custom primary action","Bones",0,BONES,1)).isEmpty(),"renamed item action still blocked");
        check(PvpXpGuard.reason(c,entry(MenuAction.GROUND_ITEM_THIRD_OPTION,"Take","Bones",0,BONES,0)).isEmpty(),"taking bones allowed");
        check(PvpXpGuard.reason(c,entry(MenuAction.CC_OP,"Withdraw-1","Bones",InterfaceID.Bankmain.ITEMS,BONES,1)).isEmpty(),"withdrawing bones for quests allowed");
        check(!PvpXpGuard.reason(c,entry(MenuAction.CC_OP,"Scatter","Fiendish ashes",0,-1,0)).isEmpty(),"scattering ashes blocked");
        check(!PvpXpGuard.reason(c,entry(MenuAction.ITEM_USE_ON_GAME_OBJECT,"Use","Bones -> Gilded altar",0,BONES,0)).isEmpty(),"bone offering blocked");
        check(!PvpXpGuard.reason(c,entry(MenuAction.GAME_OBJECT_FIRST_OPTION,"Sacrifice","Libation bowl",0,-1,0)).isEmpty(),"libation bowl sacrifice blocked");
        check(PvpXpGuard.reason(c,entry(MenuAction.GAME_OBJECT_FIRST_OPTION,"Pray","Altar",0,-1,0)).isEmpty(),"prayer restoration permitted");
        check(!PvpXpGuard.reason(c,entry(MenuAction.CC_OP,"Cast","Sinister Offering",InterfaceID.MagicSpellbook.SINISTER_OFFERING,-1,0)).isEmpty(),"sinister offering blocked");
        check(!PvpXpGuard.reason(c,entry(MenuAction.CC_OP,"Cast","Basic Reanimation",InterfaceID.MagicSpellbook.REANIMATION_BASIC,-1,0)).isEmpty(),"reanimation spell blocked");
        check(!PvpXpGuard.reason(c,entry(MenuAction.NPC_SECOND_OPTION,"Attack","Reanimated goblin",0,-1,0)).isEmpty(),"reanimated target blocked");
        check(!PvpXpGuard.reason(c,entry(MenuAction.CC_OP,"Rub","Dusty lamp",0,DUSTY_LAMP,1)).isEmpty(),"fixed prayer lamp blocked");
        check(!PvpXpGuard.reason(c,entry(MenuAction.CC_OP,"Prayer","",InterfaceID.Xpreward.PRAYER,-1,0)).isEmpty(),"Prayer reward selection blocked");
        check(!PvpXpGuard.reason(c,entry(MenuAction.CC_OP,"Attack","",InterfaceID.Xpreward.ATTACK,-1,0)).isEmpty(),"Attack reward selection blocked");
        check(!PvpXpGuard.reason(c,entry(MenuAction.CC_OP,"Hitpoints","",InterfaceID.Xpreward.HITPOINTS,-1,0)).isEmpty(),"direct HP reward blocked");
        check(PvpXpGuard.reason(c,entry(MenuAction.CC_OP,"Strength","",InterfaceID.Xpreward.STRENGTH,-1,0)).isEmpty(),"Strength lamp allowed");
        check(!PvpXpGuard.reason(c,entry(MenuAction.CC_OP,"Confirm: Prayer","",InterfaceID.Xpreward.CONFIRM,-1,0)).isEmpty(),"protected confirm blocked");
        check(!PvpXpGuard.reason(c,entry(MenuAction.CC_OP,"Confirm","",InterfaceID.Xpreward.CONFIRM,-1,0)).isEmpty(),"unverified confirmation blocked");
        check(PvpXpGuard.reason(c,entry(MenuAction.CC_OP,"Confirm: Ranged","",InterfaceID.Xpreward.CONFIRM,-1,0)).isEmpty(),"Ranged confirmation permitted");
        current[0]=0;selected[0]=fakeWidget(InterfaceID.MagicSpellbook.SPELLLAYER,null);
        check(PvpXpGuard.reason(c,entry(MenuAction.WIDGET_TARGET_ON_NPC,"Cast","Wind Strike -> Goblin",0,-1,0)).isEmpty(),"manual normal spell allowed with melee stance");
        selected[0]=null;check(!PvpXpGuard.reason(c,entry(MenuAction.WIDGET_TARGET_ON_NPC,"Cast","Wind Strike -> Goblin",0,-1,0)).isEmpty(),"unknown cast selection blocked");
        current[0]=1;passive[0]=true;check(!PvpXpGuard.reason(c,attack).isEmpty(),"passive Prayer item blocks even safe combat");
    }

    private static void testLiveBankAndWithdrawals(){
        PvpLiveBank live=new PvpLiveBank();Map<Integer,Integer> stock=new HashMap<>();
        check(live.capture("account-a",container(new Item(COINS,272000),new Item(IRON_ARROW,100),new Item(COOKED_CHICKEN,12))),"capture open bank from actual item container");
        PvpCashBalance cash=live.balance("account-a",0,stock,true);
        check(cash.bankLive&&cash.banked==272000&&cash.total()==272000,"272K visible bank balance is authoritative");
        check(stock.get(IRON_ARROW)==100&&stock.get(COOKED_CHICKEN)==12&&!stock.containsKey(COINS),"bank stock uses same live source without double-counting coins");
        check(!live.balance("account-a",500,stock,false).bankLive&&live.balance("account-a",500,stock,false).total()==272500,"last live balance safely retained after bank closes");
        check(live.balance("account-b",0,stock,false)==null,"never reuse another profile's bank");
        check(live.capture("account-a",container(new Item(COINS,271000))),"bank changes observed");
        check(live.balance("account-a",1000,stock,true).total()==272000,"withdrawal does not inflate balance");
        live.reset();check(live.balance("account-a",0,stock,false)==null,"log out discards last live bank");
        List<String> options=List.of("withdraw-1","withdraw-5","withdraw-10","withdraw-x","withdraw-all");
        check(PvpBankAssistant.withdrawAction(100,100,0,options).equals("withdraw-all"),"exact stack can withdraw all");
        check(PvpBankAssistant.withdrawAction(1,100,0,options).equals("withdraw-1"),"single item uses exact action");
        check(PvpBankAssistant.withdrawAction(12,65,0,options).equals("withdraw-x"),"custom withdrawal requests amount rather than exceeding desired stock");
        check(PvpBankAssistant.withdrawAction(20000,272000,0,options).equals("withdraw-x"),"never withdraw all 272K for a smaller purchase");
        check(PvpBankAssistant.withdrawAction(12,65,12,List.of("withdraw-12")).equals("withdraw-12"),"existing exact X action used directly");
        check(PvpBankAssistant.withdrawAction(3,10,0,List.of("deposit-all")).isEmpty(),"no unverified bank action");
        PvpBuildConfig cook=new PvpBuildConfig(){
            @Override public boolean questGuide(){return true;}
            @Override public String guideQuest(){return "cook";}
        };
        final ItemContainer[] inv={container()},bank={container(new Item(1927,1),new Item(COINS,272000))};
        final List<String> actions=new ArrayList<>();
        Widget row=stub(Widget.class,(obj,m,args)->{
            switch(m.getName()){
                case "getId":return InterfaceID.Bankmain.ITEMS;
                case "getIndex":return 0;
                case "getItemId":return 1927;
                case "getActions":return new String[]{"Withdraw-1","Withdraw-All"};
                case "getName":return "Bucket of milk";
                case "isHidden":return false;
                default:return defaultValue(m.getReturnType());
            }
        });
        Widget grid=stub(Widget.class,(obj,m,args)->m.getName().equals("getDynamicChildren")?new Widget[]{row}:defaultValue(m.getReturnType()));
        Client bankClient=stub(Client.class,(obj,m,args)->{
            switch(m.getName()){
                case "getItemContainer":return args[0]==InventoryID.INVENTORY?inv[0]:bank[0];
                case "getWidget":return args.length==1&&args[0].equals(InterfaceID.Bankmain.ITEMS)?grid:null;
                case "getItemDefinition":return stub(ItemComposition.class,(o,method,a)->defaultValue(method.getReturnType()));
                case "menuAction":actions.add((String)args[5]);return null;
                default:return defaultValue(m.getReturnType());
            }
        });
        PvpProgress.Snapshot need=withCash(withSupplies(state(false,1,1,1,1,1,0,Set.of(),""),new PvpSprintSupplies(Map.of(),Map.of(),true,Map.of(1927,1))),new PvpCashBalance(0,272000,true,true));
        PvpBankAssistant assistant=new PvpBankAssistant();
        check(assistant.tick(bankClient,need,cook,task("sprintbank"),task("sprintbank"),true)&&actions.equals(List.of("Withdraw-All")),"bank requests one verified withdrawal");
        for(int i=0;i<10;i++)assistant.tick(bankClient,need,cook,task("sprintbank"),task("sprintbank"),true);
        check(actions.size()==1&&assistant.status().contains("not confirmed"),"unconfirmed withdrawal times out without click loop");
        assistant.reset();actions.clear();
        assistant.tick(bankClient,need,cook,task("sprintbank"),task("sprintbank"),true);
        inv[0]=container(new Item(1927,1));bank[0]=container(new Item(COINS,272000));
        PvpProgress.Snapshot obtained=withCash(withSupplies(state(false,1,1,1,1,1,0,Set.of(),""),new PvpSprintSupplies(Map.of(1927,1),Map.of(),true)),new PvpCashBalance(0,272000,true,true));
        assistant.tick(bankClient,obtained,cook,task("sprintbank"),task("cook"),true);
        check(assistant.status().contains("confirmed")&&actions.size()==1,"only observed inventory increase confirms withdrawal");
        assistant.tick(bankClient,obtained,cook,task("sprintbank"),task("cook"),true);
        check(assistant.status().contains("close the bank")&&actions.size()==1,"next task ready, close bank instead of repeated withdrawal");
        assistant.tick(bankClient,obtained,cook,task("cook"),task("cook"),false);
        check(assistant.status().isEmpty(),"bank assistant yields to quest or paused progression");
    }

    private static void testLampDialogFlow()
    {
        PvpProgress.Snapshot fresh=state(true,1,1,1,1,1,0,Set.of(),"");
        Map<Integer,Widget> widgets=new HashMap<>();
        List<String> clicks=new ArrayList<>();
        Client client=(Client)Proxy.newProxyInstance(Client.class.getClassLoader(),new Class<?>[]{Client.class},
            (obj,method,args)->{
                if(method.getName().equals("getWidget")&&args.length==1&&args[0] instanceof Integer)
                    return widgets.get((Integer)args[0]);
                if(method.getName().equals("menuAction")){clicks.add(args[1]+":"+args[5]);return null;}
                return defaultValue(method.getReturnType());
            });
        widgets.put(InterfaceID.Xpreward.UNIVERSE,fakeWidget(InterfaceID.Xpreward.UNIVERSE,null));
        widgets.put(InterfaceID.Xpreward.RANGED,fakeWidget(InterfaceID.Xpreward.RANGED,"Ranged"));
        widgets.put(InterfaceID.Xpreward.PRAYER,fakeWidget(InterfaceID.Xpreward.PRAYER,"Prayer"));
        widgets.put(InterfaceID.Xpreward.CONFIRM,fakeWidget(InterfaceID.Xpreward.CONFIRM,"Confirm: Prayer"));
        PvpLampHandler handler=new PvpLampHandler();
        check(handler.tick(client,fresh,MEMBERS,"",false,false,false),"lamp interface owns tick");
        check(clicks.equals(List.of(InterfaceID.Xpreward.RANGED+":Ranged")),"select only mapped ranged widget");
        handler.tick(client,fresh,MEMBERS,"",false,false,false);
        check(clicks.size()==1,"mismatched confirmation not clicked");
        widgets.put(InterfaceID.Xpreward.CONFIRM,fakeWidget(InterfaceID.Xpreward.CONFIRM,"Confirm"));
        handler.tick(client,fresh,MEMBERS,"",false,false,false);
        check(clicks.size()==1,"generic confirm not clicked");
        widgets.put(InterfaceID.Xpreward.CONFIRM,fakeWidget(InterfaceID.Xpreward.CONFIRM,"Confirm: Ranged"));
        handler.tick(client,fresh,MEMBERS,"",false,false,false);
        check(clicks.size()==2&&clicks.get(1).equals(InterfaceID.Xpreward.CONFIRM+":Confirm: Ranged"),"verified matching confirmation clicked once");
        handler.tick(client,fresh,MEMBERS,"",false,false,false);
        check(clicks.size()==2,"confirm not repeated");
        PvpLampHandler locked=new PvpLampHandler();
        locked.tick(client,fresh,MEMBERS,"Prayer XP increased",false,false,false);
        check(clicks.size()==2,"protected guard blocks actual menu actions");
    }

    private static Widget fakeWidget(int id,String action)
    {
        return (Widget)Proxy.newProxyInstance(Widget.class.getClassLoader(),new Class<?>[]{Widget.class},(obj,method,args)->{
            switch(method.getName()){
                case "getId":return id;
                case "getIndex":case "getItemId":return -1;
                case "getActions":return action==null?null:new String[]{action};
                case "getText":case "getName":return "";
                case "isHidden":return false;
                default:return defaultValue(method.getReturnType());
            }
        });
    }

    private static Object defaultValue(Class<?> type)
    {
        if(type==boolean.class)return false;
        if(type==int.class)return 0;
        if(type==long.class)return 0L;
        if(type==float.class)return 0f;
        if(type==double.class)return 0d;
        if(type==short.class)return (short)0;
        if(type==byte.class)return (byte)0;
        if(type==char.class)return (char)0;
        return null;
    }

    private static void testTravel() throws Exception
    {
        FakeWalker walker=new FakeWalker();
        PvpTask t=task("loot");
        PvpTask.Waypoint wp=t.waypoints.get(0);
        PvpProgress.Snapshot snapshot=state(false,1,1,1,1,1,0,Set.of(),"");
        try(PvpTravel travel=new PvpTravel(walker)){
            check(travel.request(t,wp,snapshot.location),"accepted route request");
            check(walker.entered.await(2,TimeUnit.SECONDS),"walker starts");
            check(!travel.request(t,wp,snapshot.location),"single route");
            travel.tick(snapshot,F2P,"Protected XP violation");
            check(walker.target==null,"owned target cleared");
            check(walker.exited.await(2,TimeUnit.SECONDS),"cancelled worker exits");
            check(travel.status().contains("violation"),"cancellation reason retained");
        }
        FakeWalker external=new FakeWalker();
        external.target=new WorldPoint(3000,3200,0);
        try(PvpTravel travel=new PvpTravel(external)){
            check(!travel.request(t,wp,snapshot.location),"external target not overwritten");
            travel.cancel("Stop");
            check(external.target!=null,"external target not cleared");
        }
        FakeWalker intermediate=new FakeWalker();
        try(PvpTravel travel=new PvpTravel(intermediate)){
            check(travel.request(t,wp,snapshot.location),"intermediate route accepted");
            check(intermediate.entered.await(2,TimeUnit.SECONDS),"intermediate walker starts");
            intermediate.target=new WorldPoint(3201,3201,0);
            travel.tick(snapshot,F2P,"");
            check(travel.busy()&&intermediate.exited.getCount()==1,"intermediate target is not an interruption");
            intermediate.target=null;
            travel.tick(snapshot,F2P,"");
            check(travel.busy()&&intermediate.exited.getCount()==1,"temporary null target is not an interruption");
            travel.tick(at(snapshot,wp.point),F2P,"");
            check(intermediate.exited.await(2,TimeUnit.SECONDS),"arrival completes worker through callback");
            check(!intermediate.interrupted&&intermediate.clears==0,"normal arrival does not interrupt or clear");
        }
        FakeWalker arrival=new FakeWalker();
        try(PvpTravel travel=new PvpTravel(arrival)){
            check(travel.request(t,wp,wp.point),"arrival accepted");
            check(!travel.busy() && travel.status().startsWith("Already"),"already there avoids walker");
        }
    }

    private static final class FakeWalker implements PvpTravel.Walker {
        volatile WorldPoint target;
        volatile boolean interrupted;
        volatile int clears;
        final CountDownLatch entered=new CountDownLatch(1),exited=new CountDownLatch(1);
        public WorldPoint currentTarget(){return target;}
        public boolean walk(PvpTask.Waypoint wp,BooleanSupplier cancelled){
            target=wp.point;entered.countDown();
            try {while(!cancelled.getAsBoolean())Thread.sleep(10);}
            catch(InterruptedException ex){interrupted=true;Thread.currentThread().interrupt();}
            finally {exited.countDown();}
            return false;
        }
        public void clear(String reason){clears++;target=null;}
    }

    private static void testRouteRecovery() throws Exception
    {
        AtomicLong clock=new AtomicLong();
        AtomicInteger calls=new AtomicInteger();
        PvpTask t=task("loot");
        PvpTask.Waypoint wp=t.waypoints.get(0);
        PvpProgress.Snapshot snapshot=state(false,1,1,1,1,1,0,Set.of(),"");
        PvpTravel.Walker failed=new PvpTravel.Walker(){
            public WorldPoint currentTarget(){return null;}
            public boolean walk(PvpTask.Waypoint w,BooleanSupplier done){calls.incrementAndGet();return false;}
            public void clear(String reason){throw new AssertionError("Never clear returned route");}
        };
        try(PvpTravel travel=new PvpTravel(failed,clock::get)) {
            check(travel.request(t,wp,snapshot.location),"recoverable route accepted");
            for(int i=1;i<=4;i++) {
                long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(2);
                while(!travel.status().contains("recovering")&&System.nanoTime()<deadline){
                    Thread.sleep(5);travel.tick(snapshot,F2P,"");
                }
                check(calls.get()==i&&travel.status().contains("recovering"),"wait for route attempt "+i+" to return");
                clock.addAndGet(TimeUnit.SECONDS.toNanos(4));
                travel.tick(snapshot,F2P,"");
            }
            check(calls.get()==4&&!travel.busy()&&travel.status().contains("4 attempts"),"bounded path recovery");
        }
    }

    private static void testScrollPreservation() throws Exception
    {
        SwingUtilities.invokeAndWait(()->{
            PvpBuildPanel.QuietTextArea details=new PvpBuildPanel.QuietTextArea(10,16);
            ((DefaultCaret)details.getCaret()).setUpdatePolicy(DefaultCaret.NEVER_UPDATE);
            String content="Task detail\n".repeat(100);
            details.replaceQuietly(content);
            JViewport viewport=new JViewport();
            viewport.setSize(150,100);viewport.setView(details);
            details.setSize(new Dimension(150,1800));
            viewport.setViewSize(details.getSize());
            viewport.setViewPosition(new Point(0,320));
            Point original=viewport.getViewPosition();
            details.replaceQuietly(content+"Updated live requirement");
            check(viewport.getViewPosition().equals(original),"live detail refresh preserves viewport");
            details.replaceQuietly(content+"Updated live requirement");
            check(viewport.getViewPosition().equals(original),"identical detail does not move viewport");
            PvpBuildPanel panel=new PvpBuildPanel(null,MEMBERS);
            JTabbedPane tabs=findComponent(panel,JTabbedPane.class);
            JList<?> tasks=findComponent(panel,JList.class);
            check(tabs!=null&&tabs.getTabCount()==3,"overview and task browser available");
            PvpProgress.Snapshot fresh=withSupplies(state(true,1,1,1,1,1,0,Set.of(),""),new PvpSprintSupplies(Map.of(),Map.of(),true));
            PvpTask starter=task("sprintstarter");
            panel.update(fresh,"","Routing",true,"Idle",false,starter,starter.waypoints.get(0),"Travelling",null,"","XP lamps ready","XP blocker: active");
            check(tabs.getSelectedIndex()==0,"automatic selection stays on overview");
            tabs.setSelectedIndex(1);
            tasks.setSelectedIndex(0);
            Object selected=tasks.getSelectedValue();
            PvpTask next=task("sprintstock");
            panel.update(fresh,"","Routing",true,"Idle",false,next,next.waypoints.get(0),"Travelling",null,"","XP lamps ready","XP blocker: active");
            check(tabs.getSelectedIndex()==1&&tasks.getSelectedValue()==selected,"background task transition preserves open tab and browsed selection");
        });
    }

    private static <T extends java.awt.Component> T findComponent(java.awt.Container root,Class<T> type)
    {
        for(java.awt.Component child:root.getComponents()) {
            if(type.isInstance(child))return type.cast(child);
            if(child instanceof java.awt.Container) {
                T match=findComponent((java.awt.Container)child,type);
                if(match!=null)return match;
            }
        }
        return null;
    }

    private static PvpTask task(String id){return PvpCatalog.TASKS.stream().filter(t->t.id.equals(id)).findFirst().orElseThrow();}
    private static PvpProgress.Snapshot state(boolean mem,int magic,int str,int range,int mining,int agility,int coins,Set<Quest> done,String guard)
    {
        Map<Skill,Integer> levels=new EnumMap<>(Skill.class),xp=new EnumMap<>(Skill.class);
        for(Skill skill:Skill.values())if(skill!=Skill.OVERALL)levels.put(skill,1);
        levels.put(MAGIC,magic);levels.put(STRENGTH,str);levels.put(RANGED,range);
        levels.put(MINING,mining);levels.put(AGILITY,agility);levels.put(HITPOINTS,10);
        levels.forEach((s,l)->xp.put(s,Experience.getXpForLevel(l)));
        return new PvpProgress.Snapshot(levels,xp,done,EnumSet.allOf(Quest.class),mem,new PvpCashBalance(coins,0,true),
            Experience.getCombatLevel(1,str,1,10,magic,range,1),guard,new WorldPoint(3200,3200,0));
    }
    private static void check(boolean value,String name){assertions++;if(!value)throw new AssertionError(name);}
}
