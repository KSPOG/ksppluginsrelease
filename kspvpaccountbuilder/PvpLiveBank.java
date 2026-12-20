package net.runelite.client.plugins.microbot.kspvpaccountbuilder;

import java.util.HashMap;
import java.util.Map;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import static net.runelite.api.ItemID.COINS;

/** One authoritative live bank snapshot per authenticated profile; never add a mirror to it. */
final class PvpLiveBank
{
    private String profile;
    private Map<Integer,Integer> items;
    void reset(){profile=null;items=null;}
    static Map<Integer,Integer> read(ItemContainer container){
        if(container==null||container.getItems()==null)return null;
        Map<Integer,Integer> counts=new HashMap<>();
        for(Item item:container.getItems())if(item!=null&&item.getId()>0&&item.getQuantity()>0)
            counts.merge(item.getId(),item.getQuantity(),(a,b)->(int)Math.min(Integer.MAX_VALUE,(long)a+b));
        return Map.copyOf(counts);
    }
    boolean capture(String key,ItemContainer container){
        Map<Integer,Integer> latest=read(container);
        if(key==null||key.isBlank()||latest==null)return false;
        profile=key;items=latest;return true;
    }
    PvpCashBalance balance(String key,long carried,Map<Integer,Integer> stock,boolean live){
        if(key==null||!key.equals(profile)||items==null)return null;
        stock.clear();stock.putAll(items);long coins=stock.getOrDefault(COINS,0);stock.remove(COINS);
        return new PvpCashBalance(carried,coins,true,live);
    }
}
