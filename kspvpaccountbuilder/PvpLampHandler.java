package net.runelite.client.plugins.microbot.kspvpaccountbuilder;

import java.util.List;
import java.util.Locale;
import net.runelite.api.*;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetInfo;
import static net.runelite.api.ItemID.*;
import static net.runelite.api.Skill.*;

/** Only proven selectable XP rewards; never confirms a generic or protected skill action. */
final class PvpLampHandler
{
    private static final int TIMEOUT=10;
    private int source=-1, waiting, failedItem=-1, failedCount, confirmedXp, sourceCount;
    private Skill selected;
    private boolean confirmationSent, selectionSent;
    private volatile String status="XP lamps: ready";

    String status(){return status;}

    void reset()
    {
        source=-1;waiting=0;selected=null;confirmationSent=false;selectionSent=false;
        failedItem=-1;failedCount=0;status="XP lamps: ready";
    }

    static boolean allowedSkill(Skill skill){return skill==STRENGTH||skill==RANGED||skill==MAGIC;}

    // Explicit choice-based inventory reward IDs. Fixed-skill lamps and unknown variants are excluded.
    static int rewardXp(int id,int level)
    {
        switch(id) {
            case LAMP:return level*10;
            case BOOK_OF_KNOWLEDGE:return level*15;
            case ANTIQUE_LAMP_23072:return 300; // X Marks the Spot
            case ANTIQUE_LAMP_21262:return 500; // Client of Kourend
            case ANTIQUE_LAMP_23082:return level>=40?10000:0;
            case ANTIQUE_LAMP_13145:return level>=30?2500:0;
            case ANTIQUE_LAMP_13146:return level>=40?7500:0;
            case ANTIQUE_LAMP_13147:return level>=50?15000:0;
            case ANTIQUE_LAMP_13148:return level>=70?50000:0;
            default:return 0;
        }
    }

    static boolean knownItem(int id){return rewardXp(id,99)>0;}
    static String openAction(int id){return id==BOOK_OF_KNOWLEDGE?"Read":"Rub";}

    static boolean eligible(PvpProgress.Snapshot s,PvpBuildConfig c,Skill skill,int id)
    {
        if(s==null||!s.guard.isEmpty()||!allowedSkill(skill)||s.level(skill)<1)return false;
        boolean sprint=PvpSprintPolicy.active(c);
        if(sprint&&skill==MAGIC)return false;
        if(s.level(skill)>=PvpProgress.target(skill,c))return false;
        int xp=rewardXp(id,s.level(skill));
        // Unknown/opened-by-user lamps are safe to select in sprint only when the game exposes
        // the exact allowed option and confirmation; no unknown reward is applied in capped mode.
        if(xp<=0)return id==-1&&sprint;
        if(sprint)return true;
        if(PvpProgress.projectedLevel(s,skill,xp)>PvpProgress.target(skill,c))return false;
        int combat=Experience.getCombatLevel(s.level(ATTACK),
            PvpProgress.projectedLevel(s,STRENGTH,skill==STRENGTH?xp:0),s.level(DEFENCE),s.level(HITPOINTS),
            PvpProgress.projectedLevel(s,MAGIC,skill==MAGIC?xp:0),
            PvpProgress.projectedLevel(s,RANGED,skill==RANGED?xp:0),s.level(PRAYER));
        return combat<=PvpProgress.combatCap(c);
    }

    static List<Skill> priorities(PvpProgress.Snapshot s)
    {
        return PvpSprintPolicy.nextSkill(s)==RANGED?List.of(RANGED,STRENGTH,MAGIC):List.of(STRENGTH,RANGED,MAGIC);
    }

    static int skillWidget(Skill skill)
    {
        if(skill==STRENGTH)return InterfaceID.Xpreward.STRENGTH;
        if(skill==RANGED)return InterfaceID.Xpreward.RANGED;
        if(skill==MAGIC)return InterfaceID.Xpreward.MAGIC;
        return -1;
    }

    private static String normal(String s)
    {
        return s==null?"":s.replaceAll("<[^>]*>","").strip().toLowerCase(Locale.ROOT);
    }

    static boolean exactConfirm(String action,Skill skill)
    {
        return allowedSkill(skill)&&normal(action).equals("confirm: "+normal(skill.getName()));
    }

    private static boolean visible(Widget w){return w!=null&&!w.isHidden();}
    static boolean rewardOpen(Client c){return visible(c.getWidget(InterfaceID.Xpreward.UNIVERSE));}

    private static final class Operation
    {
        final Widget widget;final int index;final String action;
        Operation(Widget widget,int index,String action){this.widget=widget;this.index=index;this.action=action;}
        void click(Client client) {
            client.menuAction(widget.getIndex(),widget.getId(),index>=5?MenuAction.CC_OP_LOW_PRIORITY:MenuAction.CC_OP,
                index+1,widget.getItemId(),action,widget.getName());
        }
    }

    private static Operation option(Widget w,int parentId,Skill skill,boolean confirm,int depth)
    {
        if(!visible(w)||w.getId()!=parentId||depth>3)return null;
        String[] actions=w.getActions();
        String name=normal(skill.getName());
        if(actions!=null)for(int i=0;i<Math.min(actions.length,10);i++) {
            String action=actions[i],a=normal(action);
            if(confirm?exactConfirm(action,skill)
                ||("confirm".equals(a)&&(exactConfirm(w.getText(),skill)||exactConfirm(w.getName(),skill)))
                :a.equals(name)||a.equals("select "+name)||a.equals("select: "+name)||a.equals("choose "+name)||a.equals("choose: "+name)||a.equals("train "+name)||a.equals("select")||a.equals("choose"))
                return new Operation(w,i,action);
        }
        Widget[] children=w.getDynamicChildren();
        if(children!=null)for(Widget child:children) {
            Operation op=option(child,parentId,skill,confirm,depth+1);
            if(op!=null)return op;
        }
        return null;
    }

    private void clearDialog()
    {
        source=-1;waiting=0;selected=null;confirmationSent=false;selectionSent=false;
    }

    /** True means a lamp interaction owns this tick; route and trainer must not issue another action. */
    boolean tick(Client c,PvpProgress.Snapshot s,PvpBuildConfig config,String safety,
        boolean travelling,boolean training,boolean otherInterface)
    {
        boolean open=rewardOpen(c);
        if(!config.autoAdvance()||!config.autoXpLamps()){reset();status="XP lamps: paused";return open;}
        if(s==null||!safety.isEmpty())return open;
        try {
            if(open) {
                if(travelling)return true;
                if(confirmationSent){status=++waiting<TIMEOUT?"XP lamps: waiting for reward confirmation":"XP lamp: confirmation still open; finish manually";return true;}
                if(selectionSent) {
                    if(!eligible(s,config,selected,source)){
                        status="XP lamp: reward no longer eligible; finish manually";return true;
                    }
                    int id=InterfaceID.Xpreward.CONFIRM;
                    Operation confirm=option(c.getWidget(id),id,selected,true,0);
                    if(confirm!=null) {
                        confirmedXp=s.xp.getOrDefault(selected,0);
                        confirm.click(c);confirmationSent=true;waiting=0;status="XP lamp: confirming "+selected.getName();
                    } else if(++waiting>=TIMEOUT)status="XP lamp: exact confirmation unavailable; finish manually";
                    return true;
                }
                for(Skill skill:priorities(s)) {
                    if(!eligible(s,config,skill,source))continue;
                    int id=skillWidget(skill);
                    // If the exact confirmation already names this allowed skill, it is safe to confirm.
                    Operation existing=option(c.getWidget(InterfaceID.Xpreward.CONFIRM),InterfaceID.Xpreward.CONFIRM,skill,true,0);
                    if(existing!=null) {
                        confirmedXp=s.xp.getOrDefault(skill,0);
                        existing.click(c);selected=skill;confirmationSent=true;waiting=0;status="XP lamp: confirming "+skill.getName();return true;
                    }
                    Operation choose=option(c.getWidget(id),id,skill,false,0);
                    if(choose!=null) {
                        choose.click(c);selected=skill;selectionSent=true;waiting=0;
                        status="XP lamp: selecting "+skill.getName();return true;
                    }
                }
                status="XP lamp: no verified eligible skill option; finish manually";return true;
            }
            if(confirmationSent) {
                ItemContainer inv=c.getItemContainer(InventoryID.INVENTORY);
                boolean consumed=source!=-1&&inv!=null&&inv.count(source)<sourceCount;
                boolean gained=selected!=null&&s.xp.getOrDefault(selected,0)>confirmedXp;
                if(!gained&&!consumed&&++waiting<3)return true;
                status=gained?"XP lamp: "+selected.getName()+" XP increased":"XP lamp: reward interface closed; verify result";
                if(source!=-1&&!consumed){failedItem=source;failedCount=inv==null?0:inv.count(source);}
                clearDialog();return true; // Observe the result before opening another reward.
            } else if(selectionSent) {
                ItemContainer inv=c.getItemContainer(InventoryID.INVENTORY);
                if(source!=-1){failedItem=source;failedCount=inv==null?0:inv.count(source);}
                status="XP lamp: interface closed before confirmation";clearDialog();return false;
            } else if(source!=-1) {
                if(++waiting<TIMEOUT)return true;
                failedItem=source;
                ItemContainer inv=c.getItemContainer(InventoryID.INVENTORY);
                failedCount=inv==null?0:inv.count(source);
                clearDialog();status="XP lamp: selection interface did not open; use manually";
            }
            if(travelling||training||otherInterface||c.getLocalPlayer()==null||c.getLocalPlayer().getInteracting()!=null)return false;
            ItemContainer inventory=c.getItemContainer(InventoryID.INVENTORY);
            Widget root=c.getWidget(WidgetInfo.INVENTORY);
            if(inventory==null)return false;
            Item[] items=inventory.getItems();
            if(!visible(root)) {
                for(Item item:items)if(item!=null&&knownItem(item.getId())
                    &&priorities(s).stream().anyMatch(skill->eligible(s,config,skill,item.getId()))) {
                    status="XP lamp available — open inventory tab";break;
                }
                return false;
            }
            for(int i=0;i<items.length;i++) {
                Item item=items[i];
                if(item==null||!knownItem(item.getId())||item.getQuantity()<=0)continue;
                int id=item.getId();
                if(id==failedItem&&inventory.count(id)==failedCount)continue;
                if(priorities(s).stream().noneMatch(skill->eligible(s,config,skill,id)))continue;
                Widget child=root.getChild(i);
                if(!visible(child)||child.getItemId()!=id)continue;
                String[] actions=child.getActions();
                int action=PvpCrabTrainer.actionIndex(actions,openAction(id),5);
                if(action<0)continue;
                c.menuAction(i,root.getId(),MenuAction.CC_OP,action+1,id,actions[action],c.getItemDefinition(id).getName());
                source=id;sourceCount=inventory.count(id);waiting=0;status="XP lamp: opening "+c.getItemDefinition(id).getName();
                return true;
            }
            return false;
        } catch(RuntimeException ex) {
            status="XP lamp: stopped ("+ex.getClass().getSimpleName()+")";
            if(open){selectionSent=true;selected=null;return true;}
            clearDialog();return false;
        }
    }
}
