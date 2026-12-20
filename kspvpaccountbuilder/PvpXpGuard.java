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
    // These are known choice-based or fixed allowed-skill rewards. Unreviewed lamps/tomes fail closed.
    private static final Set<Integer> SAFE_REWARDS=Set.of(LAMP,BOOK_OF_KNOWLEDGE,ANTIQUE_LAMP_23072,
        ANTIQUE_LAMP_21262,ANTIQUE_LAMP_23082,ANTIQUE_LAMP_13145,ANTIQUE_LAMP_13146,
        ANTIQUE_LAMP_13147,ANTIQUE_LAMP_13148,MAGIC_LAMP_STRENGTH,MAGIC_LAMP_MAGIC);
    private static final Set<Integer> PASSIVE_PRAYER=Set.of(BONECRUSHER,ASH_SANCTIFIER,ECTOPLASMATOR,BONECRUSHER_NECKLACE);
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
    static final int RETALIATE_VARP=172;
    private static final Set<String> XP_ACTIONS=Set.of("bury","scatter","scatter ashes","bury bones","offer bones","sacrifice bones","sacrifice bone shards");
    private static final List<String> RITUALS=List.of("altar","ectofuntus","libation bowl","bone burner","bone grinder","funeral pyre","sacred bone","sacrificial shrine","chaos temple","sacrifice","blessed bone shards","libation");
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
                if(defensive==1)return "DEFENSIVE_CASTING";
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
            if(index==5)return "DEFENSIVE_CASTING";
            EnumComposition styles=c.getEnum(enumeration);
            int[] values=styles==null?null:styles.getIntVals();
            if(values==null||index>=values.length||values[index]<=0)return "";
            StructComposition struct=c.getStructComposition(values[index]);
            String style=struct==null?"":normalized(struct.getStringValue(1407)).toUpperCase(Locale.ROOT).replace(' ','_');
            return style;
        }catch(RuntimeException|LinkageError ex){return "";}
    }

    static boolean safeStyle(String style){return style!=null&&SAFE_STYLES.contains(style.toUpperCase(Locale.ROOT));}

    static String passivePrayerRisk(Client c){
        try {
            ItemContainer inventory=c.getItemContainer(InventoryID.INVENTORY);
            ItemContainer equipment=c.getItemContainer(InventoryID.EQUIPMENT);
            if(inventory==null||equipment==null)return "Wait for inventory and equipment to load.";
            for(int id:PASSIVE_PRAYER)if(inventory.contains(id)||equipment.contains(id))
                return "Bank passive Prayer XP equipment before combat.";
            return "";
        }catch(RuntimeException|LinkageError ex){return "Cannot verify passive Prayer XP equipment.";}
    }

    static boolean retaliationOn(Client c){return c.getVarpValue(RETALIATE_VARP)!=1;}

    static String combatRisk(Client c,String target,boolean allowSafeRetaliate){
        String style=currentStyle(c);
        if(!safeStyle(style))return style.isEmpty()?"Unknown combat style; select a verified Strength, Ranged or Magic style."
            :"Unsafe combat style: "+style.replace('_',' ')+". Select Strength, Ranged or normal Magic.";
        if(!allowSafeRetaliate&&retaliationOn(c))return "Disable auto-retaliate before combat.";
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
    private static boolean rewardConfirm(String option,String target,Widget widget){
        boolean verified=false;
        List<String> candidates=new ArrayList<>();
        candidates.add(option);candidates.add(target);
        if(widget!=null){
            candidates.add(widget.getText());candidates.add(widget.getName());
            String[] actions=widget.getActions();if(actions!=null)for(String action:actions)candidates.add(action);
        }
        for(String candidate:candidates){
            String value=normalized(candidate);
            if(!value.startsWith("confirm: "))continue;
            if(!Set.of("confirm: strength","confirm: ranged","confirm: magic").contains(value))return false;
            verified=true;
        }
        return verified;
    }

    private static boolean prayerAction(String action){
        if(XP_ACTIONS.contains(action))return true;
        return action.startsWith("bury ")||action.startsWith("bury-")||action.startsWith("scatter ")||action.startsWith("scatter-");
    }

    private static boolean rewardAction(String action){
        return Set.of("rub","read","use","claim","redeem","consume","open").contains(action);
    }

    private static boolean rewardLike(String name){
        if(name.contains("oil lamp")||name.contains("lantern")||name.contains("tome of fire")
            ||name.contains("tome of water")||name.contains("tome of earth"))return false;
        return name.contains("lamp")||name.contains("tome of experience")||name.contains("experience tome")
            ||name.contains("book of knowledge")||name.contains("experience reward")||name.endsWith(" xp");
    }

    static boolean unsafeRewardItem(int itemId,String name,String action){
        if(!rewardAction(normalized(action)))return false;
        if(FIXED_REWARDS.contains(itemId))return true;
        return !SAFE_REWARDS.contains(itemId)&&rewardLike(normalized(name));
    }

    /** Explicit dialogue reward choices only; generic quest completion is not inferred. */
    static boolean protectedRewardText(String value){
        String s=normalized(value).replaceAll("\\s+"," ");
        if(s.isEmpty()||s.startsWith("no,")||s.startsWith("don't ")||s.startsWith("do not "))return false;
        for(String skill:List.of("attack","defence","defense","prayer","hitpoints")){
            if(s.contains(skill+" experience")||s.contains(skill+" xp")||s.contains("experience in "+skill)
                ||s.contains("xp in "+skill)||s.equals("train "+skill)||s.equals("train my "+skill))return true;
        }
        return s.equals("attack and defence")||s.equals("strength and stamina"); // Daero's training choices
    }

    private static String dialogueRisk(MenuEntry e){
        Widget w=e.getWidget();
        Widget choice=w==null||e.getParam0()<0?null:w.getChild(e.getParam0());
        for(String candidate:new String[]{e.getOption(),e.getTarget(),w==null?null:w.getText(),choice==null?null:choice.getText()})
            if(protectedRewardText(candidate))return "This dialogue explicitly offers protected or direct Hitpoints XP.";
        return "";
    }

    private static boolean inCombat(Client c){
        return c.getLocalPlayer()!=null&&c.getLocalPlayer().getInteracting()!=null;
    }

    private static String selectedName(Client c){
        Widget selected=c.getSelectedWidget();
        if(selected==null)return "";
        if(selected.getItemId()>0){
            ItemComposition item=c.getItemDefinition(selected.getItemId());
            if(item!=null)return normalized(item.getName());
        }
        return normalized(selected.getName());
    }

    private static int weaponId(Client c){
        ItemContainer equipment=c.getItemContainer(InventoryID.EQUIPMENT);
        Item weapon=equipment==null?null:equipment.getItem(EquipmentInventorySlot.WEAPON.getSlotIdx());
        return weapon==null?-1:weapon.getId();
    }

    private static boolean weaponChange(Client c,MenuEntry e,String action,ItemComposition item){
        if(action.equals("wield")||action.equals("unwield")||action.equals("withdraw-and-wield"))return true;
        if(action.equals("remove"))return e.getParam1()==InterfaceID.Wornitems.SLOT3
            ||e.getItemId()>0&&e.getItemId()==weaponId(c);
        if(action.equals("equip")||action.equals("wear")||action.startsWith("withdraw-and-equip")||action.startsWith("withdraw-and-wear")){
            if(item==null)return action.equals("equip")||action.startsWith("withdraw-and-equip");
            String[] actions=item.getInventoryActions();
            if(actions!=null)for(String a:actions)if(normalized(a).equals("wield"))return true;
        }
        return false;
    }

    private static boolean targetAction(MenuAction type){
        return type==MenuAction.WIDGET_TARGET_ON_NPC||type==MenuAction.WIDGET_TARGET_ON_PLAYER
            ||type==MenuAction.WIDGET_TARGET_ON_GAME_OBJECT||type==MenuAction.WIDGET_TARGET_ON_GROUND_ITEM
            ||type==MenuAction.WIDGET_TARGET_ON_WIDGET||type==MenuAction.WIDGET_USE_ON_ITEM;
    }

    private static String reasonUnchecked(Client c,MenuEntry e,boolean allowSafeRetaliate){
        if(e==null||e.getType()==null)return "";
        String option=normalized(e.getOption()),target=normalized(e.getTarget());
        MenuAction type=e.getType();int id=e.getParam1();
        if(type==MenuAction.WALK||type==MenuAction.CANCEL||type==MenuAction.WIDGET_CLOSE
            ||type==MenuAction.EXAMINE_NPC||type==MenuAction.EXAMINE_OBJECT||type==MenuAction.EXAMINE_ITEM
            ||type==MenuAction.EXAMINE_ITEM_GROUND||option.equals("examine"))return "";
        if(widgetOp(type)){
            if(DEFENSIVE_AUTOCAST.contains(id))return "Defensive autocast would train Defence.";
            for(int i=0;i<STYLE_WIDGETS.length;i++)for(int widget:STYLE_WIDGETS[i])if(id==widget&&!safeStyle(styleAt(c,i)))
                return "This combat style trains a protected skill or is unverified.";
            if(RETALIATE.contains(id)&&!retaliationOn(c)){
                if(!allowSafeRetaliate)return "Auto-retaliate is disabled by XP Guard settings.";
                String risk=combatRisk(c,"",true);
                if(!risk.isEmpty())return "Cannot enable auto-retaliate: "+risk;
            }
            // Switching auto-retaliate off is always allowed.
            if(RETALIATE.contains(id))return "";
            if(PRAYER_SPELLS.contains(id))return "This spell can award Prayer XP.";
            if(REWARD_OPTIONS.contains(id))return "XP rewards are restricted to Strength, Ranged and Magic.";
            if(id==InterfaceID.Xpreward.CONFIRM&&!rewardConfirm(e.getOption(),e.getTarget(),e.getWidget()))
                return "Cannot verify a Strength, Ranged or Magic XP reward.";
            if(id==InterfaceID.CombatInterface.SPECIAL_ATTACK||id==InterfaceID.CombatInterface.SPECIAL_ATTACK_MAINHAND
                ||id==InterfaceID.CombatInterface.SPECIAL_ATTACK_OFFHAND||option.equals("use special attack")||option.equals("toggle special attack"))
                return combatRisk(c,target,allowSafeRetaliate);
            if(id==InterfaceID.Chatmenu.OPTIONS){String risk=dialogueRisk(e);if(!risk.isEmpty())return risk;}
        }
        if(prayerAction(option))return "This action can award Prayer XP.";
        if((option.startsWith("offer")||option.startsWith("sacrifice")||option.equals("worship")||option.startsWith("cremate"))
            &&(ritual(target)||remains(target)))return "Prayer offering blocked.";
        if(option.equals("collect tears")||option.equals("collect-tears")||option.equals("enter")&&target.contains("tears of guthix"))
            return "Tears of Guthix may raise a protected skill.";
        if((option.equals("cast")||option.startsWith("cast "))&&prayerSpell(option+" "+target))return "Prayer XP spell blocked.";
        if(actualAttack(c,e,option)){
            NPC npc=isNpcOp(type)?e.getNpc():null;
            return combatRisk(c,npc!=null&&npc.getName()!=null?npc.getName():target,allowSafeRetaliate);
        }
        if(targetAction(type)){
            Widget selected=c.getSelectedWidget();
            boolean spell=selected!=null&&(selected.getId()>>>16)==(InterfaceID.MagicSpellbook.UNIVERSE>>>16);
            if(spell&&(PRAYER_SPELLS.contains(selected.getId())||prayerSpell(selectedName(c)+" "+target)))return "Prayer XP spell blocked.";
            if((type==MenuAction.WIDGET_TARGET_ON_NPC||type==MenuAction.WIDGET_TARGET_ON_PLAYER)&&(spell||option.startsWith("cast"))){
                if(!spell)return "Cannot verify the selected spell.";
                if(target.contains("reanimated "))return "Reanimated enemies can grant Prayer XP.";
                if(c.getVarbitValue(Varbits.DEFENSIVE_CASTING_MODE)!=0)return "Disable defensive autocast first.";
                if(retaliationOn(c)&&(!allowSafeRetaliate||!safeStyle(currentStyle(c))))return "Disable unsafe auto-retaliate before casting.";
                return passivePrayerRisk(c);
            }
        }
        if(type==MenuAction.ITEM_USE_ON_GAME_OBJECT||type==MenuAction.WIDGET_TARGET_ON_GAME_OBJECT
            ||type==MenuAction.ITEM_USE_ON_NPC||type==MenuAction.WIDGET_TARGET_ON_NPC
            ||type==MenuAction.WIDGET_TARGET_ON_WIDGET||type==MenuAction.ITEM_USE_ON_ITEM||type==MenuAction.WIDGET_USE_ON_ITEM){
            if(ritual(target)&&(remains(target)||remains(selectedName(c))))return "Offering remains for Prayer XP is blocked.";
        }
        // Item metadata protects against menu-entry swapping / renamed actions. Do not interpret
        // bank deposit or withdrawal options as inventory actions (their indices are different).
        int itemId=e.getItemId();
        if(itemId<=0&&option.equals("take")&&type.getId()>=MenuAction.GROUND_ITEM_FIRST_OPTION.getId()
            &&type.getId()<=MenuAction.GROUND_ITEM_FIFTH_OPTION.getId())itemId=e.getIdentifier();
        ItemComposition item=itemId>0?c.getItemDefinition(itemId):null;
        String name=item==null||item.getName()==null?target:normalized(item.getName());
        String action=option;
        boolean bankOperation=option.startsWith("withdraw")||option.startsWith("deposit");
        if(!bankOperation&&e.isItemOp()&&item!=null){
            String[] actions=item.getInventoryActions();int op=e.getItemOp();
            if(actions!=null&&op>=1&&op<=actions.length&&actions[op-1]!=null)action=normalized(actions[op-1]);
        }
        if(prayerAction(action))return "Burying bones or scattering ashes is blocked.";
        if(!bankOperation&&(unsafeRewardItem(itemId,name,option)||unsafeRewardItem(itemId,name,action)))
            return "Unverified or protected XP reward item blocked.";
        if((weaponChange(c,e,option,item)||weaponChange(c,e,action,item))&&(retaliationOn(c)||inCombat(c)))
            return "Stop combat and turn off auto-retaliate before changing weapons; recheck the new style.";
        if(PASSIVE_PRAYER.contains(itemId)&&(retaliationOn(c)||inCombat(c))
            &&(option.equals("take")||option.startsWith("withdraw")||Set.of("wield","wear","equip","activate").contains(option)))
            return "Turn off auto-retaliate and stop combat before acquiring passive Prayer XP equipment.";
        return "";
    }

    static String reason(Client c,MenuEntry e,boolean allowSafeRetaliate){
        try{return reasonUnchecked(c,e,allowSafeRetaliate);}
        catch(RuntimeException|LinkageError failure){
            // Unavailable item/weapon metadata cannot turn a recognizable dangerous operation into
            // a permitted click. Unrelated menu operations remain usable while loading.
            if(e==null)return "";
            String option=normalized(e.getOption()),target=normalized(e.getTarget());
            int id=e.getParam1();
            if(option.equals("attack")||prayerAction(option)||option.startsWith("cast")||option.startsWith("offer")
                ||option.startsWith("sacrifice")||option.equals("worship")||option.equals("cremate")
                ||option.equals("wield")||option.equals("unwield")||option.equals("equip")||option.equals("remove")
                ||option.equals("use special attack")||option.equals("toggle special attack")
                ||FIXED_REWARDS.contains(e.getItemId())||PASSIVE_PRAYER.contains(e.getItemId())
                ||rewardLike(target)&&rewardAction(option)||id==InterfaceID.Chatmenu.OPTIONS&&(protectedRewardText(option)||protectedRewardText(target))
                ||DEFENSIVE_AUTOCAST.contains(id)||RETALIATE.contains(id)
                ||REWARD_OPTIONS.contains(id)||id==InterfaceID.Xpreward.CONFIRM||PRAYER_SPELLS.contains(id))return "Cannot verify protected XP safety.";
            for(int[] widgets:STYLE_WIDGETS)for(int widget:widgets)if(widget==id)return "Cannot verify combat style.";
            return "";
        }
    }
    static String reason(Client c,MenuEntry e){return reason(c,e,true);}
    static String blockClick(Client c,MenuOptionClicked event,boolean allowSafeRetaliate){
        if(event.isConsumed())return "";
        String blocked=reason(c,event.getMenuEntry(),allowSafeRetaliate);
        if(!blocked.isEmpty())event.consume();
        return blocked;
    }
    static String blockClick(Client c,MenuOptionClicked event){return blockClick(c,event,true);}
    static MenuEntry[] filter(Client c,MenuEntry[] entries,boolean allowSafeRetaliate){
        if(entries==null||entries.length==0)return entries;
        List<MenuEntry> safe=new ArrayList<>(entries.length);
        for(MenuEntry entry:entries)if(reason(c,entry,allowSafeRetaliate).isEmpty())safe.add(entry);
        return safe.size()==entries.length?entries:safe.toArray(new MenuEntry[0]);
    }
    static MenuEntry[] filter(Client c,MenuEntry[] entries){return filter(c,entries,true);}
}
