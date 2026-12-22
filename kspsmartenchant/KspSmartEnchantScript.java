package net.runelite.client.plugins.microbot.kspsmartenchant;

import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.GrandExchangeOffer;
import net.runelite.api.MenuAction;
import net.runelite.api.Skill;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.kspsupport.KspBreakAwareScript;
import net.runelite.client.plugins.microbot.kspsupport.KspBreakService;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.bank.enums.BankLocation;
import net.runelite.client.plugins.microbot.util.equipment.Rs2Equipment;
import net.runelite.client.plugins.microbot.util.grandexchange.GrandExchangeAction;
import net.runelite.client.plugins.microbot.util.grandexchange.GrandExchangeRequest;
import net.runelite.client.plugins.microbot.util.grandexchange.GrandExchangeSlots;
import net.runelite.client.plugins.microbot.util.grandexchange.Rs2GrandExchange;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.inventory.Rs2ItemModel;
import net.runelite.client.plugins.microbot.util.magic.Rs2Magic;
import net.runelite.client.plugins.microbot.util.magic.Rs2Spellbook;
import net.runelite.client.plugins.microbot.util.magic.Runes;
import net.runelite.client.plugins.microbot.util.menu.NewMenuEntry;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;
import net.runelite.client.plugins.microbot.util.widget.Rs2Widget;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

public class KspSmartEnchantScript extends KspBreakAwareScript {
    private static final Logger LOG = LoggerFactory.getLogger(KspSmartEnchantScript.class);
    private static final int COINS=995;
    private static final int[] BASIC_STAVES={1381,1383,1385,1387};
    private final EnchantPriceService prices=new EnchantPriceService();
    private final Deque<EnchantGeOrder> buys=new ArrayDeque<>();
    private final Map<EnchantRecipe,Integer> produced=new EnumMap<>(EnchantRecipe.class);
    private volatile KspSmartEnchantConfig config;
    private volatile SmartEnchantState state=SmartEnchantState.STOPPED;
    private volatile String status="Stopped";
    private volatile EnchantQuote quote;
    private volatile long started, enchanted, estimatedProfit, buySpent, sellReceived, nextScan;
    private volatile double confirmedXp;
    private volatile int batch, bankCraftable, magicLevel, startingXp, actualXp;
    private volatile long coins;
    private EnchantGeOrder order;
    private EnchantRecipe saleRecipe;
    private int saleQty, startInput, startOutput, batchConfirmed, castFailures;
    private long lastCastAt, lastProgressAt, lastWalkAt, nextCastAttempt;
    private boolean walkOwned, castInitiated;
    private long restockBudget;

    public boolean run(KspSmartEnchantConfig settings) {
        config=settings; quote=null; order=null; saleRecipe=null; buys.clear(); produced.clear();
        started=System.currentTimeMillis(); enchanted=estimatedProfit=buySpent=sellReceived=coins=0;
        confirmedXp=0; startingXp=-1; actualXp=magicLevel=bankCraftable=batch=0; nextScan=0;
        lastWalkAt=0; walkOwned=false; restockBudget=0; castInitiated=false;
        state=SmartEnchantState.STARTING; status="Starting";
        mainScheduledFuture=scheduledExecutorService.scheduleWithFixedDelay(() -> {
            try {
                if (super.run() && Microbot.isLoggedIn()) tick();
            } catch (Exception ex) {
                if (KspBreakService.shouldPause()) { status="Paused for priority plugin"; return; }
                fail("Unexpected error; check logs");
                LOG.error("KSP Smart Enchant tick failed",ex);
            }
        },0,300,TimeUnit.MILLISECONDS);
        return true;
    }

    public void stopScript() {
        state=SmartEnchantState.STOPPED; status="Stopped";
        if (walkOwned && BankLocation.GRAND_EXCHANGE.getWorldPoint().equals(Rs2Walker.getCurrentTarget()))
            Rs2Walker.clearWalkingRoute("ksp_smart_enchant_stopped");
        walkOwned=false;
        // Never cancel or collect an offer during shutdown. The player can inspect and collect it.
        shutdown();
    }

    private void tick() {
        if (state==SmartEnchantState.ERROR || state==SmartEnchantState.STOPPED) return;
        magicLevel=Microbot.getClientThread().runOnClientThreadOptional(() -> Microbot.getClient().getRealSkillLevel(Skill.MAGIC)).orElse(0);
        int xp=Microbot.getClientThread().runOnClientThreadOptional(() -> Microbot.getClient().getSkillExperience(Skill.MAGIC)).orElse(-1);
        if (xp>=0) { if (startingXp<0) startingXp=xp; actualXp=Math.max(0,xp-startingXp); }
        WorldPoint player=Rs2Player.getWorldLocation();
        if (player==null) { status="Waiting for player"; return; }
        if (!KspSmartEnchantGeAccess.isInGrandExchange(player)) {
            if (order!=null) { status="Return to GE to reconcile the active offer"; return; }
            approachGe(); return;
        }
        if (walkOwned) {
            if (BankLocation.GRAND_EXCHANGE.getWorldPoint().equals(Rs2Walker.getCurrentTarget()))
                Rs2Walker.clearWalkingRoute("ksp_smart_enchant_arrived");
            walkOwned=false;
        }
        if (order!=null) { tickOrder(); return; } // always reconcile before other activity
        if (magicLevel<7) { status="Requires 7 Magic"; return; }
        if (!Rs2Magic.isSpellbook(Rs2Spellbook.MODERN)) { status="Switch to the standard spellbook"; return; }
        switch (state) {
            case STARTING: state=SmartEnchantState.SCANNING_MARKET; break;
            case SCANNING_MARKET: scan(); break;
            case PREPARING_BATCH: prepare(); break;
            case ENCHANTING: enchant(); break;
            case RESTOCKING: restock(); break;
            case SELLING_OUTPUT: sell(); break;
            case WAITING: if (System.currentTimeMillis()>=nextScan) state=SmartEnchantState.SCANNING_MARKET; break;
            default: break;
        }
    }

    private void approachGe() {
        status="Walking to Grand Exchange";
        if (System.currentTimeMillis()-lastWalkAt<5000) return;
        // Do not redirect a walking route that another plugin owns.
        WorldPoint target=Rs2Walker.getCurrentTarget();
        if (target!=null && !BankLocation.GRAND_EXCHANGE.getWorldPoint().equals(target)) {
            status="Waiting for another walking route"; return;
        }
        lastWalkAt=System.currentTimeMillis(); walkOwned=true;
        Rs2GrandExchange.walkToGrandExchange();
    }

    private boolean members() { return Rs2Player.isMember() && Rs2Player.isInMemberWorld(); }
    private int weapon() {
        Rs2ItemModel m=Rs2Equipment.get(EquipmentInventorySlot.WEAPON);
        return m==null?-1:m.getId();
    }

    private List<Integer> candidateStaves() {
        List<Integer> ids=new ArrayList<>(); ids.add(weapon());
        if (config.equipBankedStaff())
            for (int id:BASIC_STAVES) if (!ids.contains(id) && Rs2Bank.count(id)>0) ids.add(id);
        return ids;
    }

    private void scan() {
        if (!ensureBank() || !cleanInventory()) return;
        prices.refresh();
        coins=total(COINS); batch=bankCraftable=0; quote=null;
        if (!prices.available()) { waitFor("Live market data unavailable"); return; }
        EnchantRecipe fixed=config.recipeSelection();
        boolean mem=members();
        if (fixed!=EnchantRecipe.AUTOMATIC && !fixed.available(magicLevel,mem)) {
            waitFor(fixed+" requires Magic "+fixed.tier.level+(fixed.membersOnly?" and membership":"")); return;
        }
        List<Integer> staves=candidateStaves();
        Map<Integer,Long> stock=new java.util.HashMap<>();
        java.util.function.IntToLongFunction banked=id -> stock.computeIfAbsent(id,this::total);
        EnchantQuote bestStock=null,bestMarket=null;
        long budget=Math.max(0,coins-config.cashReserve())*config.maxSpendPercent()/100L;
        for (EnchantRecipe recipe:EnchantRecipe.values()) {
            if (!recipe.available(magicLevel,mem) || (fixed!=EnchantRecipe.AUTOMATIC && recipe!=fixed)) continue;
            for (int staff:staves) {
                EnchantQuote q=prices.quote(recipe,staff,config);
                if (q==null) continue;
                long craftable=q.craftable(banked);
                if (craftable>0 && (permitted(q)||config.useLossMakingBankStock()) && better(q,bestStock)) bestStock=q;
                if (config.buyMissingInputs() && permitted(q) && q.affordable(budget,config.maxRestock(),banked)>=config.minRestock()
                        && better(q,bestMarket)) bestMarket=q;
            }
        }
        if (bestStock!=null) {
            quote=bestStock; bankCraftable=cap(bestStock.craftable(this::total));
            state=SmartEnchantState.PREPARING_BATCH; status="Using owned inputs: "+quote.recipe; return;
        }
        // Always turn produced stock into spendable capital before another purchase.
        if (chooseSale()) { state=SmartEnchantState.SELLING_OUTPUT; status="Selling "+saleRecipe; return; }
        if (hasPendingSale()) { waitFor("Output stock is waiting for a fresh sale quote"); return; }
        if (bestMarket!=null) {
            quote=bestMarket; state=SmartEnchantState.RESTOCKING; status="Selected "+quote.recipe;
            LOG.info("Smart Enchant selected {} | profit={} ROI={} GP/h={} XP/h={} staff={}",
                quote.recipe,quote.profit,quote.roi,quote.gpHour,quote.xpHour,quote.staffId);
        } else {
            waitFor(config.buyMissingInputs()?"No eligible profitable/affordable recipe":"No complete eligible bank stock");
        }
    }

    private boolean better(EnchantQuote candidate, EnchantQuote current) {
        if (current==null) return true;
        double a=candidate.score(config.priority()),b=current.score(config.priority());
        return a>b || (a==b && candidate.gpHour>current.gpHour);
    }

    private boolean permitted(EnchantQuote q) {
        return q.meets(config) || (config.recipeSelection()!=EnchantRecipe.AUTOMATIC && config.allowLossInFixedMode());
    }

    private boolean ensureStaff() {
        if (quote==null) return false;
        int target=quote.staffId;
        if (target==weapon()) return true;
        if (!config.equipBankedStaff() || !Arrays.stream(BASIC_STAVES).anyMatch(i -> i==target) || Rs2Bank.count(target)<=0) {
            state=SmartEnchantState.SCANNING_MARKET; status="Staff changed; rescanning"; return false;
        }
        status="Equipping banked "+name(target);
        return Rs2Bank.withdrawAndEquip(target) && sleepUntil(() -> weapon()==target,4000);
    }

    private void prepare() {
        if (quote==null) { state=SmartEnchantState.SCANNING_MARKET; return; }
        if (!ensureBank() || !bankMode(true)) return;
        if (batch==0) {
            if (!ensureStaff()) return;
            if (config.bankWholeInventory() && !cleanInventory()) return;
            prices.refresh();
            EnchantQuote live=prices.quote(quote.recipe,weapon(),config);
            if (live==null || (!permitted(live) && !config.useLossMakingBankStock())) { state=SmartEnchantState.SCANNING_MARKET; return; }
            quote=live;
            bankCraftable=cap(quote.craftable(this::total));
            if (bankCraftable<=0) { state=SmartEnchantState.SCANNING_MARKET; return; }
            int stacks=0;
            for (int id:quote.requirements.keySet()) if (id!=quote.recipe.inputId && qty(id)==0) stacks++;
            batch=Math.min(bankCraftable,Math.max(0,Rs2Inventory.emptySlotCount()-stacks+qty(quote.recipe.inputId)));
            if (batch<=0) { waitFor("Not enough inventory space for runes and jewellery"); return; }
        }
        if (quote.staffId!=weapon()) { batch=0; state=SmartEnchantState.SCANNING_MARKET; return; }
        // Preserve partially prepared batches; no deposit/withdraw loop after a failed action.
        for (Map.Entry<Integer,Integer> e:quote.requirements.entrySet()) {
            int target=batch*e.getValue();
            if (qty(e.getKey())<target) {
                if (total(e.getKey())<target) { batch=0; state=SmartEnchantState.SCANNING_MARKET; return; }
                status="Withdrawing "+name(e.getKey());
                int need=target-qty(e.getKey());
                if (Rs2Bank.withdrawX(e.getKey(),need)) sleepUntil(() -> qty(e.getKey())>=target,4000);
                return;
            }
        }
        Rs2Bank.closeBank();
        if (!sleepUntil(() -> !Rs2Bank.isOpen(),3000)) return;
        startInput=qty(quote.recipe.inputId); startOutput=qty(quote.recipe.outputId); batchConfirmed=0;
        castFailures=0; castInitiated=false; lastCastAt=lastProgressAt=nextCastAttempt=0;
        state=SmartEnchantState.ENCHANTING; status="Enchanting "+quote.recipe;
    }

    private void enchant() {
        if (quote==null) { state=SmartEnchantState.SCANNING_MARKET; return; }
        int input=qty(quote.recipe.inputId),output=qty(quote.recipe.outputId);
        int converted=Math.min(Math.max(0,startInput-input),Math.max(0,output-startOutput));
        int made=Math.max(0,converted-batchConfirmed);
        if (made>0) {
            batchConfirmed+=made; enchanted+=made; confirmedXp+=made*quote.recipe.tier.xp;
            estimatedProfit+=made*quote.profit; produced.merge(quote.recipe,made,Integer::sum);
            lastProgressAt=System.currentTimeMillis(); castFailures=0;
        }
        if (Rs2Bank.isOpen() || Rs2GrandExchange.isOpen() || quote.staffId!=weapon() || input<=0
                || quote.requirements.entrySet().stream().anyMatch(e -> qty(e.getKey())<e.getValue())) {
            batch=0; state=SmartEnchantState.SCANNING_MARKET; status="Batch complete / reconciling bank"; return;
        }
        long now=System.currentTimeMillis();
        if (now<nextCastAttempt) return;
        if (castInitiated) {
            if (config.activeCasting()) {
                // A manual recast must wait at least the three-tick interval.
                if (now-lastCastAt<1800 || (lastProgressAt<lastCastAt && now-lastCastAt<5500)) return;
            } else if (now-Math.max(lastProgressAt,lastCastAt)<6500) return;
            if (lastProgressAt<lastCastAt && ++castFailures>=3) {
                fail("Enchant cast not confirmed; check spellbook, filters, and runes"); return;
            }
        }
        Rs2ItemModel item=Rs2Inventory.get(quote.recipe.inputId);
        if (item==null || item.isNoted()) { batch=0; state=SmartEnchantState.SCANNING_MARKET; return; }
        nextCastAttempt=now+1200;
        status="Casting "+quote.recipe.tier.spell.getName();
        int expectedWidget=quote.recipe.tier.spell.getMagicAction().getWidgetId();
        if (!Rs2Magic.quickCast(quote.recipe.tier.spell)) {
            if (++castFailures>=3) fail("Cannot select enchant spell; check standard spellbook and filters");
            return;
        }
        boolean selected=sleepUntil(() -> Microbot.getClientThread().runOnClientThreadOptional(() -> {
            Widget w=Microbot.getClient().getSelectedWidget();
            return Microbot.getClient().isWidgetSelected() && w!=null && w.getId()==expectedWidget;
        }).orElse(false),2500);
        if (!selected || !Rs2Inventory.interact(item,"Cast")) {
            if (++castFailures>=3) fail("Spell target not confirmed");
            return;
        }
        lastCastAt=System.currentTimeMillis(); castInitiated=true;
    }

    private boolean chooseSale() {
        if (!config.autoSellOutput()) return false;
        EnchantRecipe fixed=config.recipeSelection();
        for (EnchantRecipe r:EnchantRecipe.values()) {
            if (r.tier==null || (fixed!=EnchantRecipe.AUTOMATIC && r!=fixed) || (r.membersOnly&&!members())) continue;
            int owned=cap(total(r.outputId));
            int wanted=config.sellExistingOutputs()?owned:Math.min(owned,produced.getOrDefault(r,0));
            if (wanted>0 && prices.sell(r.outputId,config)>0) { saleRecipe=r; saleQty=wanted; return true; }
        }
        return false;
    }

    private boolean hasPendingSale() {
        if (!config.autoSellOutput()) return false;
        EnchantRecipe fixed=config.recipeSelection();
        for (EnchantRecipe r:EnchantRecipe.values()) {
            if (r.tier==null || (fixed!=EnchantRecipe.AUTOMATIC && r!=fixed) || (r.membersOnly&&!members())) continue;
            if (total(r.outputId)>0 && (config.sellExistingOutputs() || produced.getOrDefault(r,0)>0)) return true;
        }
        return false;
    }

    private void sell() {
        if (saleRecipe==null || !config.autoSellOutput()) { state=SmartEnchantState.SCANNING_MARKET; return; }
        if (!ensureBank()) return;
        prices.refresh();
        int price=prices.sell(saleRecipe.outputId,config);
        if (price<=0) { saleRecipe=null; waitFor("Sale quote unavailable"); return; }
        int noted=Rs2ItemModel.getNotedId(saleRecipe.outputId);
        if (noted<=0 || noted==saleRecipe.outputId) { fail("Output cannot be withdrawn as a note"); return; }
        if (!bankMode(false)) return;
        if (qty(noted)<saleQty) {
            int missing=saleQty-qty(noted);
            if (Rs2Bank.count(saleRecipe.outputId)<missing) { saleRecipe=null; state=SmartEnchantState.SCANNING_MARKET; return; }
            status="Withdrawing noted "+saleRecipe;
            if (Rs2Bank.withdrawX(saleRecipe.outputId,missing)) sleepUntil(() -> qty(noted)>=saleQty,4000);
            return;
        }
        Rs2Bank.closeBank();
        if (!sleepUntil(() -> !Rs2Bank.isOpen(),3000)) return;
        order=new EnchantGeOrder(false,saleRecipe.outputId,saleQty,price,saleRecipe);
    }

    private void restock() {
        if (quote==null || !config.buyMissingInputs()) { buys.clear(); state=SmartEnchantState.SCANNING_MARKET; return; }
        if (buys.isEmpty()) {
            if (!ensureBank() || !bankMode(true) || !ensureStaff()) return;
            prices.refresh();
            EnchantQuote live=prices.quote(quote.recipe,weapon(),config);
            if (live==null || !permitted(live) || !live.recipe.available(magicLevel,members())) {
                state=SmartEnchantState.SCANNING_MARKET; return;
            }
            quote=live; coins=total(COINS);
            if (quote.craftable(this::total)>0) { state=SmartEnchantState.PREPARING_BATCH; return; }
            restockBudget=Math.max(0,coins-config.cashReserve())*config.maxSpendPercent()/100L;
            int target=quote.affordable(restockBudget,config.maxRestock(),this::total);
            if (target<config.minRestock()) { waitFor("Insufficient spendable cash"); return; }
            // Buy affordable complete batches. Runes are bought first; existing stock is credited.
            List<Integer> ids=new ArrayList<>(quote.requirements.keySet());
            ids.sort((a,b)->Boolean.compare(a==quote.recipe.inputId,b==quote.recipe.inputId));
            long sum=0;
            for (int id:ids) {
                int missing=cap(Math.max(0L,(long)target*quote.requirements.get(id)-total(id)));
                if (missing>0) { int price=quote.buyPrices.get(id); buys.add(new EnchantGeOrder(true,id,missing,price,null)); sum+=(long)missing*price; }
            }
            if (sum>restockBudget || buys.isEmpty()) { buys.clear(); state=SmartEnchantState.SCANNING_MARKET; return; }
            final long totalOrderCost=sum;
            if (qty(COINS)<totalOrderCost) {
                if (Rs2Bank.count(COINS)<=0 || !Rs2Bank.withdrawAll(COINS)
                        || !sleepUntil(() -> qty(COINS)>=totalOrderCost,4000)) { buys.clear(); return; }
            }
            Rs2Bank.closeBank();
            if (!sleepUntil(() -> !Rs2Bank.isOpen(),3000)) { buys.clear(); return; }
        }
        prices.refresh();
        EnchantQuote live=prices.quote(quote.recipe,weapon(),config);
        if (live==null || !permitted(live) || quote.staffId!=weapon() || !quote.recipe.available(magicLevel,members())
                || (config.recipeSelection()!=EnchantRecipe.AUTOMATIC && config.recipeSelection()!=quote.recipe)) {
            buys.clear(); state=SmartEnchantState.SCANNING_MARKET; return;
        }
        EnchantGeOrder next=buys.peek();
        Integer currentPrice=live.buyPrices.get(next.id);
        if (currentPrice==null || currentPrice>next.price) { buys.clear(); state=SmartEnchantState.SCANNING_MARKET; return; }
        next.price=currentPrice;
        if ((long)next.quantity*next.price>restockBudget) {
            buys.clear(); waitFor("Cash budget changed; replanning"); return;
        }
        if ((long)next.quantity*next.price>qty(COINS)) { buys.clear(); state=SmartEnchantState.SCANNING_MARKET; return; }
        order=next;
    }

    private void tickOrder() {
        EnchantGeOrder o=order;
        if (!ensureGe()) return;
        Map<GrandExchangeSlots,EnchantGeOrder.Snapshot> slots=offers();
        if (slots.isEmpty()) { status="Waiting for GE slot data"; return; }
        if (o.submittedAt==0) {
            prices.refresh();
            if (o.buy) {
                EnchantQuote live=quote==null?null:prices.quote(quote.recipe,weapon(),config);
                if (!config.buyMissingInputs() || live==null || !permitted(live)
                        || weapon()!=quote.staffId || !live.recipe.available(magicLevel,members())
                        || (config.recipeSelection()!=EnchantRecipe.AUTOMATIC && config.recipeSelection()!=live.recipe)
                        || !live.buyPrices.containsKey(o.id) || live.buyPrices.get(o.id)>o.price) {
                    order=null; buys.clear(); waitFor("Restock quote/config changed before offer"); return;
                }
                o.price=live.buyPrices.get(o.id);
                if ((long)o.quantity*o.price>restockBudget || (long)o.quantity*o.price>qty(COINS)) {
                    order=null; buys.clear(); waitFor("Insufficient cash before offer"); return;
                }
            } else {
                if (!config.autoSellOutput() || (config.recipeSelection()!=EnchantRecipe.AUTOMATIC && config.recipeSelection()!=o.saleRecipe)) {
                    order=null; saleRecipe=null; state=SmartEnchantState.SCANNING_MARKET; return;
                }
                int freshPrice=prices.sell(o.id,config);
                int noted=Rs2ItemModel.getNotedId(o.id);
                if (freshPrice<=0 || noted<=0 || qty(noted)<o.quantity) {
                    order=null; saleRecipe=null; waitFor("Sale quote or noted stock changed"); return;
                }
                o.price=freshPrice;
            }
            o.emptyBefore.clear();
            for (Map.Entry<GrandExchangeSlots,EnchantGeOrder.Snapshot> e:slots.entrySet())
                if (e.getValue().empty()) o.emptyBefore.add(e.getKey());
            if (o.emptyBefore.isEmpty()) { status="Waiting for a free GE slot"; return; }
            GrandExchangeSlots intended=o.emptyBefore.iterator().next();
            if (o.buy) { o.emptyBefore.clear(); o.emptyBefore.add(intended); }
            status=(o.buy?"Buying ":"Selling ")+name(o.id);
            o.submittedAt=System.currentTimeMillis();
            try {
                Rs2GrandExchange.processOffer(GrandExchangeRequest.builder().slot(intended)
                    .action(o.buy?GrandExchangeAction.BUY:GrandExchangeAction.SELL)
                    .itemName(name(o.id)).exact(true).quantity(o.quantity).price(o.price).closeAfterCompletion(false).build());
            } catch (RuntimeException ex) {
                LOG.warn("Offer submission returned an error; checking observed slots before any retry",ex);
            }
            return;
        }
        if (o.slot==null) {
            List<GrandExchangeSlots> matches=new ArrayList<>();
            for (GrandExchangeSlots s:o.emptyBefore) if (o.matches(slots.get(s))) matches.add(s);
            if (matches.size()>1) { fail("Ambiguous GE offer; inspect manually"); return; }
            if (matches.size()==1) o.slot=matches.get(0);
            else {
                if (System.currentTimeMillis()-o.submittedAt>10_000) fail("GE submission unconfirmed; inspect GE before restarting");
                else status="Waiting for verified GE placement";
                return;
            }
        }
        EnchantGeOrder.Snapshot s=slots.get(o.slot);
        if (s==null) return;
        if (s.empty()) {
            if (o.collectionStarted && o.terminal!=null) finishOrder(o,o.terminal);
            else fail("Owned GE slot changed unexpectedly; inspect manually");
            return;
        }
        if (!o.matches(s)) { fail("GE slot ownership changed; no further interaction"); return; }
        if (!o.active(s)) {
            o.terminal=s; o.collectionStarted=true; status="Collecting owned GE offer";
            Rs2GrandExchange.collectOffer(o.slot,true);
            if (sleepUntil(() -> { EnchantGeOrder.Snapshot observed=offers().get(o.slot); return observed!=null&&observed.empty(); },5000))
                finishOrder(o,s);
            return;
        }
        long elapsed=System.currentTimeMillis()-o.submittedAt;
        status=(o.buy?"Buying ":"Selling ")+name(o.id)+" "+s.filled+"/"+o.quantity;
        if (elapsed>=config.offerTimeout()*1000L && System.currentTimeMillis()-o.lastAbortAt>=6000) {
            if (++o.abortAttempts>3) { fail("GE abort unconfirmed; inspect owned offer manually"); return; }
            Widget w=Rs2Widget.getWidget(InterfaceID.GeOffers.INDEX_0 + o.slot.ordinal());
            if (w==null || w.getBounds()==null) { o.abortAttempts--; return; }
            o.lastAbortAt=System.currentTimeMillis();
            // The Microbot cancelSpecificOffers helper collects ALL offers; abort this owned slot only.
            Microbot.doInvoke(new NewMenuEntry().option("Abort offer").target("").identifier(2)
                .type(MenuAction.CC_OP).param0(2).param1(w.getId()).itemId(-1).forceLeftClick(false),w.getBounds());
            status="Timed out; cancelling owned offer only";
        }
    }

    private Map<GrandExchangeSlots,EnchantGeOrder.Snapshot> offers() {
        return Microbot.getClientThread().runOnClientThreadOptional(() -> {
            Map<GrandExchangeSlots,EnchantGeOrder.Snapshot> out=new EnumMap<>(GrandExchangeSlots.class);
            GrandExchangeOffer[] all=Microbot.getClient().getGrandExchangeOffers();
            if (all==null) return out;
            int limit=Math.min(Math.min(all.length,GrandExchangeSlots.values().length),members()?8:3);
            for (int i=0;i<limit;i++) out.put(GrandExchangeSlots.values()[i],new EnchantGeOrder.Snapshot(all[i]));
            return out;
        }).orElseGet(() -> new EnumMap<>(GrandExchangeSlots.class));
    }

    private void finishOrder(EnchantGeOrder o,EnchantGeOrder.Snapshot s) {
        order=null;
        if (o.buy) {
            buySpent+=s.spent; restockBudget=Math.max(0,restockBudget-(long)o.quantity*o.price);
            buys.poll();
            if (s.filled<o.quantity) { buys.clear(); waitFor(s.filled==0?"No buy fill; retry after market recheck":"Partial buy collected; replanning"); }
            else if (buys.isEmpty()) { state=SmartEnchantState.SCANNING_MARKET; status="Inputs collected"; }
            else { state=SmartEnchantState.RESTOCKING; status="Input collected"; }
        } else {
            sellReceived+=s.spent;
            if (o.saleRecipe!=null) produced.computeIfPresent(o.saleRecipe,(r,n)->Math.max(0,n-s.filled));
            saleRecipe=null; saleQty=0;
            if (s.filled<o.quantity) waitFor("Sale partial/timeout; replanning");
            else { state=SmartEnchantState.SCANNING_MARKET; status="Output sold"; }
        }
    }

    private boolean ensureBank() {
        if (Rs2Bank.isOpen()) return true;
        if (Rs2GrandExchange.isOpen()) { Rs2GrandExchange.closeExchange(); return false; }
        status="Opening GE banker";
        return KspSmartEnchantGeAccess.openLocalBank() && sleepUntil(Rs2Bank::isOpen,5000);
    }

    private boolean bankMode(boolean items) {
        if (!Rs2Bank.isOpen()) return false;
        if (Rs2Bank.hasWithdrawAsItem()==items) return true;
        if (items) Rs2Bank.setWithdrawAsItem(); else Rs2Bank.setWithdrawAsNote();
        return sleepUntil(() -> Rs2Bank.isOpen() && Rs2Bank.hasWithdrawAsItem()==items,3000);
    }

    private boolean cleanInventory() {
        if (!Rs2Bank.isOpen()) return false;
        if (config.bankWholeInventory()) {
            if (Rs2Inventory.emptySlotCount()==28) return true;
            status="Depositing inventory"; Rs2Bank.depositAll();
            return sleepUntil(() -> Rs2Inventory.emptySlotCount()==28,4000);
        }
        Set<Integer> ids=new HashSet<>(); ids.add(COINS);
        for (Runes r:Runes.values()) ids.add(r.getItemId());
        for (EnchantRecipe r:EnchantRecipe.values()) if (r.tier!=null) { ids.add(r.inputId); ids.add(r.outputId); }
        java.util.function.Predicate<Rs2ItemModel> supported=m -> ids.contains(m.getId()) || (m.isNoted()&&ids.contains(m.getUnNotedId()));
        if (Rs2Inventory.get(supported)==null) return true;
        status="Depositing supported inventory";
        Rs2Bank.depositAll(supported);
        return sleepUntil(() -> Rs2Inventory.get(supported)==null,4000);
    }

    private boolean ensureGe() {
        if (Rs2Bank.isOpen()) { Rs2Bank.closeBank(); return false; }
        if (!Rs2GrandExchange.isOpen()) {
            status="Opening GE clerk";
            if (!KspSmartEnchantGeAccess.openLocalExchange() || !sleepUntil(Rs2GrandExchange::isOpen,5000)) return false;
        }
        if (!Rs2GrandExchange.isOfferScreenOpen() && !Rs2Widget.isWidgetVisible(InterfaceID.GeOffers.SETUP)) return true;
        Rs2GrandExchange.backToOverview();
        return sleepUntil(() -> Rs2GrandExchange.isOpen()&&!Rs2GrandExchange.isOfferScreenOpen()&&!Rs2Widget.isWidgetVisible(InterfaceID.GeOffers.SETUP),3000);
    }

    private int qty(int id) { return Math.max(0,Rs2Inventory.itemQuantity(id)); }
    private long total(int id) { return Math.max(0,Rs2Bank.count(id))+(long)qty(id); }
    private static int cap(long n) { return (int)Math.max(0,Math.min(Integer.MAX_VALUE,n)); }
    private String name(int id) {
        return Microbot.getClientThread().runOnClientThreadOptional(() -> Microbot.getClient().getItemDefinition(id).getName()).orElse("Item "+id);
    }
    private void waitFor(String reason) { state=SmartEnchantState.WAITING; status=reason; batch=0; nextScan=System.currentTimeMillis()+config.priceRefresh()*1000L; }
    private void fail(String reason) { state=SmartEnchantState.ERROR; status=reason; LOG.warn("Smart Enchant stopped safely: {}",reason); }
    SmartEnchantState getState() { return state; }
    String getStatus() { return status; }
    EnchantQuote getQuote() { return quote; }
    long getEnchanted() { return enchanted; }
    long getEstimatedProfit() { return estimatedProfit; }
    double getConfirmedXp() { return confirmedXp; }
    int getActualXp() { return actualXp; }
    int getMagicLevel() { return magicLevel; }
    long getBuySpent() { return buySpent; }
    long getSellReceived() { return sellReceived; }
    long getCoins() { return coins; }
    int getBatch() { return batch; }
    int getBankCraftable() { return bankCraftable; }
    long getRuntime() { return Math.max(1,System.currentTimeMillis()-started); }
    long hourly(long n) { return Math.round(n*3600000.0/getRuntime()); }
}
