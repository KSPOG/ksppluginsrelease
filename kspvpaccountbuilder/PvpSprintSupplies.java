package net.runelite.client.plugins.microbot.kspvpaccountbuilder;

import java.util.Map;
import java.util.Set;
import static net.runelite.api.ItemID.*;

/** A carried-supply view, including equipped gear; budget supplied separately from bank and inventory coins. */
final class PvpSprintSupplies
{
    static final PvpSprintSupplies UNKNOWN=new PvpSprintSupplies(Map.of(),Map.of(),false);
    private final Map<Integer,Integer> items;
    private final Map<Integer,Long> prices;
    final boolean known;

    static final int[] DARTS={IRON_DART,STEEL_DART,MITHRIL_DART,ADAMANT_DART,RUNE_DART,AMETHYST_DART,DRAGON_DART};
    static final int[] DART_LEVELS={1,5,20,30,40,50,60};
    static final String[] DART_NAMES={"Iron darts","Steel darts","Mithril darts","Adamant darts","Rune darts","Amethyst darts","Dragon darts"};
    static final Set<Integer> FOOD=Set.of(SHRIMPS,COOKED_CHICKEN,COOKED_MEAT,BREAD,CAKE,CAKE_24549,TROUT,SALMON,TUNA,LOBSTER);

    PvpSprintSupplies(Map<Integer,Integer> items,Map<Integer,Long> prices,boolean known)
    {
        this.items=Map.copyOf(items);this.prices=Map.copyOf(prices);this.known=known;
    }
    int quantity(int id) {return items.getOrDefault(id,0);}
    boolean owns(int id) {return quantity(id)>0;}
    long price(int id) {return prices.getOrDefault(id,0L);}

    boolean hasFood()
    {
        return FOOD.stream().anyMatch(this::owns);
    }

    int rangedShots(int level)
    {
        int count=quantity(BRONZE_DART);
        for(int i=0;i<DARTS.length;i++) if(level>=DART_LEVELS[i]) count=saturatingAdd(count,quantity(DARTS[i]));
        if(owns(TRAINING_SHORTBOW))count=saturatingAdd(count,quantity(TRAINING_ARROWS));
        if(owns(SHORTBOW)||level>=5&&owns(OAK_SHORTBOW)||level>=20&&owns(WILLOW_SHORTBOW)||level>=30&&owns(MAPLE_SHORTBOW))
        {
            count=saturatingAdd(count,quantity(BRONZE_ARROW));
            count=saturatingAdd(count,quantity(IRON_ARROW));
            if(level>=5&&(owns(OAK_SHORTBOW)||owns(WILLOW_SHORTBOW)||owns(MAPLE_SHORTBOW)))count=saturatingAdd(count,quantity(STEEL_ARROW));
            if(level>=20&&(owns(WILLOW_SHORTBOW)||owns(MAPLE_SHORTBOW)))count=saturatingAdd(count,quantity(MITHRIL_ARROW));
            if(level>=30&&owns(MAPLE_SHORTBOW))count=saturatingAdd(count,quantity(ADAMANT_ARROW));
        }
        if(level>=28&&owns(DORGESHUUN_CROSSBOW))count=saturatingAdd(count,quantity(BONE_BOLTS));
        return count;
    }

    boolean hasSaleableLoot(){return owns(COWHIDE)||owns(FEATHER)||owns(BONES)||owns(RAW_CHICKEN)||owns(RAW_BEEF);}
    private static int saturatingAdd(int a,int b){return (int)Math.min(Integer.MAX_VALUE,(long)a+b);}

    Offer ammunition(int ranged,long coins)
    {
        // Preserve part of a small bankroll for food/transport and keep large purchases bounded.
        long budget=coins-(Math.min(coins,Math.max(100,coins/5)));
        for(int i=DARTS.length-1;i>=0;i--)
        {
            if(ranged<DART_LEVELS[i])continue;
            long p=price(DARTS[i]);
            if(p<=0)continue;
            long units=Math.min(3000,budget/p);
            if(units>=(ranged>=20?1000:200))return new Offer(DART_NAMES[i],(int)units,p);
        }
        // Allow a smaller initial batch when self-funded.
        int best=-1;
        for(int i=0;i<DARTS.length;i++)
            if(ranged>=DART_LEVELS[i]&&price(DARTS[i])>0&&budget/price(DARTS[i])>=30
                &&(best<0||price(DARTS[i])<price(DARTS[best])))best=i;
        if(best>=0)return new Offer(DART_NAMES[best],(int)Math.min(199,budget/price(DARTS[best])),price(DARTS[best]));
        return null;
    }

    static final class Offer
    {
        final String name;
        final int quantity;
        final long unitPrice;
        Offer(String name,int quantity,long unitPrice){this.name=name;this.quantity=quantity;this.unitPrice=unitPrice;}
        long cost(){return quantity*unitPrice;}
        String description(){return quantity+" "+name+" (est. "+String.format("%,d",cost())+" GP; "+unitPrice+" each)";}
    }
}
