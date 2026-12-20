package net.runelite.client.plugins.microbot.kspvpaccountbuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.runelite.api.*;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import static net.runelite.api.ItemID.*;

/** Prevents known protected-XP client menu actions. It is not a server-side XP firewall. */
final class PvpXpGuard
{
    private static final Set<String> SAFE_STYLES=Set.of("AGGRESSIVE","RANGING","CASTING");
    private static final Set<Integer> FIXED_REWARDS=Set.of(DUSTY_LAMP,CHAMPIONS_LAMP,MAGIC_LAMP_PRAYER);
    private static final Set<Integer> PRAYER_SPELLS=Set.of(
        InterfaceID.MagicSpellbook.DEMONIC_OFFERING,InterfaceID.MagicSpellbook.SINISTER_OFFERING,
        InterfaceID.MagicSpellbook.REANIMATION_BASIC,InterfaceID.MagicSpellbook.REANIMATION_ADEPT,
        InterfaceID.MagicSpellbook.REANIMATION_EXPERT,InterfaceID.MagicSpellbook.REANIMATION_MASTER);
    private static final Set<Integer> DEFENSIVE_AUTOCAST=Set.of(
        InterfaceID.CombatInterface.AUTOCAST_DEFENSIVE,InterfaceID.CombatInterface.DEFENSIVE_CONTAINER,
        InterfaceID.CombatInterface.DEFENSIVE_CONTAINER_GRAPHIC0,InterfaceID.CombatInterface.DEFENSIVE_CONTAINER_GRAPHIC1,
        InterfaceID.CombatInterface.DEFENSIVE_CONTAINER_TEXT2);
    private static final int[][] STYLE_WIDGETS={
        {InterfaceID.CombatInterface._0,InterfaceID.CombatInterface._0_BACK,InterfaceID.CombatInterface._0_ICON,InterfaceID.CombatInterface._0_TEXT},
        {InterfaceID.CombatInterface._1,InterfaceID.CombatInterface._1_BACK,InterfaceID.CombatInterface._1_ICON,InterfaceID.CombatInterface._1_TEXT},
        {InterfaceID.CombatInterface._2,InterfaceID.CombatInterface._2_BACK,InterfaceID.CombatInterface._2_ICON,InterfaceID.CombatInterface._2_TEXT},
        {InterfaceID.CombatInterface._3,InterfaceID.CombatInterface._3_BACK,InterfaceID.CombatInterface._3_ICON,InterfaceID.CombatInterface._3_TEXT}};
    private static final Set<Integer> RETALIATE=Set.of(InterfaceID.CombatInterface.RETALIATE,InterfaceID.CombatInterface.RETALIATE_BACK,
        InterfaceID.CombatInterface.RETALIATE_ICON,InterfaceID.CombatInterface.RETALIATE_TEXT,InterfaceID.CombatInterface.RETALIATE_TEXT0);
    private static final Set<Integer> REWARD_OPTIONS=Set.of(
        InterfaceID.Xpreward.ATTACK,InterfaceID.Xpreward.DEFENCE,InterfaceID.Xpreward.PRAYER,InterfaceID.Xpreward.HITPOINTS,
        InterfaceID.Xpreward.AGILITY,InterfaceID.Xpreward.HERBLORE,InterfaceID.Xpreward.THIEVING,InterfaceID.Xpreward.CRAFTING,
        InterfaceID.Xpreward.RUNECRAFT,InterfaceID.Xpreward.SLAYER,InterfaceID.Xpreward.FARMING,InterfaceID.Xpreward.MINING,
        InterfaceID.Xpreward.SMITHING,InterfaceID.Xpreward.FISHING,InterfaceID.Xpreward.COOKING,InterfaceID.Xpreward.FIREMAKING,
        InterfaceID.Xpreward.WOODCUTTING,InterfaceID.Xpreward.FLETCHING,InterfaceID.Xpreward.CONSTRUCTION,
        InterfaceID.Xpreward.HUNTER,InterfaceID.Xpreward.SAILING);
    private static final int RETALIATE_VARP=172;
    private static final Set<String> XP_ACTIONS=Set.of("bury","scatter","scatter ashes","bury bones","offer bones","sacrifice bones","sacrifice bone shards");
    private static final List<String> RITUALS=List.of("altar","ectofuntus","libation bowl","bone burner","bone grinder","funeral pyre","sacred bone","sacrificial shrine");
    private PvpXpGuard(){}

    static String normalized(String s){
        return s==null?"":s.replaceAll("<[^>]*>","").strip().toLowerCase(Locale.ROOT);
    }

    /** Mirrors the 2.6.74 Attack Styles weapon enum, including legacy staff arrays and autocast. */
    static String currentStyle(Client c){
        try {
            int index=c.getVarpValue(VarPlayer.ATTACK_STYLE);
            if(index==4){
                int defensive=c.getVarbitValue(Varbits.DEFENSIVE_CASTING_MODE);
                if(defensive!=0&&defensive!=1)return "";
                index+=defensive;
            }
            return styleAt(c,index);
        } catch(RuntimeException|LinkageError ex){return "";}
    }

    static String styleAt(Client c,int index){
        try {
            int type=c.getVarbitValue(Varbits.EQUIPPED_WEAPON_TYPE);
            if(type<0||index<0||index>5)return "";
            EnumComposition map=c.getEnum(3908);
            int enumeration=map==null?-1:map.getIntValue(type);
            if(enumeration==-1){
                if(type==22)return new String[]{"ACCURATE","AGGRESSIVE","","DEFENSIVE","CASTING","DEFENSIVE_CASTING"}[index];
                if(type==30&&index<4)return new String[]{"ACCURATE","AGGRESSIVE","AGGRESSIVE","DEFENSIVE"}[index];
                return "";
            }
            if(enumeration<=0)return "";
            EnumComposition styles=c.getEnum(enumeration);
            int[] values=styles==null?null:styles.getIntVals();
            if(values==null||index>=values.length||values[index]<=0)return "";
            StructComposition struct=c.getStructComposition(values[index]);
            String style=struct==null?"":normalized(struct.getStringValue(1407)).toUpperCase(Locale.ROOT).replace(' ','_');
            return index==5&&style.equals("DEFENSIVE")?"DEFENSIVE_CASTING":style;
        }catch(RuntimeException|LinkageError ex){return "";}
    }

    static boolean safeStyle(String style){return style!=null&&SAFE_STYLES.contains(style.toUpperCase(Locale.ROOT));}

    static String passivePrayerRisk(Client c){
        try {
            ItemContainer inventory=c.getItemContainer(InventoryID.INVENTORY);
            ItemContainer equipment=c.getItemContainer(InventoryID.EQUIPMENT);
            if(inventory==null||equipment==null)return "Wait for inventory and equipment to load.";
            if(inventory.contains(BONECRUSHER)||inventory.contains(ASH_SANCTIFIER)||inventory.contains(ECTOPLASMATOR)
                ||equipment.contains(BONECRUSHER_NECKLACE))
                return "Bank passive Prayer XP equipment before combat.";
            return "";
        }catch(RuntimeException|LinkageError ex){return "Cannot verify passive Prayer XP equipment.";}
    }

    static String combatRisk(Client c,String target){
        String style=currentStyle(c);
        if(!safeStyle(style))return style.isEmpty()?"Unknown combat style; select a verified Strength, Ranged or Magic style."
            :"Unsafe combat style: "+style.replace('_',' ')+". Select Strength, Ranged or normal Magic.";
        if(c.getVarpValue(RETALIATE_VARP)!=1)return "Disable auto-retaliate before combat.";
        if(normalized(target).startsWith("reanimated "))return "Reanimated enemies can grant Prayer XP.";
        return passivePrayerRisk(c);
    }

    private static boolean widgetOp(MenuAction type){
        return type==MenuAction.CC_OP||type==MenuAction.CC_OP_LOW_PRIORITY||type==MenuAction.WIDGET_TARGET
            ||type==MenuAction.WIDGET_CONTINUE||type==MenuAction.WIDGET_TYPE_1||type==MenuAction.WIDGET_TYPE_4||type==MenuAction.WIDGET_TYPE_5
            ||type==MenuAction.WIDGET_FIRST_OPTION||type==MenuAction.WIDGET_SECOND_OPTION||type==MenuAction.WIDGET_THIRD_OPTION
            ||type==MenuAction.WIDGET_FOURTH_OPTION||type==MenuAction.WIDGET_FIFTH_OPTION;
    }
    private static boolean isNpcOp(MenuAction a){return a!=null&&a.getId()>=MenuAction.NPC_FIRST_OPTION.getId()&&a.getId()<=MenuAction.NPC_FIFTH_OPTION.getId();}
    private static boolean isPlayerOp(MenuAction a){return a!=null&&a.getId()>=MenuAction.PLAYER_FIRST_OPTION.getId()&&a.getId()<=MenuAction.PLAYER_EIGHTH_OPTION.getId();}
    private static boolean actualAttack(Client c,MenuEntry e,String option){
        if(!isNpcOp(e.getType())&&!isPlayerOp(e.getType()))return false;
        if(option.equals("attack"))return true;
        try {
            String[] actions;int index;
            if(isNpcOp(e.getType())){
                NPC n=e.getNpc(); NPCComposition d=n==null?null:n.getTransformedComposition();
                actions=d==null?null:d.getActions();index=e.getType().getId()-MenuAction.NPC_FIRST_OPTION.getId();
            }else{
                actions=c.getPlayerOptions();index=e.getType().getId()-MenuAction.PLAYER_FIRST_OPTION.getId();
            }
            return actions!=null&&index>=0&&index<actions.length&&normalized(actions[index]).equals("attack");
        }catch(RuntimeException|LinkageError ex){return false;}
    }
    private static boolean ritual(String target){for(String r:RITUALS)if(target.contains(r))return true;return false;}
    private static boolean remains(String name){return name.contains("bone")||name.contains("ashes")||name.contains("bonemeal")||name.contains("shade remains");}
    private static boolean prayerSpell(String s){return s.contains("sinister offering")||s.contains("demonic offering")||s.contains("reanimation");}
    private static boolean rewardConfirm(String option,String target,Widget w){
        String text=w==null?"":w.getText(),name=w==null?"":w.getName();
        for(String candidate:new String[]{option,target,text,name}){
            String normalized=normalized(candidate);
            if(normalized.startsWith("confirm: ")&&!Set.of("confirm: strength","confirm: ranged","confirm: magic").contains(normalized))return false;
        }
        for(Skill skill:List.of(Skill.STRENGTH,Skill.RANGED,Skill.MAGIC)){
            if(PvpLampHandler.exactConfirm(option,skill)||PvpLampHandler.exactConfirm(target,skill)
                ||PvpLampHandler.exactConfirm(text,skill)||PvpLampHandler.exactConfirm(name,skill))return true;
        }
        return false;
    }

    static String reason(Client c,MenuEntry e)
    {
        if(e==null||e.getType()==null)return "";
        String option=normalized(e.getOption()),target=normalized(e.getTarget());
        MenuAction type=e.getType();int id=e.getParam1();
        if(type==MenuAction.WALK||type==MenuAction.CANCEL||type==MenuAction.WIDGET_CLOSE||option.equals("examine"))return "";
        // Exact reward and combat controls use the generated interface IDs from the matching client.
        if(widgetOp(type)){
            if(DEFENSIVE_AUTOCAST.contains(id))return "Defensive autocast would train Defence.";
            for(int i=0;i<STYLE_WIDGETS.length;i++)for(int widget:STYLE_WIDGETS[i])if(id==widget&&!safeStyle(styleAt(c,i)))
                return "This combat style trains a protected skill or is unverified.";
            if(RETALIATE.contains(id)&&c.getVarpValue(RETALIATE_VARP)==1)return "Auto-retaliate must stay off.";
            if(PRAYER_SPELLS.contains(id))return "This spell can award Prayer XP.";
            if(REWARD_OPTIONS.contains(id))return "XP rewards are restricted to Strength, Ranged and Magic.";
            if(id==InterfaceID.Xpreward.CONFIRM&&!rewardConfirm(e.getOption(),e.getTarget(),e.getWidget()))
                return "Cannot verify a Strength, Ranged or Magic XP reward.";
            if(id==InterfaceID.CombatInterface.SPECIAL_ATTACK||id==InterfaceID.CombatInterface.SPECIAL_ATTACK_MAINHAND
                ||id==InterfaceID.CombatInterface.SPECIAL_ATTACK_OFFHAND||option.equals("use special attack")||option.equals("toggle special attack"))
                return combatRisk(c,target);
        }
        if(XP_ACTIONS.contains(option))return "This action can award Prayer XP.";
        if((option.equals("offer")||option.equals("sacrifice")||option.equals("worship")||option.equals("cremate"))&&(ritual(target)||remains(target)))
            return "Prayer offering blocked.";
        if((option.equals("collect tears")||option.equals("collect-tears"))||option.equals("enter")&&target.contains("tears of guthix"))
            return "Tears of Guthix may raise a protected skill.";
        if((option.equals("cast")||option.startsWith("cast "))&&prayerSpell(option+" "+target))return "Prayer XP spell blocked.";
        if(actualAttack(c,e,option))return combatRisk(c,target);
        // Explicit cast on an actor can train Magic even with a melee weapon selected.
        if((type==MenuAction.WIDGET_TARGET_ON_NPC||type==MenuAction.WIDGET_TARGET_ON_PLAYER)&&option.startsWith("cast")){
            Widget selected=c.getSelectedWidget();
            if(selected==null||(selected.getId()>>>16)!=(InterfaceID.MagicSpellbook.UNIVERSE>>>16))
                return "Cannot verify the selected spell.";
            if(PRAYER_SPELLS.contains(selected.getId())||prayerSpell(target)||target.contains("reanimated "))return "Prayer XP spell or target blocked.";
            if(c.getVarbitValue(Varbits.DEFENSIVE_CASTING_MODE)!=0)return "Disable defensive autocast first.";
            if(c.getVarpValue(RETALIATE_VARP)!=1)return "Disable auto-retaliate before combat.";
            return passivePrayerRisk(c);
        }
        if(type==MenuAction.ITEM_USE_ON_GAME_OBJECT||type==MenuAction.WIDGET_TARGET_ON_GAME_OBJECT){
            Widget selected=c.getSelectedWidget();
            String source=selected==null?"":normalized(selected.getName());
            if(selected!=null&&selected.getItemId()>0){
                ItemComposition item=c.getItemDefinition(selected.getItemId());
                if(item!=null)source=normalized(item.getName());
            }
            if(ritual(target)&&(remains(target)||remains(source)))return "Offering monster remains for Prayer XP is blocked.";
        }
        if(option.startsWith("withdraw")||option.startsWith("deposit"))return "";
        int rewardItem=e.getItemId();
        if(FIXED_REWARDS.contains(rewardItem)&&Set.of("rub","read","use","claim").contains(option))return "Known or potentially fixed protected XP reward blocked.";
        if(e.isItemOp()){
            int itemId=e.getItemId(),op=e.getItemOp();
            if(itemId>0){
                ItemComposition item=c.getItemDefinition(itemId);
                String actual=option;
                if(item!=null){
                    String[] actions=item.getInventoryActions();
                    if(actions!=null&&op>=1&&op<=actions.length&&actions[op-1]!=null)actual=normalized(actions[op-1]);
                }
                if(XP_ACTIONS.contains(actual))return "Burying bones or scattering ashes is blocked.";
                if(FIXED_REWARDS.contains(itemId)&&(actual.equals("rub")||actual.equals("read")||actual.equals("use")||actual.equals("claim")))
                    return "Known or potentially fixed protected XP reward blocked.";
                // A weapon swap can change the active style while an attack is already in flight.
                if(actual.equals("wield")&&c.getLocalPlayer()!=null&&c.getLocalPlayer().getInteracting()!=null)
                    return "Stop interacting before wielding another weapon; recheck its combat style.";
            }
        }
        return "";
    }

    static String blockClick(Client c,MenuOptionClicked event){
        if(event.isConsumed())return "";
        String blocked=reason(c,event.getMenuEntry());
        if(!blocked.isEmpty())event.consume();
        return blocked;
    }
    static MenuEntry[] filter(Client c,MenuEntry[] entries){
        if(entries==null||entries.length==0)return entries;
        List<MenuEntry> safe=new ArrayList<>(entries.length);
        for(MenuEntry entry:entries)if(reason(c,entry).isEmpty())safe.add(entry);
        return safe.isEmpty()||safe.size()==entries.length?entries:safe.toArray(new MenuEntry[0]);
    }
}
