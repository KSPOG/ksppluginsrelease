package net.runelite.client.plugins.microbot.kspvpaccountbuilder;

import net.runelite.api.*;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetInfo;
import static net.runelite.api.Skill.*;

/** Explicitly armed, client-thread-only trainer. An unknown style, target or safety state fails closed. */
final class PvpCrabTrainer
{
    private static final int GEMSTONE_CRAB=14779, CAVE=57631;
    private static final MenuAction[] NPC_ACTIONS={MenuAction.NPC_FIRST_OPTION,MenuAction.NPC_SECOND_OPTION,
        MenuAction.NPC_THIRD_OPTION,MenuAction.NPC_FOURTH_OPTION,MenuAction.NPC_FIFTH_OPTION};
    private static final MenuAction[] OBJECT_ACTIONS={MenuAction.GAME_OBJECT_FIRST_OPTION,MenuAction.GAME_OBJECT_SECOND_OPTION,
        MenuAction.GAME_OBJECT_THIRD_OPTION,MenuAction.GAME_OBJECT_FOURTH_OPTION,MenuAction.GAME_OBJECT_FIFTH_OPTION};
    private volatile Skill skill;
    private volatile String status="Trainer idle";
    private int goal, cooldown, idleTicks, lastXp, stagnantTicks;

    boolean active(){return skill!=null;}
    String status(){return status;}

    void start(Skill selected,PvpProgress.Snapshot s,PvpBuildConfig c)
    {
        if(s==null||!PvpSprintPolicy.active(c)||!s.memberWorld||!s.guard.isEmpty()
            ||!s.completed.contains(Quest.CHILDREN_OF_THE_SUN)||selected!=RANGED&&selected!=STRENGTH
            ||s.level(selected)>=99) {
            stop("Trainer locked: complete the access quest and enable members sprint.");return;
        }
        goal=PvpSprintPolicy.milestoneFor(s.level(selected));
        skill=selected;cooldown=0;idleTicks=0;lastXp=s.xp.getOrDefault(selected,0);stagnantTicks=0;
        status="Training "+skill.getName()+" to "+goal;
    }

    void stop(String reason){skill=null;status=reason;cooldown=0;idleTicks=0;}

    static boolean safeStyle(Skill skill,String style)
    {
        return skill==STRENGTH&&"AGGRESSIVE".equalsIgnoreCase(style)
            ||skill==RANGED&&"RANGING".equalsIgnoreCase(style);
    }

    // Same weapon-type -> style enum -> style struct mapping as RuneLite Attack Styles.
    static String style(Client client)
    {
        int type=client.getVarbitValue(Varbits.EQUIPPED_WEAPON_TYPE);
        int index=client.getVarpValue(VarPlayer.ATTACK_STYLE);
        if(type<0||index<0||index>3)return "";
        int enumeration=client.getEnum(3908).getIntValue(type);
        if(enumeration<=0)return "";
        int[] values=client.getEnum(enumeration).getIntVals();
        if(values==null||index>=values.length||values[index]<=0)return "";
        return client.getStructComposition(values[index]).getStringValue(1407);
    }

    static int actionIndex(String[] actions,String desired,int limit)
    {
        if(actions!=null)for(int i=0;i<Math.min(actions.length,limit);i++)
            if(desired.equalsIgnoreCase(actions[i]))return i;
        return -1;
    }

    void tick(Client client,PvpProgress.Snapshot s,PvpBuildConfig c,String safety,boolean travelling)
    {
        Skill selected=skill;
        if(selected==null)return;
        try {
            if(s==null||!PvpSprintPolicy.active(c)||!s.memberWorld||!safety.isEmpty()||travelling
                ||!s.completed.contains(Quest.CHILDREN_OF_THE_SUN)) {
                stop("Trainer stopped: "+(safety.isEmpty()?"mode, quest or travel changed":safety));return;
            }
            int xp=s.xp.getOrDefault(selected,0);
            if(xp>lastXp){lastXp=xp;stagnantTicks=0;}
            else if(++stagnantTicks>=150){stop("No XP progress for 90 seconds; check ammunition, gear and location.");return;}
            if(s.level(selected)>=goal){stop(selected.getName()+" milestone "+goal+" reached. Switch gear/style for the next task.");return;}
            if(!safeStyle(selected,style(client))){stop("Trainer stopped: select "+(selected==RANGED?"Ranged (not Longrange)":"Aggressive Strength-only")+" style, then restart.");return;}
            if(selected==RANGED&&(!s.supplies.known||s.supplies.rangedShots(s.level(RANGED))<=0)){
                stop("Trainer stopped: no recognized usable ranged ammunition.");return;
            }
            Player player=client.getLocalPlayer();
            if(player==null){stop("Trainer stopped: player unavailable.");return;}
            Actor interacting=player.getInteracting();
            if(interacting!=null&&(!(interacting instanceof NPC)||((NPC)interacting).getId()!=GEMSTONE_CRAB)) {
                stop("Trainer stopped: unexpected combat target.");return;
            }
            int hp=client.getBoostedSkillLevel(HITPOINTS);
            if(hp<=Math.max(5,s.level(HITPOINTS)/2)) {
                if(cooldown>0){cooldown--;return;}
                if(!eat(client)){stop("Low HP: eat or retreat now; trainer stopped.");return;}
                cooldown=3;status="Eating food";return;
            }
            if(cooldown>0){cooldown--;return;}
            if(interacting instanceof NPC&&!interacting.isDead()) {
                idleTicks=0;status="Training "+selected.getName()+" to "+goal;return;
            }
            WorldPoint loc=player.getWorldLocation();
            NPC best=null;int distance=26;
            for(NPC n:client.getNpcs()) {
                if(n==null||n.getId()!=GEMSTONE_CRAB||n.isDead())continue;
                int d=n.getWorldLocation().distanceTo(loc);
                if(d<distance){distance=d;best=n;}
            }
            if(best!=null) {
                NPCComposition definition=best.getTransformedComposition();
                int action=definition==null?-1:actionIndex(definition.getActions(),"Attack",NPC_ACTIONS.length);
                if(action<0){stop("Crab Attack action unavailable.");return;}
                client.menuAction(0,0,NPC_ACTIONS[action],best.getIndex(),-1,"Attack",best.getName());
                cooldown=4;idleTicks=0;status="Attacking Gemstone Crab";return;
            }
            if(crawl(client,loc)){cooldown=6;idleTicks=0;status="Following Gemstone Crab through cave";return;}
            if(++idleTicks>=10)stop("No verified crab/cave nearby. Travel to the staging area, then restart.");
            else status="Waiting for crab/cave";
        } catch(RuntimeException ex) {stop("Trainer stopped: "+ex.getClass().getSimpleName());}
    }

    private boolean eat(Client c)
    {
        ItemContainer inventory=c.getItemContainer(InventoryID.INVENTORY);
        Widget root=c.getWidget(WidgetInfo.INVENTORY);
        if(inventory==null||root==null||root.isHidden())return false;
        Item[] items=inventory.getItems();
        for(int slot=0;slot<items.length;slot++) {
            Item item=items[slot];
            if(item==null||!PvpSprintSupplies.FOOD.contains(item.getId()))continue;
            Widget child=root.getChild(slot);
            if(child==null||child.getItemId()!=item.getId())continue;
            int action=actionIndex(child.getActions(),"Eat",5);
            if(action<0)continue;
            c.menuAction(slot,root.getId(),MenuAction.CC_OP,action+1,item.getId(),"Eat",c.getItemDefinition(item.getId()).getName());
            return true;
        }
        return false;
    }

    static boolean nearby(Client c,WorldPoint loc)
    {
        if(loc==null)return false;
        for(NPC n:c.getNpcs())
            if(n!=null&&n.getId()==GEMSTONE_CRAB&&!n.isDead()&&n.getWorldLocation().distanceTo(loc)<26)return true;
        return nearbyCave(c,loc)!=null;
    }

    private static GameObject nearbyCave(Client c,WorldPoint loc)
    {
        if(c.getTopLevelWorldView()==null)return null;
        Tile[][][] planes=c.getTopLevelWorldView().getScene().getTiles();
        if(loc.getPlane()<0||loc.getPlane()>=planes.length)return null;
        GameObject best=null;int distance=26;
        for(Tile[] column:planes[loc.getPlane()])for(Tile t:column) {
            if(t==null)continue;
            for(GameObject object:t.getGameObjects()) {
                if(object==null||object.getId()!=CAVE)continue;
                int d=object.getWorldLocation().distanceTo(loc);
                if(d<distance){best=object;distance=d;}
            }
        }
        return best;
    }

    private boolean crawl(Client c,WorldPoint loc)
    {
        GameObject best=nearbyCave(c,loc);
        if(best==null)return false;
        ObjectComposition definition=c.getObjectDefinition(CAVE);
        int action=definition==null?-1:actionIndex(definition.getActions(),"Crawl-through",OBJECT_ACTIONS.length);
        if(action<0)return false;
        Point point=best.getSceneMinLocation();
        c.menuAction(point.getX(),point.getY(),OBJECT_ACTIONS[action],CAVE,-1,"Crawl-through",definition.getName());
        return true;
    }
}
