package net.runelite.client.plugins.microbot.kspsmartenchant;

import net.runelite.api.GrandExchangeOffer;
import net.runelite.api.GrandExchangeOfferState;
import net.runelite.client.plugins.microbot.util.magic.Runes;
import net.runelite.client.plugins.microbot.util.grandexchange.GrandExchangeSlots;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;
import java.util.EnumMap;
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
        check(defaults.buyMarkup()==0,"default buy markup");
        check(defaults.sellDiscount()==0,"default sell discount");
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
        check("0.0.7".equals(KspSmartEnchantPlugin.VERSION),"release version");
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
        check(q.runeIds().equals(Arrays.asList(cosmic)),"rune-only withdrawal list despite jewellery first in requirements");
        for (EnchantRecipe recipe:EnchantRecipe.values()) {
            if (recipe.tier==null) continue;
            for (int staff:new int[]{-1,1381,1383,1385,1387}) {
                Map<Integer,Integer> req=new LinkedHashMap<>(), cost=new HashMap<>();
                req.put(recipe.inputId,1);
                recipe.tier.paidRunes(staff).forEach((rune,amount)->req.put(rune.getItemId(),amount));
                req.keySet().forEach(item->cost.put(item,1));
                EnchantQuote plan=new EnchantQuote(recipe,staff,req,cost,100,5,true);
                check(!plan.runeIds().contains(recipe.inputId),"jewellery never in rune stage");
                check(plan.runeIds().size()==req.size()-1,"every paid rune stack in rune stage");
                check(plan.craftable(item->item==recipe.inputId?27:req.get(item)*3L)==3,
                    "withdraw-all capacity capped by actual runes");
            }
        }
        check(order.candidatePrice(600)==612,"first buy reprice +2%");
        EnchantGeOrder sell=new EnchantGeOrder(false,id,10,600,EnchantRecipe.EMERALD_AMULET);
        check(sell.candidatePrice(600)==588,"first sale reprice -2%");
        check(order.candidatePrice(500)==-1,"no buy increase from stale reference below current offer");
        check(sell.candidatePrice(700)==-1,"no sell decrease from stale reference above current offer");
        order.modifyAttempts=4;
        check(order.candidatePrice(600)==660,"fifth buy reprice +10%");
        order.modifyAttempts=5;
        check(order.candidatePrice(600)==-1,"maximum reprice count");
        order.modifyAttempts=0;
        EnchantGeOrder runeOrder=new EnchantGeOrder(true,cosmic,10,100,null);
        check(order.buyPriceCeiling(Arrays.asList(order,runeOrder),8000,10000)==700,"reserve funds for queued runes");
        check(order.buyPriceCeiling(Arrays.asList(order,runeOrder),8000,50)==605,"cash limits full increment");
        check(order.buyPriceCeiling(Arrays.asList(order,runeOrder),7000,10000)==600,"no repricing past original budget");
        EnchantQuote modified=q.withBuyPriceFloor(q,id,750,defaults);
        check(modified.inputCost==850 && modified.profit==32,"actual raised input cost in quote");
        check(!q.withBuyPriceFloor(modified,cosmic,150,defaults).meets(defaults),"cumulative reprices respect profit gates");
        EnchantGeOrder.Snapshot before=snapshot(id,10,600,3,1800,GrandExchangeOfferState.BUYING);
        order.beginModification(612,before,1000);
        check(!order.confirmsModification(before),"old price is not proof of modification");
        check(order.confirmsModification(snapshot(id,10,612,3,1800,GrandExchangeOfferState.BUYING)),"observed modified price");
        check(order.confirmsModification(snapshot(id,10,612,10,6100,GrandExchangeOfferState.BOUGHT)),"fill during modification");
        check(!order.confirmsModification(snapshot(id,7,612,0,0,GrandExchangeOfferState.BUYING)),"changed total quantity stops reconciliation");
        check(!order.confirmsModification(snapshot(id,10,612,2,1200,GrandExchangeOfferState.BUYING)),"lost progress stops reconciliation");
        check(!order.confirmsModification(snapshot(id+1,10,612,3,1800,GrandExchangeOfferState.BUYING)),"unrelated item never adopted");
        check(!order.confirmsModification(snapshot(id,10,612,3,1800,GrandExchangeOfferState.SELLING)),"unrelated direction never adopted");
        order.clearModification();
        check(!order.confirmsModification(snapshot(id,10,612,3,1800,GrandExchangeOfferState.BUYING)),"cleared pending edit not adopted");
        referenceMarket();
        multiSlotWave(id,cosmic);
        System.out.println("PASS: "+assertions+" assertions");
    }

    private static void referenceMarket() {
        // Calculator's displayed total guide costs are fixture totals, not assertions about today's individual rune price.
        var source=net.runelite.client.plugins.microbot.kspsupport.KspGePrices.PriceSource.GE_GUIDE;
        var sourceType=net.runelite.client.plugins.microbot.kspsupport.KspGePrices.Source.GE_GUIDE;
        int cosmic=Runes.COSMIC.getItemId();
        Map<Integer,Integer> guides=new HashMap<>();
        guides.put(cosmic,100);
        guides.put(EnchantRecipe.SAPPHIRE_AMULET.inputId,479);
        guides.put(EnchantRecipe.SAPPHIRE_AMULET.outputId,672);
        guides.put(EnchantRecipe.EMERALD_AMULET.inputId,744);
        guides.put(EnchantRecipe.EMERALD_AMULET.outputId,900);
        KspSmartEnchantConfig config=new KspSmartEnchantConfig(){
            @Override public net.runelite.client.plugins.microbot.kspsupport.KspGePrices.PriceSource priceSource() { return source; }
        };
        EnchantPriceService service=new EnchantPriceService((item,age,selected)-> {
            check(selected==source,"strict guide source sent to lookup");
            Integer p=guides.get(item); long t=System.currentTimeMillis()/1000;
            return p==null?null:new net.runelite.client.plugins.microbot.kspsupport.KspGePrices.Quote(p,p,t,t,sourceType);
        });
        EnchantQuote sapphire=service.quote(EnchantRecipe.SAPPHIRE_AMULET,1383,config);
        EnchantQuote emerald=service.quote(EnchantRecipe.EMERALD_AMULET,1381,config);
        check(sapphire!=null && sapphire.inputCost==579 && sapphire.tax==13 && sapphire.profit==80 && sapphire.meets(config),"guide sapphire calculator after tax");
        check(emerald!=null && emerald.inputCost==844 && emerald.tax==18 && emerald.profit==38 && emerald.meets(config),"guide emerald calculator after tax");
        check(emerald.affordable(633244,500,i->0)==500,"guide restock fits screenshot budget");
        check(service.quote(EnchantRecipe.EMERALD_AMULET,-1,config)==null,"missing air rune price is not invented");
        check(service.crossingPrice(EnchantRecipe.EMERALD_AMULET.inputId,config,true)==819,"bounded reference repricing");
        guides.remove(EnchantRecipe.SAPPHIRE_AMULET.outputId);
        check(service.quote(EnchantRecipe.SAPPHIRE_AMULET,1383,config)==null,"no fallback when selected reference missing");
    }

    private static void multiSlotWave(int jewellery,int cosmic) {
        GrandExchangeSlots[] keys=GrandExchangeSlots.values();
        Map<GrandExchangeSlots,EnchantGeOrder.Snapshot> view=new EnumMap<>(GrandExchangeSlots.class);
        Map<GrandExchangeSlots,EnchantGeOrder> owned=new EnumMap<>(GrandExchangeSlots.class);
        for (GrandExchangeSlots key:keys) view.put(key,new EnchantGeOrder.Snapshot(null));
        check(EnchantGeWave.coversSlots(view,3) && EnchantGeWave.coversSlots(view,8),"complete F2P/member slot snapshots");
        EnchantGeOrder first=new EnchantGeOrder(true,cosmic,20,100,null);
        EnchantGeOrder second=new EnchantGeOrder(true,Runes.AIR.getItemId(),60,5,null);
        EnchantGeOrder third=new EnchantGeOrder(true,jewellery,20,600,null);
        EnchantGeOrder fourth=new EnchantGeOrder(true,Runes.WATER.getItemId(),10,5,null);
        List<EnchantGeOrder> queue=new ArrayList<>(Arrays.asList(first,second,third,fourth));
        long initialCost=20*100L+60*5L+20*600L+10*5L;
        check(EnchantGeWave.queuedCost(queue)==initialCost,"fund the entire input plan");
        check(EnchantGeWave.outstandingCost(queue)==initialCost,"outstanding full cost");
        // Simulate three F2P input submissions. No order has to fill or collect before the next.
        for(int i=0;i<3;i++) {
            EnchantGeOrder next=EnchantGeWave.nextUnsubmitted(queue);
            check(next==queue.get(i),"one distinct missing input in order");
            GrandExchangeSlots slot=EnchantGeWave.freeSlot(view,owned,3);
            check(slot==keys[i],"use next available F2P slot");
            next.submittedAt=1000+i; next.slot=slot; owned.put(slot,next);
            view.put(slot,snapshot(next.id,next.quantity,next.price,GrandExchangeOfferState.BUYING));
            check(!EnchantGeWave.mayCollect(view,owned),"live order blocks main Collect");
        }
        check(EnchantGeWave.freeSlot(view,owned,3)==null,"no fourth F2P slot");
        check(EnchantGeWave.freeSlot(view,owned,8)==keys[3],"member fourth slot available");
        check(EnchantGeWave.nextUnsubmitted(queue)==fourth,"overflow input queued for next wave");
        check(EnchantGeWave.queuedCost(queue)==50,"reserve coins for one queued input");
        check(EnchantGeWave.outstandingCost(queue)==initialCost,"placed but uncollected amounts remain reserved");
        check(first.buyPriceCeiling(queue,initialCost,1000)==100,"concurrent order budget cannot expand");
        // Foreign offer can neither be allocated nor collected, including partial fills.
        view.put(keys[3],snapshot(999,10,50,1,50,GrandExchangeOfferState.SELLING));
        check(EnchantGeWave.freeSlot(view,owned,8)==keys[4],"skip foreign occupied slot");
        check(EnchantGeWave.hasForeignOffer(view,owned),"foreign offer outside F2P allocation blocks global collect");
        view.put(keys[0],snapshot(first.id,first.quantity,first.price,first.quantity,2000,GrandExchangeOfferState.BOUGHT));
        check(!EnchantGeWave.allTerminal(view,owned),"first completed does not trigger collection while others buy");
        view.put(keys[1],snapshot(second.id,second.quantity,second.price,second.quantity,300,GrandExchangeOfferState.BOUGHT));
        check(!EnchantGeWave.mayCollect(view,owned),"second completed still waits for last");
        view.put(keys[2],snapshot(third.id,third.quantity,third.price,third.quantity,12000,GrandExchangeOfferState.BOUGHT));
        check(EnchantGeWave.allTerminal(view,owned),"all three inputs complete");
        check(!EnchantGeWave.mayCollect(view,owned),"never globally collect foreign offer");
        view.put(keys[3],new EnchantGeOrder.Snapshot(null));
        check(EnchantGeWave.mayCollect(view,owned),"all terminal owned offers can use main Collect");
        Map<GrandExchangeSlots,EnchantGeOrder.Snapshot> incomplete=new EnumMap<>(view);
        incomplete.remove(keys[2]);
        check(!EnchantGeWave.coversSlots(incomplete,3) && !EnchantGeWave.mayCollect(incomplete,owned),"missing slot data cannot collect");
        for (Map.Entry<GrandExchangeSlots,EnchantGeOrder> entry:owned.entrySet())
            entry.getValue().terminal=view.get(entry.getKey());
        view.put(keys[0],new EnchantGeOrder.Snapshot(null));
        check(!EnchantGeWave.confirmedCollected(first,view.get(keys[0])),"empty without main Collect not a receipt");
        for (EnchantGeOrder o:owned.values()) o.collectionStarted=true;
        check(EnchantGeWave.confirmedCollected(first,view.get(keys[0])),"first empty slot confirms collection");
        check(!EnchantGeWave.confirmedCollected(second,view.get(keys[1])),"second still terminal uncollected");
        check(!EnchantGeWave.confirmedCollected(third,null),"missing data cannot confirm receipt");
        owned.remove(keys[0]); queue.remove(first); first.collectionStarted=false;
        check(!EnchantGeWave.confirmedCollected(first,view.get(keys[0])),"consumed receipt cannot double count");
        check(EnchantGeWave.mayCollect(view,owned),"only unchanged remaining terminal owned offers can retry");
        view.put(keys[1],snapshot(second.id,second.quantity,second.price+1,second.quantity,300,GrandExchangeOfferState.BOUGHT));
        check(!EnchantGeWave.mayCollect(view,owned),"changed price blocks another collect");
        check(!EnchantGeWave.validOwned(second,view.get(keys[1])),"changed slot identity rejected");
        view.put(keys[1],second.terminal);
        view.put(keys[2],third.terminal);
        second.lastFilled=second.quantity;
        second.lastSpent=300;
        check(EnchantGeWave.validOwned(second,view.get(keys[1])),"unchanged terminal fingerprint valid");
        check(!EnchantGeWave.validOwned(second,snapshot(second.id,second.quantity,second.price,59,295,GrandExchangeOfferState.CANCELLED_BUY)),"regressed progress rejected");
        view.put(keys[1],new EnchantGeOrder.Snapshot(null));
        view.put(keys[2],new EnchantGeOrder.Snapshot(null));
        for (EnchantGeOrder o:new ArrayList<>(owned.values())) {
            check(EnchantGeWave.confirmedCollected(o,view.get(o.slot)),"remaining receipt confirmed");
            owned.remove(o.slot); queue.remove(o); o.collectionStarted=false;
        }
        check(queue.size()==1 && EnchantGeWave.nextUnsubmitted(queue)==fourth,"next wave retains unfinished input");
        check(EnchantGeWave.freeSlot(view,owned,3)==keys[0],"collected slots reusable");
        // A cancelled, partially-filled owned offer can still be collected safely as part of the wave.
        fourth.slot=keys[0]; fourth.submittedAt=3000; owned.put(keys[0],fourth);
        view.put(keys[0],snapshot(fourth.id,fourth.quantity,fourth.price,2,10,GrandExchangeOfferState.CANCELLED_BUY));
        check(EnchantGeWave.mayCollect(view,owned),"cancelled partial buy can settle by main Collect");
        fourth.pendingPrice=6;
        check(!EnchantGeWave.mayCollect(view,owned),"unconfirmed modify blocks global collection");
        fourth.pendingPrice=0;
        // Selling uses the same overview Collect once terminal.
        EnchantGeOrder sale=new EnchantGeOrder(false,jewellery,20,800,EnchantRecipe.EMERALD_AMULET);
        owned.clear(); owned.put(keys[0],sale);
        view.put(keys[0],snapshot(jewellery,20,800,20,15680,GrandExchangeOfferState.SOLD));
        check(EnchantGeWave.mayCollect(view,owned),"completed sale collects through same overview");
    }

    private static EnchantGeOrder.Snapshot snapshot(int id,int qty,int price,GrandExchangeOfferState state) {
        return snapshot(id,qty,price,0,0,state);
    }
    private static EnchantGeOrder.Snapshot snapshot(int id,int qty,int price,int filled,int spent,GrandExchangeOfferState state) {
        return new EnchantGeOrder.Snapshot(new GrandExchangeOffer() {
            public int getQuantitySold(){return filled;}
            public int getItemId(){return id;}
            public int getTotalQuantity(){return qty;}
            public long getPrice(){return price;}
            public long getSpent(){return spent;}
            public GrandExchangeOfferState getState(){return state;}
        });
    }
}
