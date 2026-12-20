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
    private final Map<Integer,Integer> bank;
    final boolean known;
    final PvpSalePlan sales;

    static final int[] DARTS={IRON_DART,STEEL_DART,MITHRIL_DART,ADAMANT_DART,RUNE_DART,AMETHYST_DART,DRAGON_DART};
    static final int[] DART_LEVELS={1,5,20,30,40,50,60};
    static final String[] DART_NAMES={"Iron darts","Steel darts","Mithril darts","Adamant darts","Rune darts","Amethyst darts","Dragon darts"};
    static final Set<Integer> FOOD=Set.of(SHRIMPS,COOKED_CHICKEN,COOKED_MEAT,BREAD,CAKE,CAKE_24549,TROUT,SALMON,TUNA,LOBSTER);

    PvpSprintSupplies(Map<Integer,Integer> items,Map<Integer,Long> prices,boolean known)
    {
        this(items,prices,known,Map.of());
    }

    PvpSprintSupplies(Map<Integer,Integer> items,Map<Integer,Long> prices,boolean known,Map<Integer,Integer> bank)
    {
        this(items,prices,known,bank,PvpSalePlan.UNKNOWN);
    }
    PvpSprintSupplies(Map<Integer,Integer> items,Map<Integer,Long> prices,boolean known,Map<Integer,Integer> bank,PvpSalePlan sales)
    {
        this.items=Map.copyOf(items);this.prices=Map.copyOf(prices);this.known=known;this.bank=Map.copyOf(bank);this.sales=sales;
    }
    int quantity(int id) {return items.getOrDefault(id,0);}
    int banked(int id){return bank.getOrDefault(id,0);}
    int total(int id){return saturatingAdd(quantity(id),banked(id));}
    PvpSprintSupplies withBank(){
        java.util.Map<Integer,Integer> combined=new java.util.HashMap<>(items);
        bank.forEach((id,amount)->combined.merge(id,amount,PvpSprintSupplies::saturatingAdd));
        return new PvpSprintSupplies(combined,prices,known);
    }
    int foodCount(){int count=0;for(int id:FOOD)count=saturatingAdd(count,quantity(id));return count;}
    boolean owns(int id) {return quantity(id)>0;}
    long price(int id) {return prices.getOrDefault(id,0L);}

    boolean hasFood()
    {
        return FOOD.stream().anyMatch(this::owns);
    }

    int rangedShots(int level){return rangedShots(level,true);}

    int rangedShots(int level,boolean members)
    {
        int count=members?quantity(BRONZE_DART):0;
        for(int i=0;members&&i<DARTS.length;i++) if(level>=DART_LEVELS[i]) count=saturatingAdd(count,quantity(DARTS[i]));
        if(owns(TRAINING_SHORTBOW))count=saturatingAdd(count,quantity(TRAINING_ARROWS));
        int maxArrow=-1;
        int[] bows={SHORTBOW,OAK_SHORTBOW,WILLOW_SHORTBOW,MAPLE_SHORTBOW,YEW_SHORTBOW, MAGIC_SHORTBOW};
        int[] levels={1,5,20,30,40,50};
        for(int i=0;i<bows.length;i++)
            if((members||i<4)&&level>=levels[i]&&owns(bows[i]))maxArrow=i+1;
        int[] arrows={BRONZE_ARROW,IRON_ARROW,STEEL_ARROW,MITHRIL_ARROW,ADAMANT_ARROW,RUNE_ARROW,AMETHYST_ARROW};
        for(int i=0;i<=maxArrow;i++)count=saturatingAdd(count,quantity(arrows[i]));
        if(members&&level>=28&&owns(DORGESHUUN_CROSSBOW))count=saturatingAdd(count,quantity(BONE_BOLTS));
        return count;
    }

    boolean hasSaleableLoot(){
        if(sales.known)return sales.estimatedGross>=100;
        return owns(COWHIDE)||owns(FEATHER)||owns(BONES)||owns(RAW_CHICKEN)||owns(RAW_BEEF);
    }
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
