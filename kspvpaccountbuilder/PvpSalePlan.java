package net.runelite.client.plugins.microbot.kspvpaccountbuilder;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.runelite.api.Client;
import net.runelite.api.ItemComposition;
import static net.runelite.api.ItemID.*;

/** Candidate sales only: never treats item value as cash, submits offers or withdraws items. */
final class PvpSalePlan {
    static final PvpSalePlan UNKNOWN=new PvpSalePlan(List.of(),false);
    private static final Set<Integer> DROPS=Set.of(COWHIDE,FEATHER,BONES,RAW_CHICKEN,RAW_BEEF);
    final List<Sale> candidates;
    final long estimatedGross;
    final boolean known;
    static final class Sale {
        final int id,carried,banked;
        final String name;
        final long unitPrice;
        Sale(int id,String name,int carried,int banked,long unitPrice){
            this.id=id;this.name=name;this.carried=carried;this.banked=banked;this.unitPrice=unitPrice;
        }
        long value(){long qty=(long)carried+banked;return unitPrice>Long.MAX_VALUE/Math.max(1,qty)?Long.MAX_VALUE:qty*unitPrice;}
    }
    PvpSalePlan(List<Sale> entries,boolean known){
        ArrayList<Sale> sorted=new ArrayList<>(entries);
        sorted.sort(Comparator.comparingLong(Sale::value).reversed().thenComparing(s->s.name));
        candidates=List.copyOf(sorted);this.known=known;
        long value=0;for(Sale s:candidates)value=Long.MAX_VALUE-value<s.value()?Long.MAX_VALUE:value+s.value();
        estimatedGross=value;
    }
    static boolean eligible(int id,boolean exchangeTradeable,String[] actions,Set<Integer> equipped){
        if(id<=0||id==COINS||!exchangeTradeable||equipped.contains(id))return false;
        if(DROPS.contains(id))return true;
        if(PvpShoppingPlan.STOCK_IDS.contains(id))return false;
        if(actions!=null)for(String a:actions)if(a!=null&&Set.of("Wield","Wear","Equip","Eat","Drink","Bury","Scatter","Rub").contains(a))return false;
        return true;
    }
    static PvpSalePlan inspect(Client client,Map<Integer,Integer> inventory,Map<Integer,Integer> bank,Set<Integer> equipped,Map<Integer,Long> prices){
        Set<Integer> ids=new HashSet<>(inventory.keySet());ids.addAll(bank.keySet());
        List<Sale> sales=new ArrayList<>();
        for(int id:ids){
            long price=prices.getOrDefault(id,0L);if(price<=0)continue;
            try{
                ItemComposition info=client.getItemDefinition(id);
                if(info==null||!eligible(id,info.isGeTradeable(),info.getInventoryActions(),equipped))continue;
                int a=inventory.getOrDefault(id,0),b=bank.getOrDefault(id,0);
                if(a>0||b>0)sales.add(new Sale(id,info.getName(),a,b,price));
            }catch(RuntimeException|LinkageError ignored){/* no sale suggestion from unverifiable definition */}
        }
        return new PvpSalePlan(sales,true);
    }
    String details(){
        if(!known)return "Waiting for tradeable item data.";
        if(candidates.isEmpty())return "No verified sale candidates in known stock.";
        StringBuilder text=new StringBuilder("Possible sales (review first)\nEstimated gross: ").append(PvpShoppingPlan.gp(estimatedGross));
        for(Sale s:candidates.subList(0,Math.min(25,candidates.size())))text.append("\n\nSELL? ").append(s.name)
            .append("\n  Inventory ").append(s.carried).append(" · Bank ").append(s.banked)
            .append("\n  Est. ").append(PvpShoppingPlan.gp(s.value()));
        if(candidates.size()>25)text.append("\n\n").append(candidates.size()-25).append(" further candidates omitted.");
        return text.append("\n\nDo not sell items required by a quest or setup. Check GE restrictions, actual offers and tax. Sale estimates do not count as GP until coins arrive.").toString();
    }
}
