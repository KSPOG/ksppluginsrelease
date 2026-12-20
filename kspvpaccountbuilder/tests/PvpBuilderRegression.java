package net.runelite.client.plugins.microbot.kspvpaccountbuilder;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import net.runelite.api.*;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.widgets.Widget;
import net.runelite.api.gameval.InterfaceID;
import static net.runelite.api.Skill.*;
import static net.runelite.api.ItemID.*;

public final class PvpBuilderRegression {
    private static int assertions;
    public static void main(String[] args) throws Exception {
        testPreventiveGuard();testBaselines();testPanel();
        System.out.println("PvP XP Guard regression passed: "+assertions+" assertions");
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
        MenuEntry toggle=entry(MenuAction.CC_OP,"Auto Retaliate","",InterfaceID.CombatInterface.RETALIATE,-1,0);
        check(PvpXpGuard.reason(c,toggle).isEmpty(),"safe auto-retaliate permitted");
        check(!PvpXpGuard.reason(c,toggle,false).isEmpty(),"optional strict auto-retaliate blocking");
        current[0]=0;check(!PvpXpGuard.reason(c,toggle).isEmpty(),"unsafe auto-retaliate blocked");current[0]=1;
        passive[0]=true;check(!PvpXpGuard.reason(c,toggle).isEmpty(),"passive XP prevents enabling auto-retaliate");passive[0]=false;
        current[2]=0;check(PvpXpGuard.reason(c,attack).isEmpty(),"safe combat with retaliation works");
        check(!PvpXpGuard.reason(c,attack,false).isEmpty(),"strict retaliation setting blocks combat");
        check(!PvpXpGuard.reason(c,entry(MenuAction.CC_OP,"Wield","Iron scimitar",0,-1,0)).isEmpty(),"weapon swaps blocked during retaliation");
        check(!PvpXpGuard.reason(c,entry(MenuAction.CC_OP,"Remove","Weapon",InterfaceID.Wornitems.SLOT3,-1,0)).isEmpty(),"weapon removal blocked during retaliation");
        check(PvpXpGuard.reason(c,entry(MenuAction.CC_OP,"Eat","Lobster",0,-1,0)).isEmpty(),"food remains usable during retaliation");
        check(PvpXpGuard.reason(c,entry(MenuAction.CC_OP,"Drink","Strength potion",0,-1,0)).isEmpty(),"potions remain usable during retaliation");
        current[2]=1;
        check(PvpXpGuard.reason(c,entry(MenuAction.CC_OP,"Wield","Iron scimitar",0,-1,0)).isEmpty(),"idle weapon change allowed with retaliation off");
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
        passive[0]=false;
        check(PvpXpGuard.filter(c,new MenuEntry[]{bury}).length==0,"all-unsafe menu never returns original entries");
        for(String style:List.of("Accurate","Controlled","Defensive","Longrange","Defensive casting","Unknown","")){
            styles[0]=style;current[0]=0;check(!PvpXpGuard.reason(c,attack).isEmpty(),"attack blocked: "+style);
        }
        current[0]=1;
        for(int widget:List.of(InterfaceID.Xpreward.ATTACK,InterfaceID.Xpreward.DEFENCE,InterfaceID.Xpreward.PRAYER,InterfaceID.Xpreward.HITPOINTS,InterfaceID.Xpreward.SAILING))
            check(!PvpXpGuard.reason(c,entry(MenuAction.CC_OP,"Select","",widget,-1,0)).isEmpty(),"disallowed reward "+widget);
        for(int widget:List.of(InterfaceID.Xpreward.STRENGTH,InterfaceID.Xpreward.RANGED,InterfaceID.Xpreward.MAGIC))
            check(PvpXpGuard.reason(c,entry(MenuAction.CC_OP,"Select","",widget,-1,0)).isEmpty(),"allowed reward "+widget);
        for(String action:List.of("Confirm: Strength","Confirm: Ranged","Confirm: Magic"))
            check(PvpXpGuard.reason(c,entry(MenuAction.CC_OP,action,"",InterfaceID.Xpreward.CONFIRM,-1,0)).isEmpty(),"safe confirm "+action);
        check(PvpXpGuard.reason(c,entry(MenuAction.CC_OP,"Rub","Lamp",0,LAMP,1)).isEmpty(),"genie lamp selectable");
        check(!PvpXpGuard.reason(c,entry(MenuAction.CC_OP,"Rub","Unverified lamp",0,ANCIENT_LAMP,1)).isEmpty(),"unverified lamp blocked before application");
        check(!PvpXpGuard.reason(c,entry(MenuAction.CC_OP,"I want Prayer experience","",InterfaceID.Chatmenu.OPTIONS,-1,0)).isEmpty(),"explicit protected dialogue reward blocked");
        check(PvpXpGuard.reason(c,entry(MenuAction.CC_OP,"I want to start the quest","",InterfaceID.Chatmenu.OPTIONS,-1,0)).isEmpty(),"ordinary dialogue allowed");
        check(PvpXpGuard.reason(c,entry(MenuAction.GAME_OBJECT_FIRST_OPTION,"Chop down","Tree",0,-1,0)).isEmpty(),"ordinary skilling allowed");
        check(!PvpXpGuard.reason(c,entry(MenuAction.GAME_OBJECT_FIRST_OPTION,"Offer-All","Chaos altar",0,-1,0)).isEmpty(),"offering variant blocked");
        check(PvpXpGuard.unsafeRewardItem(MAGIC_LAMP_PRAYER,"Magic lamp","rub"),"fixed Prayer lamp blocked");
        check(!PvpXpGuard.unsafeRewardItem(OIL_LAMP,"Oil lamp","use"),"ordinary light source not blocked");
        check(PvpXpGuard.protectedRewardText("Attack and defence"),"Daero reward blocked");
        check(!PvpXpGuard.protectedRewardText("No, I don't want Prayer experience"),"declining reward allowed");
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

    private static void testBaselines(){
        Map<Skill,Integer> prior=Map.of(ATTACK,0,DEFENCE,0,PRAYER,0);
        Map<Skill,Integer> gained=Map.of(ATTACK,8,DEFENCE,0,PRAYER,4);
        check(PvpXpBaseline.parse("0,0,0").equals(prior),"existing baseline migration");
        check(PvpXpBaseline.encode(gained).equals("8,0,4"),"exact XP encoding");
        check(PvpXpBaseline.changes(prior,gained).contains("Attack +8 XP"),"exact attack gain");
        check(PvpXpBaseline.changes(prior,gained).contains("Prayer +4 XP"),"all gain incidents displayed");
        check(PvpXpBaseline.acknowledgement("profile-a",prior,prior)==null,"no changes cannot acknowledge");
        PvpXpBaseline.Acknowledgement acknowledgement=PvpXpBaseline.acknowledgement("profile-a",prior,gained);
        check(acknowledgement!=null&&acknowledgement.matches("profile-a",prior,gained),"exact current acknowledgement");
        check(!acknowledgement.matches("profile-b",prior,gained),"cross-account acknowledgement rejected");
        check(!acknowledgement.matches("profile-a",prior,Map.of(ATTACK,9,DEFENCE,0,PRAYER,4)),"stale XP acknowledgement rejected");
        check(!acknowledgement.matches("profile-a",gained,gained),"stale baseline rejected");
        check(PvpXpBaseline.acknowledgement("profile-a",gained,prior)==null,"lower XP cannot overwrite baseline");
        for(String invalid:List.of("", "1,2", "1,2,3,4", "-1,0,0", "201000000,0,0", "wrong,0,0"))
            check(PvpXpBaseline.parse(invalid).isEmpty(),"reject malformed baseline: "+invalid);
        check(PvpXpBaseline.acknowledgement("profile-a",prior,Map.of(ATTACK,0,DEFENCE,4,PRAYER,0))!=null,"record defence incident without disabling guard");
        check(!PvpXpBaseline.PROTECTED.contains(HITPOINTS),"natural HP not a protected baseline skill");
    }
    private static void testPanel() throws Exception {
        javax.swing.SwingUtilities.invokeAndWait(()->{
            PvpXpGuardPanel panel=new PvpXpGuardPanel(new KspPvpAccountBuilderPlugin());
            Map<Skill,Integer> prior=Map.of(ATTACK,0,DEFENCE,0,PRAYER,0),current=Map.of(ATTACK,8,DEFENCE,0,PRAYER,4);
            panel.update(new KspPvpAccountBuilderPlugin.View(true,"AGGRESSIVE",true,"",true,prior,current,
                PvpXpBaseline.acknowledgement("profile",prior,current),2,"Unsafe combat style", ""));
            check(panel.getComponentCount()>0,"guard-only sidebar constructed with incident");
            panel.update(KspPvpAccountBuilderPlugin.View.waiting());
            check(panel.getComponentCount()>0,"panel remains mounted on logout");
        });
    }
    private static void check(boolean value,String name){assertions++;if(!value)throw new AssertionError(name);}
}
