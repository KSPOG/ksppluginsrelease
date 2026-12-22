package net.runelite.client.plugins.microbot.kspsmartenchant;

import net.runelite.api.GrandExchangeOffer;
import net.runelite.api.GrandExchangeOfferState;
import net.runelite.client.plugins.microbot.util.magic.Runes;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

public final class SmartEnchantRegression {
    private static int assertions;
    private static void check(boolean ok,String msg) { assertions++; if (!ok) throw new AssertionError(msg); }

    public static void main(String[] args) {
        KspSmartEnchantConfig defaults=new KspSmartEnchantConfig(){};
        check(defaults.recipeSelection()==EnchantRecipe.AUTOMATIC,"default automatic recipe");
        check(defaults.priority()==EnchantPriority.BALANCED,"default balanced priority");
        check(!defaults.allowLossInFixedMode(),"default fixed loss protection");
        check(!defaults.useLossMakingBankStock(),"default bank stock loss protection");
        check(defaults.minProfit()==10,"default minimum profit");
        check(defaults.minRoi()==1,"default minimum ROI");
        check(defaults.minGpHour()==0,"default GP/h floor");
        check(defaults.buyMarkup()==1,"default buy markup");
        check(defaults.sellDiscount()==1,"default sell discount");
        check(defaults.cashReserve()==10000,"default cash reserve");
        check(defaults.maxSpendPercent()==85,"default spend percentage");
        check(defaults.maxRestock()==500,"default restock maximum");
        check(defaults.minRestock()==5,"default restock minimum");
        check(defaults.priceRefresh()==60,"default market recheck");
        check(defaults.quoteMaxAge()==30,"default quote age");
        check(defaults.offerTimeout()==60,"default GE offer timeout");
        check(defaults.buyMissingInputs(),"default buy missing inputs");
        check(defaults.autoSellOutput(),"default auto-sell output");
        check(defaults.sellExistingOutputs(),"default sell existing outputs");
        check(defaults.bankWholeInventory(),"default bank whole inventory");
        check(defaults.equipBankedStaff(),"default equip staff");
        check(defaults.activeCasting(),"default active casting");
        check(defaults.bankOverhead()==5,"default bank overhead");
        check("0.0.2".equals(KspSmartEnchantPlugin.VERSION),"release version");
        Set<Integer> input=new HashSet<>(),output=new HashSet<>();
        int count=0,f2p=0,level41=0;
        for (EnchantRecipe r:EnchantRecipe.values()) {
            if (r.tier==null) continue;
            count++;
            check(input.add(r.inputId),"duplicate input: "+r);
            check(output.add(r.outputId),"duplicate output: "+r);
            check(r.inputId!=r.outputId,"same input/output");
            if (r.available(99,false)) f2p++;
            if (r.available(41,false)) level41++;
            check(!r.available(r.tier.level-1,true),"level gate "+r);
        }
        check(count==39,"39 tradeable jewellery transformations");
        check(f2p==4,"only four F2P amulets");
        check(level41==2,"level 41 F2P sees sapphire and emerald only");
        check(EnchantRecipe.RUBY_AMULET.available(49,false),"ruby unlock");
        check(!EnchantRecipe.RUBY_RING.available(99,false),"ring of forging requires members to spell-enchant");

        for (EnchantTier t:EnchantTier.values()) {
            System.out.println(t+" explicit="+t.paidRunes(-1)+" API="+t.spell.getRequiredRunes());
            if (t!=EnchantTier.FIVE && t!=EnchantTier.SIX) check(t.paidRunes(-1).equals(t.spell.getRequiredRunes()),t+" API rune mismatch");
            check(t.level==t.spell.getRequiredLevel(),"API level mismatch "+t);
            check(t.paidRunes(-1).get(Runes.COSMIC)==1,"one cosmic");
        }
        check(EnchantTier.FIVE.paidRunes(-1).get(Runes.EARTH)==15,"level 5 earth rune requirement");
        check(EnchantTier.SIX.paidRunes(-1).get(Runes.EARTH)==20,"level 6 earth rune requirement");
        check(!EnchantTier.TWO.paidRunes(1381).containsKey(Runes.AIR),"air staff");
        check(!EnchantTier.ONE.paidRunes(1383).containsKey(Runes.WATER),"water staff");
        check(!EnchantTier.THREE.paidRunes(1387).containsKey(Runes.FIRE),"fire staff");
        check(!EnchantTier.FOUR.paidRunes(1385).containsKey(Runes.EARTH),"earth staff");
        check(EnchantTier.SEVEN.paidRunes(1381).size()==3,"non-elemental runes retained");

        int id=EnchantRecipe.EMERALD_AMULET.inputId, cosmic=Runes.COSMIC.getItemId();
        Map<Integer,Integer> required=new LinkedHashMap<>(),buys=new HashMap<>();
        required.put(id,1);required.put(cosmic,1);
        buys.put(id,600);buys.put(cosmic,100);
        EnchantQuote q=new EnchantQuote(EnchantRecipe.EMERALD_AMULET,1381,required,buys,900,5,true);
        check(q.inputCost==700,"input cost");
        check(q.tax==18,"tax");
        check(q.profit==182,"profit");
        check(q.inventoryCapacity==27,"rune stack capacity");
        check(q.affordable(699,500,i->0)==0,"cannot afford first cast");
        check(q.affordable(700,500,i->0)==1,"exact cash threshold");
        check(q.affordable(7000,500,i->0)==10,"cap by total deficit");
        check(q.affordable(7000,500,i->i==cosmic?100:0)==11,"banked runes credited");
        check(q.craftable(i->i==cosmic?2:100)==2,"limiting input");
        check(q.deficitCost(10,i->i==cosmic?5:0)==6500,"deficit cost");
        check(EnchantQuote.tax(49)==0&&EnchantQuote.tax(50)==1&&EnchantQuote.tax(1000000000)==5000000,"tax boundaries");
        check(q.meets(new KspSmartEnchantConfig(){}),"positive gate");
        EnchantQuote loss=new EnchantQuote(EnchantRecipe.EMERALD_AMULET,1381,required,buys,500,5,true);
        check(!loss.meets(new KspSmartEnchantConfig(){}),"negative gate");
        EnchantQuote passive=new EnchantQuote(EnchantRecipe.EMERALD_AMULET,1381,required,buys,900,5,false);
        check(q.gpHour>passive.gpHour && q.xpHour>passive.xpHour,"casting rate modes");

        EnchantGeOrder order=new EnchantGeOrder(true,id,10,600,null);
        check(order.matches(snapshot(id,10,600,GrandExchangeOfferState.BUYING)),"own buy");
        check(order.matches(snapshot(id,10,600,GrandExchangeOfferState.CANCELLED_BUY)),"own cancelled buy");
        check(!order.matches(snapshot(id,11,600,GrandExchangeOfferState.BUYING)),"quantity mismatch");
        check(!order.matches(snapshot(id,10,601,GrandExchangeOfferState.BUYING)),"price mismatch");
        check(!order.matches(snapshot(id,10,600,GrandExchangeOfferState.SELLING)),"direction mismatch");
        check(!order.matches(snapshot(id+1,10,600,GrandExchangeOfferState.BUYING)),"item mismatch");
        System.out.println("PASS: "+assertions+" assertions");
    }

    private static EnchantGeOrder.Snapshot snapshot(int id,int qty,int price,GrandExchangeOfferState state) {
        return new EnchantGeOrder.Snapshot(new GrandExchangeOffer() {
            public int getQuantitySold(){return 0;}
            public int getItemId(){return id;}
            public int getTotalQuantity(){return qty;}
            public long getPrice(){return price;}
            public long getSpent(){return 0;}
            public GrandExchangeOfferState getState(){return state;}
        });
    }
}
