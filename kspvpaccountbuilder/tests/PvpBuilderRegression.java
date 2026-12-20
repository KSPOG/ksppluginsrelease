package net.runelite.client.plugins.microbot.kspvpaccountbuilder;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import net.runelite.api.Experience;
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
        testTravel();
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
        FakeWalker arrival=new FakeWalker();
        try(PvpTravel travel=new PvpTravel(arrival)){
            check(travel.request(t,wp,wp.point),"arrival accepted");
            check(!travel.busy() && travel.status().startsWith("Already"),"already there avoids walker");
        }
    }

    private static final class FakeWalker implements PvpTravel.Walker {
        volatile WorldPoint target;
        final CountDownLatch entered=new CountDownLatch(1),exited=new CountDownLatch(1);
        public WorldPoint currentTarget(){return target;}
        public boolean walk(PvpTask.Waypoint wp,BooleanSupplier cancelled){
            target=wp.point;entered.countDown();
            try {while(!cancelled.getAsBoolean())Thread.sleep(10);}
            catch(InterruptedException ex){Thread.currentThread().interrupt();}
            finally {exited.countDown();}
            return false;
        }
        public void clear(){target=null;}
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
