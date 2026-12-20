package net.runelite.client.plugins.microbot.kspvpaccountbuilder;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.runelite.api.Skill;
import static net.runelite.api.ItemID.*;
import static net.runelite.api.Skill.*;

/** Read-only, price-aware shopping advice. No GE offers, banking or equipment changes. */
final class PvpShoppingPlan
{
    private static final class Product {
        final int id;
        final String name;
        Product(int id,String name){this.id=id;this.name=name;}
    }
    private static Product item(int id,String name){return new Product(id,name);}
    private static final Product SCIMITAR=item(IRON_SCIMITAR,"Iron scimitar");
    private static final Product STRENGTH_AMULET=item(AMULET_OF_STRENGTH,"Amulet of strength");
    private static final Product POWER_AMULET=item(AMULET_OF_POWER,"Amulet of power");
    private static final Product AIR_STAFF=item(STAFF_OF_AIR,"Staff of air");
    private static final Product MIND=item(MIND_RUNE,"Mind rune");
    private static final Product[] BOWS={
        item(SHORTBOW,"Shortbow"),item(OAK_SHORTBOW,"Oak shortbow"),item(WILLOW_SHORTBOW,"Willow shortbow"),
        item(MAPLE_SHORTBOW,"Maple shortbow"),item(YEW_SHORTBOW,"Yew shortbow"),item(MAGIC_SHORTBOW,"Magic shortbow")
    };
    private static final int[] BOW_LEVELS={1,5,20,30,40,50};
    private static final Product[] ARROWS={
        item(BRONZE_ARROW,"Bronze arrow"),item(IRON_ARROW,"Iron arrow"),item(STEEL_ARROW,"Steel arrow"),
        item(MITHRIL_ARROW,"Mithril arrow"),item(ADAMANT_ARROW,"Adamant arrow"),item(RUNE_ARROW,"Rune arrow"),item(AMETHYST_ARROW,"Amethyst arrow")
    };
    private static final Product[] DARTS={
        item(BRONZE_DART,"Bronze dart"),item(IRON_DART,"Iron dart"),item(STEEL_DART,"Steel dart"),
        item(MITHRIL_DART,"Mithril dart"),item(ADAMANT_DART,"Adamant dart"),item(RUNE_DART,"Rune dart"),
        item(AMETHYST_DART,"Amethyst dart"),item(DRAGON_DART,"Dragon dart")
    };
    private static final int[] DART_LEVELS={1,1,5,20,30,40,50,60};
    private static final Product[] FOOD={
        item(SHRIMPS,"Shrimps"),item(COOKED_CHICKEN,"Cooked chicken"),item(COOKED_MEAT,"Cooked meat"),
        item(BREAD,"Bread"),item(TROUT,"Trout"),item(SALMON,"Salmon"),item(TUNA,"Tuna"),item(LOBSTER,"Lobster")
    };
    private static final int[] HEAL={3,3,3,5,7,9,10,12};
    private static final Product LEATHER_BODY_ITEM=item(LEATHER_BODY,"Leather body");
    private static final Product[] CHAPS={item(LEATHER_CHAPS,"Leather chaps"),item(STUDDED_CHAPS,"Studded chaps"),item(GREEN_DHIDE_CHAPS,"Green d'hide chaps")};
    private static final Product[] HANDS={item(LEATHER_VAMBRACES,"Leather vambraces"),item(GREEN_DHIDE_VAMBRACES,"Green d'hide vambraces")};
    private static final Product[] HEAD={item(LEATHER_COWL,"Leather cowl"),item(COIF,"Coif")};
    private static final Product[] EXTRA={SCIMITAR,STRENGTH_AMULET,POWER_AMULET,AIR_STAFF,MIND,LEATHER_BODY_ITEM};

    static final Set<Integer> PRICE_IDS;
    static final Set<Integer> STOCK_IDS;
    static {
        Set<Integer> prices=new LinkedHashSet<>();
        for(Product[] group:new Product[][]{BOWS,ARROWS,DARTS,FOOD,CHAPS,HANDS,HEAD,EXTRA})
            for(Product p:group)prices.add(p.id);
        prices.addAll(PvpQuestItems.PRICE_IDS);
        PRICE_IDS=Set.copyOf(prices);
        prices.addAll(PvpSprintSupplies.FOOD);
        prices.addAll(Set.of(TRAINING_SHORTBOW,TRAINING_ARROWS,DORGESHUUN_CROSSBOW,BONE_BOLTS,BRONZE_SHORTSWORD,IRON_SHORTSWORD,
            BRONZE_SCIMITAR,WOODEN_SHIELD,RUNE_WARHAMMER,COWHIDE,FEATHER,BONES,RAW_CHICKEN,RAW_BEEF));
        STOCK_IDS=Set.copyOf(prices);
    }

    static final class Line {
        final boolean buy;
        final int id,quantity;
        final String name,reason;
        final long unitPrice;
        Line(boolean buy,Product product,int quantity,long price,String reason) {
            this.buy=buy;id=product.id;name=product.name;this.quantity=quantity;unitPrice=price;this.reason=reason;
        }
        long cost(){return buy?unitPrice*quantity:0;}
        String display(){return (buy?"BUY ":"BANK ")+quantity+" × "+name+(buy?"\n  "+gp(unitPrice)+" ea · "+gp(cost()):"")+"\n  "+reason;}
    }

    final List<Line> lines;
    final List<String> notes;
    final long total,reserve,cost,carried;
    final boolean bankKnown;
    final String focus;

    private PvpShoppingPlan(Builder b,String focus) {
        lines=List.copyOf(b.lines);notes=List.copyOf(b.notes);
        total=b.cash.total();reserve=b.reserve;cost=b.cost;carried=b.cash.carried;bankKnown=b.cash.bankKnown;this.focus=focus;
    }

    static PvpShoppingPlan recommend(PvpProgress.Snapshot s,PvpBuildConfig config,PvpTask active) {
        Builder b=new Builder(s==null?new PvpCashBalance(0,0,false):s.cash,s==null?PvpSprintSupplies.UNKNOWN:s.supplies);
        if(s==null||!s.supplies.known){b.notes.add("Log in and wait for inventory/equipment.");return new PvpShoppingPlan(b,"Waiting for account");}
        if(!s.guard.isEmpty()){b.notes.add("Resolve the protected XP lock first.");return new PvpShoppingPlan(b,"Progression locked");}
        if(active!=null&&active.quest!=null&&!PvpQuestItems.exact(active).isEmpty()){
            for(PvpQuestItems.Need n:PvpQuestItems.exact(active)){
                Product product=item(n.id,n.name);
                int missing=Math.max(0,n.quantity-s.supplies.quantity(n.id));
                int banked=Math.min(missing,s.supplies.banked(n.id));
                b.bank(product,banked,"Quest material");missing-=banked;
                if(missing>0&&b.buy(product,missing,"Quest material")<missing)
                    b.notes.add("Obtain/check "+n.name+" (missing quantity or price).");
            }
            if(!b.cash.bankKnown)b.notes.add("Open the bank before purchasing quest materials.");
            if(b.lines.isEmpty()&&b.notes.isEmpty())b.notes.add("Known exact quest materials are already carried.");
            return new PvpShoppingPlan(b,active.name+" — quest materials");
        }
        boolean members=s.memberWorld&&config.membership()==PvpBuildConfig.Membership.MEMBERS;
        boolean sprint=PvpSprintPolicy.active(config)&&members;
        Skill focus=active!=null&&active.trainingSkill!=null&&List.of(STRENGTH,RANGED,MAGIC).contains(active.trainingSkill)?active.trainingSkill:sprint?PvpSprintPolicy.nextSkill(s):
            s.level(STRENGTH)<config.strength()?STRENGTH:s.level(RANGED)<config.ranged()?RANGED:MAGIC;
        boolean str=s.level(STRENGTH)<PvpProgress.target(STRENGTH,config);
        boolean range=s.level(RANGED)<PvpProgress.target(RANGED,config);
        boolean magic=!sprint&&s.level(MAGIC)<config.magic();
        if(!sprint&&s.combat>=config.combatCap()){
            b.notes.add("Combat ceiling reached; do not buy combat supplies for further training.");return new PvpShoppingPlan(b,"Combat target reached");
        }
        if(!str&&!range&&!magic)return new PvpShoppingPlan(b,"Targets reached");
        // Preserve the immediate combat essentials first; optional equipment is always last.
        b.food();
        if(focus==STRENGTH&&str)b.weapon();
        if(focus==RANGED&&range)b.ranged(s.level(RANGED),members);
        if(focus==MAGIC&&magic)b.magic();
        if(sprint) {
            if(focus!=STRENGTH&&str)b.weapon();
            if(focus!=RANGED&&range)b.ranged(s.level(RANGED),members);
        }
        if(str&&(focus==STRENGTH||sprint))b.gear(STRENGTH_AMULET,"Strength bonus",false);
        if(range&&(focus==RANGED||sprint)){
            b.gear(LEATHER_BODY_ITEM,"1 Defence body",false);
            b.upgrade(CHAPS,s.level(RANGED)>=40?2:s.level(RANGED)>=20?1:0,"Ranged leg armour");
            b.upgrade(HANDS,s.level(RANGED)>=40?1:0,"Ranged gloves");
            b.upgrade(HEAD,s.level(RANGED)>=20?1:0,"Ranged head armour");
            b.gear(POWER_AMULET,"All-round accuracy bonus",false);
        }
        if(!b.cash.bankKnown)b.notes.add("Bank stock and coins unknown — open bank before buying.");
        if(b.lines.isEmpty()&&b.notes.isEmpty())b.notes.add("Current stock is sufficient. Keep training.");
        return new PvpShoppingPlan(b,focus.getName()+" supplies");
    }

    String summary(){
        long buys=lines.stream().filter(l->l.buy).count(), withdrawals=lines.size()-buys;
        return buys==0&&withdrawals==0?(notes.isEmpty()?focus:notes.get(0)):
            buys+" buy · "+withdrawals+" bank · "+gp(cost);
    }
    String details(){
        StringBuilder s=new StringBuilder(focus).append("\n\nKnown funds: ").append(gp(total))
            .append("\nReserve: ").append(gp(reserve)).append("\nEstimated buy total: ").append(gp(cost))
            .append("\nRemaining: ").append(gp(Math.max(0,total-cost)));
        if(cost>carried)s.append("\nWithdraw coins: ").append(gp(cost-carried));
        for(Line l:lines)s.append("\n\n").append(l.display());
        for(String note:notes)s.append("\n\n").append(note);
        return s.append("\n\nPrices are estimates, not guaranteed fills. Verify GE access and actual prices. Equip manually and recheck safe combat style.").toString();
    }
    static String gp(long value){return String.format("%,d GP",value);}

    private static final class Builder {
        final PvpCashBalance cash;
        final PvpSprintSupplies stock;
        final long reserve;
        final List<Line> lines=new ArrayList<>();
        final List<String> notes=new ArrayList<>();
        long cost;
        Builder(PvpCashBalance cash,PvpSprintSupplies stock){
            this.cash=cash;this.stock=stock;
            // Keep at least 20% for travel and unplanned costs, without freezing sub-100 GP accounts.
            reserve=cash.total()/5;
        }
        long left(){return Math.max(0,cash.total()-reserve-cost);}
        void bank(Product p,int qty,String reason){
            if(qty>0)lines.add(new Line(false,p,qty,0,reason));
        }
        int buy(Product p,int wanted,String reason){
            long price=stock.price(p.id);
            if(wanted<=0||price<=0)return 0;
            int qty=(int)Math.min(wanted,left()/price);
            if(qty>0){Line l=new Line(true,p,qty,price,reason);lines.add(l);cost+=l.cost();}
            return qty;
        }
        void gear(Product p,String reason,boolean essential){
            if(stock.quantity(p.id)>0)return;
            if(stock.banked(p.id)>0){bank(p,1,reason);return;}
            if(buy(p,1,reason)==0&&essential)notes.add("Need "+p.name+"; no verified affordable price.");
        }
        void weapon(){
            // All options are 1-Attack pure-compatible. Existing low-tier equipment can be used
            // if the budget cannot fund the faster iron scimitar.
            if(stock.quantity(SCIMITAR.id)>0||stock.banked(SCIMITAR.id)>0){gear(SCIMITAR,"Strength-only training",true);return;}
            if(stock.owns(IRON_SHORTSWORD)||stock.owns(BRONZE_SCIMITAR)||stock.owns(BRONZE_SHORTSWORD)){
                gear(SCIMITAR,"Optional Strength training upgrade",false);return;
            }
            gear(SCIMITAR,"Strength-only training",true);
        }
        void upgrade(Product[] tiers,int max,String reason){
            // Do not buy a lesser duplicate, or spend scarce funds on cosmetic upgrades.
            for(int i=max;i>=0;i--)if(stock.total(tiers[i].id)>0){gear(tiers[i],reason,false);return;}
            for(int i=max;i>=0;i--)if(stock.price(tiers[i].id)>0&&stock.price(tiers[i].id)<=left()){
                gear(tiers[i],reason,false);return;
            }
        }
        void food(){
            int carried=stock.foodCount();
            if(carried>=8)return;
            int need=12-carried;
            // The trainer recognizes these unnoted foods. Withdraw existing food before spending.
            for(Product p:new Product[]{item(CAKE,"Cake"),item(CAKE_24549,"Cake")}) {
                int qty=Math.min(need,stock.banked(p.id));bank(p,qty,"Healing supplies");need-=qty;
            }
            for(Product p:FOOD) {
                int qty=Math.min(need,stock.banked(p.id));
                bank(p,qty,"Healing supplies");need-=qty;
            }
            if(need<=0)return;
            int best=-1;
            for(int i=0;i<FOOD.length;i++){
                long price=stock.price(FOOD[i].id);
                if(price<=0||price>left())continue;
                if(best<0||((double)price/HEAL[i])<((double)stock.price(FOOD[best].id)/HEAL[best]))best=i;
            }
            if(best<0){if(carried<1)notes.add("No affordable food price. Use existing food or collect food first.");return;}
            if(buy(FOOD[best],need,"Healing supplies")<need)notes.add("Food batch limited by available GP.");
        }
        void magic(){
            if(stock.total(AIR_STAFF.id)==0&&stock.price(AIR_STAFF.id)>left()){
                notes.add("Need an affordable air staff before purchasing Wind Strike runes.");return;
            }
            gear(AIR_STAFF,"Unlimited air runes for Wind Strike",true);
            if(stock.total(AIR_STAFF.id)==0&&lines.stream().noneMatch(l->l.id==AIR_STAFF.id))return;
            int need=Math.max(0,200-stock.quantity(MIND.id));
            int fromBank=Math.min(need,stock.banked(MIND.id));bank(MIND,fromBank,"Wind Strike");need-=fromBank;
            if(need>0&&buy(MIND,need,"Wind Strike; normal autocast only")<need)notes.add("Mind rune batch limited by GP or missing prices.");
        }
        void ranged(int level,boolean members){
            int target=level<20?500:1500;
            if(stock.rangedShots(level,members)>=target)return;
            Candidate best=null;
            if(members)for(int i=0;i<DARTS.length;i++)if(level>=DART_LEVELS[i])
                best=choose(best,candidate(null,DARTS[i],target,i,true));
            for(int i=0;i<BOWS.length;i++)if(level>=BOW_LEVELS[i]&&(i<4||members))
                for(int j=0;j<=i+1;j++)best=choose(best,candidate(BOWS[i],ARROWS[j],target,j,false));
            if(stock.total(TRAINING_SHORTBOW)>0&&stock.total(TRAINING_ARROWS)>0)
                best=choose(best,candidate(item(TRAINING_SHORTBOW,"Training shortbow"),item(TRAINING_ARROWS,"Training arrows"),target,0,false));
            if(members&&level>=28&&stock.total(DORGESHUUN_CROSSBOW)>0&&stock.total(BONE_BOLTS)>0)
                best=choose(best,candidate(item(DORGESHUUN_CROSSBOW,"Dorgeshuun crossbow"),item(BONE_BOLTS,"Bone bolts"),target,3,false));
            if(best==null||best.shots==0){notes.add("Need usable ranged ammunition. No priced affordable loadout found.");return;}
            if(best.weapon!=null)gear(best.weapon,"Compatible Ranged weapon",true);
            int need=Math.max(0,best.shots-stock.quantity(best.ammo.id));
            int fromBank=Math.min(need,stock.banked(best.ammo.id));
            bank(best.ammo,fromBank,"Compatible Ranged ammunition");need-=fromBank;
            buy(best.ammo,need,"Training ammunition; avoid Longrange");
            if(best.shots<target)notes.add("Ranged supply batch limited to "+best.shots+" shots by current GP/stock.");
        }
        Candidate candidate(Product weapon,Product ammo,int target,int tier,boolean dart){
            long weaponCost=weapon==null||stock.total(weapon.id)>0?0:stock.price(weapon.id);
            if(weapon!=null&&stock.total(weapon.id)==0&&(weaponCost<=0||weaponCost>left()))return null;
            long p=stock.price(ammo.id);
            int owned=Math.min(target,stock.total(ammo.id));
            int additional=p<=0?0:(int)Math.min(target-owned,(left()-weaponCost)/p);
            int shots=owned+additional;
            if(shots==0)return null;
            long combined=weaponCost+additional*p;
            return new Candidate(weapon,ammo,shots,owned,combined,tier,dart);
        }
        Candidate choose(Candidate a,Candidate b){
            if(b==null)return a;if(a==null)return b;
            // Use existing compatible supplies when sufficient, otherwise maximize a bounded batch,
            // preferring inexpensive darts for sprint over spending for nominal weapon upgrades.
            // Prefer a usable existing batch over purchasing a completely new loadout.
            if((a.owned>=30)!=(b.owned>=30))return b.owned>=30?b:a;
            if(b.shots!=a.shots)return b.shots>a.shots?b:a;
            if((b.cost==0)!=(a.cost==0))return b.cost==0?b:a;
            if(b.owned!=a.owned)return b.owned>a.owned?b:a;
            if(b.dart!=a.dart&&b.cost<=a.cost)return b.dart?b:a;
            if(b.cost!=a.cost)return b.cost<a.cost?b:a;
            return b.tier>a.tier?b:a;
        }
    }

    private static final class Candidate {
        final Product weapon,ammo;
        final int shots,owned,tier;
        final long cost;
        final boolean dart;
        Candidate(Product weapon,Product ammo,int shots,int owned,long cost,int tier,boolean dart){
            this.weapon=weapon;this.ammo=ammo;this.shots=shots;this.owned=owned;this.cost=cost;this.tier=tier;this.dart=dart;
        }
    }
}
