package net.runelite.client.plugins.microbot.kspvpaccountbuilder;

import java.util.Collections;
import java.util.List;
import java.util.Locale;
import net.runelite.api.*;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import static net.runelite.api.ItemID.COINS;

/** Observed bank widgets only. One withdrawal at a time; no text input or deposits. */
final class PvpBankAssistant
{
    private static final int BANK_NOTE_MODE=3958;
    private int pendingId=-1,previous,remainingTicks;
    private boolean manualAmount,failed,closeRequested;
    private volatile String status="";
    String status(){return status;}
    void reset(){pendingId=-1;previous=remainingTicks=0;manualAmount=failed=closeRequested=false;status="";}

    private static boolean visible(Widget w){return w!=null&&!w.isHidden();}
    private static int quantity(ItemContainer c,int id){return c==null?0:c.count(id);}
    private static int free(ItemContainer inv){
        if(inv==null)return 0;
        int occupied=0;for(Item item:inv.getItems())if(item!=null&&item.getId()>0&&item.getQuantity()>0)occupied++;
        return Math.max(0,28-occupied);
    }
    private static Widget bankRow(Client c,int itemId){
        Widget grid=c.getWidget(InterfaceID.Bankmain.ITEMS);
        if(!visible(grid)||grid.getDynamicChildren()==null)return null;
        for(Widget row:grid.getDynamicChildren())if(visible(row)&&row.getItemId()==itemId)return row;
        return null;
    }
    private static int op(Widget w,String action){
        if(!visible(w)||w.getActions()==null||action==null||action.isBlank())return -1;
        String[] actions=w.getActions();
        for(int i=0;i<Math.min(10,actions.length);i++)if(action.equalsIgnoreCase(actions[i]))return i;
        return -1;
    }
    private static void invoke(Client c,Widget w,int op){
        c.menuAction(w.getIndex(),w.getId(),op>=5?MenuAction.CC_OP_LOW_PRIORITY:MenuAction.CC_OP,
            op+1,w.getItemId(),w.getActions()[op],w.getName());
    }
    static String withdrawAction(int amount,int available,int configuredX,List<String> actions){
        if(amount<=0||available<=0)return "";
        if(amount>=available&&actions.contains("withdraw-all"))return "withdraw-all";
        if(amount==configuredX&&configuredX>0&&actions.contains("withdraw-"+configuredX))return "withdraw-"+configuredX;
        if(amount==10&&actions.contains("withdraw-10"))return "withdraw-10";
        if(amount==5&&actions.contains("withdraw-5"))return "withdraw-5";
        if(amount==1&&actions.contains("withdraw-1"))return "withdraw-1";
        if(actions.contains("withdraw-x"))return "withdraw-x"; // player enters the exact amount, never generic typing
        if(amount>=10&&actions.contains("withdraw-10"))return "withdraw-10";
        if(amount>=5&&actions.contains("withdraw-5"))return "withdraw-5";
        return actions.contains("withdraw-1")?"withdraw-1":"";
    }

    /** Returns true while an automatic bank task owns the open interface. */
    boolean tick(Client c,PvpProgress.Snapshot s,PvpBuildConfig config,PvpTask active,PvpTask next,boolean permitted){
        if(!permitted||s==null||!s.cash.bankLive||active==null||!active.id.equals("sprintbank")){reset();return false;}
        if(failed)return true;
        ItemContainer inv=c.getItemContainer(InventoryID.INVENTORY);
        ItemContainer bank=c.getItemContainer(InventoryID.BANK);
        if(inv==null||bank==null){status="Bank: waiting for current item containers";return true;}
        if(pendingId!=-1){
            if(quantity(inv,pendingId)>previous){pendingId=-1;manualAmount=false;status="Bank: withdrawal confirmed";return true;}
            if(--remainingTicks<=0){
                failed=true;status="Bank: withdrawal not confirmed; finish manually or reopen bank to retry.";
            }
            return true;
        }
        try {
            PvpTask goal=config.questGuide()?PvpQuestGuide.plannedQuest(s,config):null;
            PvpShoppingPlan plan=PvpShoppingPlan.recommend(s,config,goal);
            for(PvpShoppingPlan.Line line:plan.lines){
                if(!line.buy&&quantity(bank,line.id)>0){
                    return withdraw(c,inv,bank,line.id,line.quantity,line.name);
                }
            }
            if(next!=null&&next.id.equals("sprintstock")&&plan.cost>s.cash.carried&&s.cash.banked>0){
                long missing=Math.min(s.cash.banked,plan.cost-s.cash.carried);
                if(missing>0)return withdraw(c,inv,bank,COINS,(int)Math.min(Integer.MAX_VALUE,missing),"coins");
            }
            if(next!=null&&next.id.equals("sprintbank")){
                status="Bank: withdraw usable supplies listed in Shop, then close the bank.";return true;
            }
            // Only close a bank opened during an active automatic bank task.
            if(!closeRequested){
                closeRequested=true;
                Widget frame=c.getWidget(InterfaceID.Bankmain.FRAME);
                Widget close=frame==null?null:frame.getChild(11);
                int operation=op(close,"Close");
                if(operation>=0){invoke(c,close,operation);status="Bank: supplies checked, closing";return true;}
            }
            status="Bank: finished; close the bank to continue.";return true;
        }catch(RuntimeException|LinkageError ex){failed=true;status="Bank: action unavailable; finish manually.";return true;}
    }

    private boolean withdraw(Client c,ItemContainer inv,ItemContainer bank,int id,int requested,String name){
        int available=quantity(bank,id);
        int amount=Math.min(requested,available);
        if(id!=COINS&&c.getVarbitValue(BANK_NOTE_MODE)!=0){status="Bank: select Withdraw as item, not note.";return true;}
        ItemComposition item=c.getItemDefinition(id);
        if(item==null){failed=true;status="Bank: cannot verify "+name+"; withdraw manually.";return true;}
        if(!item.isStackable())amount=Math.min(amount,free(inv));
        else if(quantity(inv,id)==0&&free(inv)==0)amount=0;
        if(amount<=0){failed=true;status="Bank: inventory full; make space manually.";return true;}
        Widget row=bankRow(c,id);
        if(row==null||row.getActions()==null){failed=true;status="Bank: withdraw "+amount+" "+name+" manually (row not visible).";return true;}
        List<String> actions=new java.util.ArrayList<>();
        Collections.addAll(actions,row.getActions());
        actions.replaceAll(a->a==null?"":a.toLowerCase(Locale.ROOT));
        String action=withdrawAction(amount,available,c.getVarbitValue(3960),actions);
        int operation=op(row,action);
        if(operation<0){failed=true;status="Bank: withdraw "+amount+" "+name+" manually.";return true;}
        pendingId=id;previous=quantity(inv,id);manualAmount=action.equals("withdraw-x");remainingTicks=manualAmount?60:8;
        status=manualAmount?"Bank: enter "+amount+" for "+name+" in the amount prompt.":"Bank: withdrawing "+name+"; waiting for confirmation.";
        invoke(c,row,operation);
        return true;
    }
}
