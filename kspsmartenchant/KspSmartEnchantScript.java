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
import net.runelite.client.plugins.microbot.util.keyboard.Rs2Keyboard;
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
    // Microbot 2.6.74's GE helper reads these exact setup values.
    private static final int GE_PRICE_X_CHILD=12, GE_PRICE_INPUT=10616876, GE_SETUP_PRICE_VARP=5753, GE_SETUP_QUANTITY_VARBIT=4396;
    private static final int GE_OVERVIEW_COLLECT=30474246;
    private static final int[] BASIC_STAVES={1381,1383,1385,1387};
    private final EnchantPriceService prices=new EnchantPriceService();
    // The full outstanding buy plan (queued, live, or terminal awaiting collection).
    private final Deque<EnchantGeOrder> buys=new ArrayDeque<>();
    private final Map<GrandExchangeSlots,EnchantGeOrder> activeOrders=new EnumMap<>(GrandExchangeSlots.class);
    private final Map<EnchantRecipe,Integer> produced=new EnumMap<>(EnchantRecipe.class);
    private volatile KspSmartEnchantConfig config;
    private volatile SmartEnchantState state=SmartEnchantState.STOPPED;
    private volatile String status="Stopped";
    private volatile EnchantQuote quote, marketPreview;
    private volatile String marketSource="-";
    private volatile int quotedRoutes, eligibleRoutes;
    private volatile long spendable;
    private volatile long started, enchanted, estimatedProfit, buySpent, sellReceived, nextScan;
    private volatile double confirmedXp;
    private volatile int batch, bankCraftable, magicLevel, startingXp, actualXp;
    private volatile long coins;
    // Only one UI submission can be unconfirmed at any time; many offers may be live.
    private EnchantGeOrder submission;
    private long collectionIssuedAt;
    private int collectionAttempts;
    private String replanReason;
    private EnchantRecipe saleRecipe;
    private int saleQty, startInput, startOutput, batchConfirmed, castFailures;
    private long lastCastAt, lastProgressAt, lastWalkAt, nextCastAttempt;
    private boolean walkOwned, castInitiated;
    private long restockBudget;

    public boolean run(KspSmartEnchantConfig settings) {
        config=settings; quote=marketPreview=null; marketSource="-"; quotedRoutes=eligibleRoutes=0; spendable=0; submission=null; saleRecipe=null; buys.clear(); activeOrders.clear(); produced.clear();
        collectionIssuedAt=0; collectionAttempts=0; replanReason=null;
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
            if (hasGeWork()) { status="Return to GE to reconcile pending offers"; return; }
            approachGe(); return;
        }
        if (walkOwned) {
            if (BankLocation.GRAND_EXCHANGE.getWorldPoint().equals(Rs2Walker.getCurrentTarget()))
                Rs2Walker.clearWalkingRoute("ksp_smart_enchant_arrived");
            walkOwned=false;
        }
        if (hasGeWork()) { tickOrders(); return; } // always reconcile before other activity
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
        prices.refresh(config);
        coins=total(COINS); batch=bankCraftable=0; quote=marketPreview=null;
        quotedRoutes=eligibleRoutes=0;
        marketSource=net.runelite.client.plugins.microbot.kspsupport.KspGePrices.selected(config.priceSource()).toString();
        spendable=Math.max(0,coins-config.cashReserve())*config.maxSpendPercent()/100L;
        if (!prices.available(config)) { waitFor("Market prices unavailable",3); return; }
        EnchantRecipe fixed=config.recipeSelection();
        boolean mem=members();
        if (fixed!=EnchantRecipe.AUTOMATIC && !fixed.available(magicLevel,mem)) {
            waitFor(fixed+" requires Magic "+fixed.tier.level+(fixed.membersOnly?" and membership":"")); return;
        }
        List<Integer> staves=candidateStaves();
        Map<Integer,Long> stock=new java.util.HashMap<>();
        java.util.function.IntToLongFunction banked=id -> stock.computeIfAbsent(id,this::total);
        EnchantQuote bestStock=null,bestMarket=null;
        long budget=spendable;
        boolean marginPassed=false;
        for (EnchantRecipe recipe:EnchantRecipe.values()) {
            if (!recipe.available(magicLevel,mem) || (fixed!=EnchantRecipe.AUTOMATIC && recipe!=fixed)) continue;
            for (int staff:staves) {
                eligibleRoutes++;
                EnchantQuote q=prices.quote(recipe,staff,config);
                if (q==null) continue;
                quotedRoutes++;
                if (marketPreview==null || q.profit>marketPreview.profit) marketPreview=q;
                if (permitted(q)) marginPassed=true;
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
            if (eligibleRoutes==0) waitFor("No eligible recipes");
            else if (quotedRoutes==0) waitFor("Missing market prices",3);
            else if (!marginPassed) waitFor("Best route below profit gate");
            else if (!config.buyMissingInputs()) waitFor("No complete eligible bank stock");
            else waitFor("Profitable route below minimum restock");
            EnchantQuote preview=marketPreview;
            if (preview!=null) LOG.info("Smart Enchant scan | source={} valid={}/{} recipe={} staff={} input={} sale={} tax={} profit={} ROI={} budget={} status={}",
                marketSource,quotedRoutes,eligibleRoutes,preview.recipe,preview.staffId,preview.inputCost,preview.sellPrice,preview.tax,preview.profit,preview.roi,spendable,status);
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
            prices.refresh(config);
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
        // Load every paid rune stack with Withdraw-All, BEFORE unstackable jewellery.
        // On a partial batch, leave the loaded runes alone and resume from observed stock.
        for (int id:quote.runeIds()) {
            int banked=Math.max(0,Rs2Bank.count(id));
            if (total(id)<quote.requirements.get(id)) {
                batch=0; state=SmartEnchantState.SCANNING_MARKET; return;
            }
            if (banked>0) {
                if (Rs2Inventory.emptySlotCount()==0) {
                    waitFor("No inventory space for rune stack"); return;
                }
                int expected=cap(total(id));
                status="Withdrawing all "+name(id);
                if (Rs2Bank.withdrawAll(id)) sleepUntil(() -> qty(id)>=expected,4000);
                return;
            }
        }
        int inputId=quote.recipe.inputId;
        int banked=Math.max(0,Rs2Bank.count(inputId));
        if (banked>0 && Rs2Inventory.emptySlotCount()>0) {
            int expected=qty(inputId)+Math.min(banked,Rs2Inventory.emptySlotCount());
            status="Withdrawing all "+name(inputId);
            if (Rs2Bank.withdrawAll(inputId)) sleepUntil(() -> qty(inputId)>=expected,4000);
            return;
        }
        // Withdraw-All can leave more jewellery than the rune supply supports; cast only
        // the confirmed capacity and return unused jewellery to the bank on the next scan.
        batch=cap(quote.craftable(id -> qty(id)));
        if (batch<=0) { waitFor("No complete inventory batch"); return; }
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
        if (!Rs2Magic.cast(quote.recipe.tier.spell.getMagicAction())) {
            LOG.warn("Enchant spell selection failed | spell={} widget={} attempt={}", quote.recipe.tier.spell.getName(), expectedWidget, castFailures+1);
            if (++castFailures>=3) fail("Cannot select enchant spell; check standard spellbook and filters");
            return;
        }
        boolean selected=sleepUntil(() -> Microbot.getClientThread().runOnClientThreadOptional(() -> {
            Widget w=Microbot.getClient().getSelectedWidget();
            return Microbot.getClient().isWidgetSelected() && w!=null && w.getId()==expectedWidget;
        }).orElse(false),2500);
        if (!selected || !Rs2Inventory.interact(item,"Use")) {
            LOG.warn("Enchant target failed | selected={} item={} attempt={}", selected, quote.recipe.inputId, castFailures+1);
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
        prices.refresh(config);
        int price=prices.sell(saleRecipe.outputId,config);
        if (price<=0) { saleRecipe=null; waitFor("Sale quote unavailable"); return; }
        int noted=Rs2ItemModel.getNotedId(saleRecipe.outputId);
        if (noted<=0 || noted==saleRecipe.outputId) { fail("Output cannot be withdrawn as a note"); return; }
        if (!bankMode(false)) return;
        if (qty(noted)<saleQty) {
            int missing=saleQty-qty(noted);
            if (Rs2Bank.count(saleRecipe.outputId)<missing) { saleRecipe=null; state=SmartEnchantState.SCANNING_MARKET; return; }
            status="Withdrawing noted "+saleRecipe;
            boolean withdrawn=Rs2Bank.count(saleRecipe.outputId)==missing
                ? Rs2Bank.withdrawAll(saleRecipe.outputId) : Rs2Bank.withdrawX(saleRecipe.outputId,missing);
            if (withdrawn) sleepUntil(() -> qty(noted)>=saleQty,4000);
            return;
        }
        Rs2Bank.closeBank();
        if (!sleepUntil(() -> !Rs2Bank.isOpen(),3000)) return;
        submission=new EnchantGeOrder(false,saleRecipe.outputId,saleQty,price,saleRecipe);
    }

    private void restock() {
        if (quote==null || !config.buyMissingInputs()) { buys.clear(); state=SmartEnchantState.SCANNING_MARKET; return; }
        if (buys.isEmpty()) {
            if (!ensureBank() || !bankMode(true) || !ensureStaff()) return;
            prices.refresh(config);
            EnchantQuote live=prices.quote(quote.recipe,weapon(),config);
            if (live==null || !permitted(live) || !live.recipe.available(magicLevel,members())) {
                state=SmartEnchantState.SCANNING_MARKET; return;
            }
            quote=live; coins=total(COINS);
            if (quote.craftable(this::total)>0) { state=SmartEnchantState.PREPARING_BATCH; return; }
            restockBudget=Math.max(0,coins-config.cashReserve())*config.maxSpendPercent()/100L;
            int target=quote.affordable(restockBudget,config.maxRestock(),this::total);
            int buffered=quote.affordable(restockBudget*95/100,config.maxRestock(),this::total);
            if (buffered>=config.minRestock()) target=buffered;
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
            final long fundedCost=sum+config.cashReserve();
            if (qty(COINS)<fundedCost) {
                if (Rs2Bank.count(COINS)<=0 || !Rs2Bank.withdrawAll(COINS)
                        || !sleepUntil(() -> qty(COINS)>=fundedCost,4000)) { buys.clear(); return; }
            }
            Rs2Bank.closeBank();
            if (!sleepUntil(() -> !Rs2Bank.isOpen(),3000)) { buys.clear(); return; }
        }
        status="Funded "+buys.size()+" input orders; opening GE";
    }

    private boolean hasGeWork() {
        return submission!=null || !activeOrders.isEmpty() || !buys.isEmpty() || collectionIssuedAt>0;
    }

    private int accountSlots() { return Rs2Player.isMember()?8:3; }

    /** Queue one input per available slot, without waiting for earlier fills. */
    private void tickOrders() {
        if (collectionIssuedAt>0) { reconcileCollection(); return; }
        if (submission!=null && submission.submittedAt>0) { reconcileSubmission(); return; }
        for (EnchantGeOrder o:activeOrders.values())
            if (o.pendingPrice>0) { reconcileModification(o); return; }
        if (!ensureGe()) return;
        Map<GrandExchangeSlots,EnchantGeOrder.Snapshot> slots=offers();
        if (!EnchantGeWave.coversSlots(slots,accountSlots())) { status="Waiting for GE slot data"; return; }

        // Every live order is reconciled, including completed orders we haven't collected yet.
        long now=System.currentTimeMillis();
        int done=0;
        for (Map.Entry<GrandExchangeSlots,EnchantGeOrder> entry:activeOrders.entrySet()) {
            EnchantGeOrder o=entry.getValue();
            EnchantGeOrder.Snapshot s=slots.get(entry.getKey());
            if (!EnchantGeWave.validOwned(o,s)) {
                fail("Owned GE slot changed unexpectedly; inspect manually"); return;
            }
            if (s.filled>o.lastFilled) o.submittedAt=now;
            o.lastFilled=s.filled; o.lastSpent=s.spent;
            if (!o.active(s)) {
                o.terminal=s; done++;
                if (o.buy && s.filled<o.quantity) discardUnsubmitted("Partial input order; replan after collecting the wave");
            }
        }

        EnchantGeOrder next=submission!=null?submission:EnchantGeWave.nextUnsubmitted(buys);
        GrandExchangeSlots free=EnchantGeWave.freeSlot(slots,activeOrders,accountSlots());
        // Prioritize filling unused slots even if earlier orders already finished.
        if (next!=null && free!=null) { submitOrder(next,free); return; }
        if (activeOrders.isEmpty()) {
            if (next!=null) status="Waiting for a free GE slot";
            else finishWave();
            return;
        }
        if (done==activeOrders.size()) {
            collectWave(slots);
            return;
        }

        status="GE inputs/offers: "+done+"/"+activeOrders.size()+" finished"
            +(next!=null?" | more inputs queued":"");
        // Only one UI edit/abort per tick, with independent timeout/progress per slot.
        for (Map.Entry<GrandExchangeSlots,EnchantGeOrder> entry:activeOrders.entrySet()) {
            EnchantGeOrder o=entry.getValue();
            EnchantGeOrder.Snapshot s=slots.get(entry.getKey());
            if (o.active(s) && now-o.submittedAt>=config.offerTimeout()*1000L
                    && now-o.lastAbortAt>=6000) {
                handleStalledOffer(o,s); return;
            }
        }
    }

    private void discardUnsubmitted(String reason) {
        buys.removeIf(o -> o.submittedAt==0);
        if (submission!=null && submission.buy && submission.submittedAt==0) submission=null;
        if (replanReason==null) replanReason=reason;
    }

    private void rejectSubmission(EnchantGeOrder o,String reason) {
        if (o.buy) discardUnsubmitted(reason);
        else { submission=null; saleRecipe=null; saleQty=0; replanReason=reason; }
        if (activeOrders.isEmpty()) finishWave();
        else status="Finishing existing GE offers before replanning";
    }

    private void submitOrder(EnchantGeOrder o,GrandExchangeSlots intended) {
        prices.refresh(config);
        if (o.buy) {
            EnchantQuote live=quote==null?null:prices.quote(quote.recipe,weapon(),config);
            if (!config.buyMissingInputs() || live==null || !permitted(live)
                    || weapon()!=quote.staffId || !live.recipe.available(magicLevel,members())
                    || (config.recipeSelection()!=EnchantRecipe.AUTOMATIC && config.recipeSelection()!=live.recipe)
                    || !live.buyPrices.containsKey(o.id)) {
                rejectSubmission(o,"Restock quote/config changed before offer"); return;
            }
            o.price=live.buyPrices.get(o.id);
            if (!permitted(live.withBuyPriceFloor(quote,o.id,o.price,config))) {
                rejectSubmission(o,"Restock cost after repricing no longer profitable"); return;
            }
            if (EnchantGeWave.outstandingCost(buys)>restockBudget
                    || EnchantGeWave.queuedCost(buys)>Math.max(0L,(long)qty(COINS)-config.cashReserve())) {
                rejectSubmission(o,"Insufficient cash for the remaining input orders"); return;
            }
        } else {
            if (!config.autoSellOutput() || (config.recipeSelection()!=EnchantRecipe.AUTOMATIC
                    && config.recipeSelection()!=o.saleRecipe)) {
                rejectSubmission(o,"Sale configuration changed"); return;
            }
            int freshPrice=prices.sell(o.id,config);
            int noted=Rs2ItemModel.getNotedId(o.id);
            if (freshPrice<=0 || noted<=0 || qty(noted)<o.quantity) {
                rejectSubmission(o,"Sale quote or noted stock changed"); return;
            }
            o.price=freshPrice;
        }
        // Price refresh may have taken time. Re-read all slots before making an offer.
        Map<GrandExchangeSlots,EnchantGeOrder.Snapshot> current=offers();
        if (!EnchantGeWave.coversSlots(current,accountSlots())) return;
        for (Map.Entry<GrandExchangeSlots,EnchantGeOrder> entry:activeOrders.entrySet()) {
            if (!EnchantGeWave.validOwned(entry.getValue(),current.get(entry.getKey()))) {
                fail("Owned GE slot changed before placing another order"); return;
            }
        }
        EnchantGeOrder.Snapshot target=current.get(intended);
        if (target==null || !target.empty() || activeOrders.containsKey(intended)
                || intended.ordinal()>=accountSlots() || KspBreakService.shouldPause()) return;
        o.emptyBefore.clear();
        if (o.buy) o.emptyBefore.add(intended);
        else for (Map.Entry<GrandExchangeSlots,EnchantGeOrder.Snapshot> e:current.entrySet())
            if (e.getKey().ordinal()<accountSlots() && e.getValue().empty() && !activeOrders.containsKey(e.getKey()))
                o.emptyBefore.add(e.getKey());
        if (o.emptyBefore.isEmpty()) return;
        String itemName=name(o.id);
        status=(o.buy?"Buying ":"Selling ")+itemName+" in GE slot "+(intended.ordinal()+1);
        submission=o; o.submittedAt=System.currentTimeMillis();
        try {
            Rs2GrandExchange.processOffer(GrandExchangeRequest.builder().slot(intended)
                .action(o.buy?GrandExchangeAction.BUY:GrandExchangeAction.SELL)
                .itemName(itemName).exact(true).quantity(o.quantity).price(o.price).closeAfterCompletion(false).build());
        } catch (RuntimeException ex) {
            LOG.warn("Offer submission returned an error; checking observed slots before any retry",ex);
        }
    }

    private void reconcileSubmission() {
        EnchantGeOrder o=submission;
        Map<GrandExchangeSlots,EnchantGeOrder.Snapshot> slots=offers();
        List<GrandExchangeSlots> matches=new ArrayList<>();
        for (GrandExchangeSlots slot:o.emptyBefore)
            if (!activeOrders.containsKey(slot) && o.matches(slots.get(slot))) matches.add(slot);
        if (matches.size()>1) { fail("Ambiguous GE offer; inspect manually"); return; }
        if (matches.size()==1) {
            o.slot=matches.get(0);
            EnchantGeOrder.Snapshot s=slots.get(o.slot);
            o.lastFilled=s.filled; o.lastSpent=s.spent; o.submittedAt=System.currentTimeMillis();
            activeOrders.put(o.slot,o);
            if (o.buy && quote!=null) quote=quote.withBuyPriceFloor(quote,o.id,o.price,config);
            submission=null;
            status="Placed "+name(o.id)+" | "+activeOrders.size()+" GE offers";
        } else if (System.currentTimeMillis()-o.submittedAt>10_000)
            fail("GE submission unconfirmed; inspect GE before restarting");
        else status="Waiting for verified GE placement";
    }

    private void reconcileModification(EnchantGeOrder o) {
        EnchantGeOrder.Snapshot observed=offers().get(o.slot);
        if (!o.modificationConfirmIssued) {
            // Never navigate away from an unresolved edit or submit another order.
            if (!geSetupOpen() && !gePriceInputOpen() && o.matches(observed)
                    && o.active(observed) && System.currentTimeMillis()-o.pendingAt>=3000) {
                o.clearModification();
                o.lastAbortAt=System.currentTimeMillis();
                status="Original GE offer verified; retry later";
                return;
            }
            if (System.currentTimeMillis()-o.pendingAt>15_000) {
                LOG.warn("GE edit interrupted | slot={} item={} observedState={} observedPrice={}",
                    o.slot,o.id,observed==null?null:observed.state,observed==null?0:observed.price);
                fail("GE edit interrupted; inspect open modification manually");
            } else status="Waiting for original GE offer after interrupted edit";
            return;
        }
        if (o.confirmsModification(observed)) {
            o.price=o.pendingPrice;
            o.modifyAttempts++; o.modifyFailures=0; o.submittedAt=System.currentTimeMillis();
            o.lastFilled=observed.filled; o.lastSpent=observed.spent;
            if (o.buy && quote!=null) quote=quote.withBuyPriceFloor(quote,o.id,o.price,config);
            o.clearModification();
            status="Modified "+(o.buy?"buy":"sell")+" price: "+name(o.id);
            return;
        }
        if (o.matches(observed) && !o.active(observed) && observed.filled==o.quantity
                && System.currentTimeMillis()-o.pendingAt>=3000) {
            o.clearModification(); return;
        }
        if (System.currentTimeMillis()-o.pendingAt>12_000)
            fail("GE modification unconfirmed; inspect owned offer manually");
        else status="Waiting for verified modified GE price";
    }

    private void handleStalledOffer(EnchantGeOrder o,EnchantGeOrder.Snapshot s) {
        // A partially filled offer opens an editor for the remaining quantity only.
        // Until replacement-offer receipt accounting is verified, cancel and collect
        // the original owned offer rather than losing its accumulated fills/cost.
        if (s.filled==0 && s.spent==0 && o.abortAttempts==0
                && o.modifyAttempts<EnchantGeOrder.MAX_MODIFICATIONS && o.modifyFailures<3) {
            int candidate=modificationPrice(o);
            if (candidate>0) {
                status="Modifying "+(o.buy?"buy":"sell")+" price: "+name(o.id);
                o.lastAbortAt=System.currentTimeMillis();
                if (!modifyGeOffer(o,s,candidate)) o.modifyFailures++;
                return;
            }
        }
        if (!unchangedOffer(o,s) || KspBreakService.shouldPause()) return;
        if (++o.abortAttempts>3) { fail("GE abort unconfirmed; inspect owned offer manually"); return; }
        Widget w=Rs2Widget.getWidget(InterfaceID.GeOffers.INDEX_0+o.slot.ordinal());
        if (w==null || w.getBounds()==null) { o.abortAttempts--; return; }
        o.lastAbortAt=System.currentTimeMillis();
        Microbot.doInvoke(new NewMenuEntry().option("Abort offer").target("").identifier(2)
            .type(MenuAction.CC_OP).param0(2).param1(w.getId()).itemId(-1).forceLeftClick(false),w.getBounds());
        if (s.filled>0 || s.spent>0) {
            LOG.info("GE partial offer cancellation requested | slot={} item={} filled={} quantity={} spent={}",
                o.slot,o.id,s.filled,s.quantity,s.spent);
            status="Cancelling stalled partial offer; collect and replan";
        } else status="No safe modification remains; cancelling owned offer only";
    }

    private void collectWave(Map<GrandExchangeSlots,EnchantGeOrder.Snapshot> slots) {
        if (!EnchantGeWave.allTerminal(slots,activeOrders)) return;
        if (EnchantGeWave.hasForeignOffer(slots,activeOrders)) {
            status="Clear unrelated GE offers individually before main Collect"; return;
        }
        if (!ensureGe() || KspBreakService.shouldPause()) return;
        // Recheck identity and global ownership directly before invoking the overview Collect button.
        Map<GrandExchangeSlots,EnchantGeOrder.Snapshot> current=offers();
        if (!EnchantGeWave.coversSlots(current,accountSlots()) || !EnchantGeWave.mayCollect(current,activeOrders)) return;
        for (Map.Entry<GrandExchangeSlots,EnchantGeOrder> e:activeOrders.entrySet()) {
            if (!EnchantGeWave.sameSnapshot(e.getValue().terminal,current.get(e.getKey()))) {
                fail("GE offer changed before collection; inspect manually"); return;
            }
        }
        Widget collect=Rs2Widget.getWidget(GE_OVERVIEW_COLLECT);
        if (collect==null || !Rs2Widget.isWidgetVisible(GE_OVERVIEW_COLLECT) || collect.getBounds()==null
                || collect.getBounds().isEmpty()) { status="Waiting for main GE Collect button"; return; }
        if (++collectionAttempts>3) { fail("GE collection unconfirmed; inspect manually"); return; }
        for (EnchantGeOrder o:activeOrders.values()) o.collectionStarted=true;
        collectionIssuedAt=System.currentTimeMillis();
        status="Collecting "+activeOrders.size()+" GE offers to bank";
        // Exact same main-widget Collect-to-bank action used by Microbot 2.6.74's
        // collectAllToBank(), without its unrelated inventory-deposit side effect.
        Microbot.doInvoke(new NewMenuEntry().option("Collect to bank").target("").identifier(2)
            .type(MenuAction.CC_OP).param0(0).param1(collect.getId()).itemId(-1).forceLeftClick(false),collect.getBounds());
    }

    private void reconcileCollection() {
        Map<GrandExchangeSlots,EnchantGeOrder.Snapshot> slots=offers();
        if (!EnchantGeWave.coversSlots(slots,accountSlots())) { status="Waiting for GE collection data"; return; }
        // Apply each observed empty slot exactly once. Never infer collection from a click alone.
        for (var it=activeOrders.entrySet().iterator();it.hasNext();) {
            Map.Entry<GrandExchangeSlots,EnchantGeOrder> e=it.next();
            EnchantGeOrder o=e.getValue();
            EnchantGeOrder.Snapshot s=slots.get(e.getKey());
            if (EnchantGeWave.confirmedCollected(o,s)) {
                recordCollected(o); it.remove();
            } else if (s!=null && !EnchantGeWave.sameSnapshot(o.terminal,s)) {
                fail("GE collection slot changed unexpectedly; inspect manually"); return;
            }
        }
        if (activeOrders.isEmpty()) {
            collectionIssuedAt=0; collectionAttempts=0;
            finishWave(); return;
        }
        if (System.currentTimeMillis()-collectionIssuedAt<6000) {
            status="Waiting for remaining GE collection"; return;
        }
        // Only retry if the remaining owned terminal snapshots are unchanged and
        // there are no unrelated offers. Otherwise leave the user a clear status.
        if (!EnchantGeWave.mayCollect(slots,activeOrders)) {
            status="Clear unrelated offers individually or wait for GE data"; return;
        }
        collectWave(slots);
    }

    private void recordCollected(EnchantGeOrder o) {
        EnchantGeOrder.Snapshot s=o.terminal;
        o.collectionStarted=false; // receipt consumed, even if a stale reference survives
        if (o.buy) {
            buySpent+=s.spent;
            restockBudget=Math.max(0,restockBudget-(long)o.quantity*o.price);
            buys.remove(o);
            if (s.filled<o.quantity) discardUnsubmitted("Partial input order collected; replanning");
        } else {
            sellReceived+=s.spent;
            if (o.saleRecipe!=null) produced.computeIfPresent(o.saleRecipe,(r,n)->Math.max(0,n-s.filled));
            saleRecipe=null; saleQty=0;
            if (s.filled<o.quantity) replanReason="Sale partial/timeout; replanning";
        }
    }

    private void finishWave() {
        if (replanReason!=null) {
            String reason=replanReason; replanReason=null; buys.clear();
            waitFor(reason);
        } else if (!buys.isEmpty()) {
            state=SmartEnchantState.RESTOCKING; status="GE wave collected; placing remaining inputs";
        } else {
            state=SmartEnchantState.SCANNING_MARKET; status="GE offers collected";
        }
    }

    private int modificationPrice(EnchantGeOrder o) {
        prices.refresh(config);
        if (!o.buy) {
            if (!config.autoSellOutput() || (config.recipeSelection()!=EnchantRecipe.AUTOMATIC
                    && config.recipeSelection()!=o.saleRecipe)) return -1;
            int candidate=o.candidatePrice(prices.sell(o.id,config));
            int crossing=prices.crossingPrice(o.id,config,false);
            if (candidate<=0 || crossing<=0) return -1;
            candidate=Math.max(candidate,crossing);
            return candidate<o.price?candidate:-1;
        }
        if (quote==null || !config.buyMissingInputs() || weapon()!=quote.staffId
                || !quote.recipe.available(magicLevel,members())
                || (config.recipeSelection()!=EnchantRecipe.AUTOMATIC && config.recipeSelection()!=quote.recipe))
            return -1;
        EnchantQuote live=prices.quote(quote.recipe,weapon(),config);
        if (live==null || !live.buyPrices.containsKey(o.id)) return -1;
        int candidate=o.candidatePrice(live.buyPrices.get(o.id));
        int crossing=prices.crossingPrice(o.id,config,true);
        if (candidate<=0 || crossing<=0) return -1;
        candidate=Math.min(candidate,crossing);
        long availableCash=Math.max(0L,(long)qty(COINS)-config.cashReserve()-EnchantGeWave.queuedCost(buys));
        candidate=Math.min(candidate,o.buyPriceCeiling(buys,restockBudget,availableCash));
        if (candidate<=o.price) return -1;
        // Pick the highest affordable candidate which still meets configured profit/ROI/GP/h.
        int lo=o.price+1, hi=candidate, allowed=-1;
        while (lo<=hi) {
            int mid=lo+(hi-lo)/2;
            if (permitted(live.withBuyPriceFloor(quote,o.id,mid,config))) {
                allowed=mid;
                if (mid==Integer.MAX_VALUE) break;
                lo=mid+1;
            } else hi=mid-1;
        }
        return allowed;
    }

    private boolean unchangedOffer(EnchantGeOrder o, EnchantGeOrder.Snapshot before) {
        EnchantGeOrder.Snapshot current=offers().get(o.slot);
        return o.matches(current) && o.active(current) && current.filled==before.filled
            && current.spent==before.spent;
    }

    private boolean modifyGeOffer(EnchantGeOrder o, EnchantGeOrder.Snapshot before, int price) {
        if (!unchangedOffer(o,before) || !ensureGe()) return false;
        Widget slot=Rs2Widget.getWidget(InterfaceID.GeOffers.INDEX_0+o.slot.ordinal());
        if (slot==null) return false;
        // Defense in depth: never open an editor for a partially filled offer.
        if (before.filled!=0 || before.spent!=0) return false;
        o.beginModification(price,before,System.currentTimeMillis());
        LOG.info("GE edit started | slot={} item={} oldPrice={} newPrice={} quantity={}",
            o.slot,o.id,o.price,price,o.quantity);
        // Smart Superheat's existing Modify offer flow: slot -> Modify -> custom price -> Confirm.
        Rs2Widget.clickWidgetFast(slot,2,3);
        if (!sleepUntil(() -> geSetupOpen() || Rs2GrandExchange.isOfferScreenOpen(),3500)) return false;
        if (!geSetupOpen()) {
            if (!o.matchesEditingSnapshot(offers().get(o.slot)) || !Rs2Widget.clickWidget(InterfaceID.GeOffers.DETAILS_MODIFY)
                    || !sleepUntil(this::geSetupOpen,3000)) return false;
        }
        if (!sleepUntil(() -> verifiedEdit(o, o.price), 3000)) {
            logEditCheck(o, "before-price-click");
            return false;
        }
        logEditCheck(o, "editor-verified");
        int setupQuantity=Microbot.getVarbitValue(GE_SETUP_QUANTITY_VARBIT);
        if (setupQuantity<=0) return false;
        java.awt.Rectangle priceButtonBounds=Microbot.getClientThread().runOnClientThreadOptional(() -> {
            Widget setup=Microbot.getClient().getWidget(InterfaceID.GeOffers.SETUP);
            Widget customPrice=setup==null?null:setup.getChild(GE_PRICE_X_CHILD);
            if (customPrice==null || customPrice.isHidden()) return null;
            java.awt.Rectangle bounds=customPrice.getBounds();
            return bounds==null || bounds.isEmpty()?null:new java.awt.Rectangle(bounds);
        }).orElse(null);
        if (priceButtonBounds==null) {
            logEditCheck(o, "price-button-unavailable");
            return false;
        }
        LOG.info("GE edit clicking custom price | widget={} child={} bounds={}",
            InterfaceID.GeOffers.SETUP, GE_PRICE_X_CHILD, priceButtonBounds);
        Microbot.getMouse().click(priceButtonBounds);
        if (!sleepUntil(this::gePriceInputOpen,2500)) {
            logEditCheck(o, "price-input-not-open");
            return false;
        }
        logEditCheck(o, "price-input-open");
        sleep(600,1000);
        if (!gePriceInputOpen() || !verifiedEdit(o, o.price)) {
            logEditCheck(o, "price-input-verification-failed");
            return false;
        }
        Rs2GrandExchange.setChatboxValue(price);
        LOG.info("GE edit entered target price | price={}", price);
        sleep(500,750);
        if (!gePriceInputOpen() || !verifiedEdit(o, o.price)) {
            logEditCheck(o, "price-input-verification-failed");
            return false;
        }
        Rs2Keyboard.enter();
        if (!sleepUntil(() -> !gePriceInputOpen() && setupOfferPrice()==price,2500) || !geSetupOpen()
                || Microbot.getVarbitValue(GE_SETUP_QUANTITY_VARBIT)!=setupQuantity
                || !verifiedEdit(o, price) || KspBreakService.shouldPause()) {
            logEditCheck(o, "new-price-or-confirm-verification-failed");
            return false;
        }
        // Recheck the cash and profit bound before committing, since entry takes several ticks.
        int stillAllowed=modificationPrice(o);
        if (stillAllowed<=0 || (o.buy?price>stillAllowed:price<stillAllowed)
                || !geSetupOpen() || setupOfferPrice()!=price
                || Microbot.getVarbitValue(GE_SETUP_QUANTITY_VARBIT)!=setupQuantity
                || !verifiedEdit(o, price) || KspBreakService.shouldPause()) {
            logEditCheck(o, "new-price-or-confirm-verification-failed");
            return false;
        }
        o.modificationConfirmIssued=true;
        o.pendingAt=System.currentTimeMillis();
        if (!Rs2Widget.clickWidget(InterfaceID.GeOffers.SETUP_CONFIRM)) return true;
        sleepUntil(() -> !geSetupOpen() || Rs2Widget.hasWidget("Your offer is much")
                || o.confirmsModification(offers().get(o.slot)),3000);
        if (Rs2Widget.hasWidget("Your offer is much") && verifiedEdit(o, price)
                && !KspBreakService.shouldPause()) {
            Rs2Widget.clickWidget("Yes");
        }
        // The next tick reconciles the actual slot price and progress; no blind retry.
        return true;
    }

    private void logEditCheck(EnchantGeOrder o, String stage) {
        String identity=Microbot.getClientThread().runOnClientThreadOptional(() ->
            "item="+Microbot.getClient().getVarpValue(net.runelite.api.VarPlayer.CURRENT_GE_ITEM)
            +" selectedSlot="+Microbot.getClient().getVarbitValue(net.runelite.api.gameval.VarbitID.GE_SELECTEDSLOT)
        ).orElse("unavailable");
        EnchantGeOrder.Snapshot observed=offers().get(o.slot);
        LOG.info("GE edit check | stage={} setup={} input={} {} expectedItem={} expectedSlot={} quantity={} expectedQuantity={} price={} oldPrice={} targetPrice={} slotState={} originalFilled={} originalSpent={}",
            stage,geSetupOpen(),gePriceInputOpen(),identity,o.id,editorSlotIndex(o),
            Microbot.getVarbitValue(GE_SETUP_QUANTITY_VARBIT),o.quantity,setupOfferPrice(),o.price,o.pendingPrice,
            observed==null?null:observed.state,o.beforeModify==null?-1:o.beforeModify.filled,
            o.beforeModify==null?-1:o.beforeModify.spent);
    }

    // GE_SELECTEDSLOT is one-based; the offer array and widget offsets remain zero-based.
    private int editorSlotIndex(EnchantGeOrder o) { return o.slot.ordinal() + 1; }

    /** An empty slot is permitted only inside the verified editor of an unfilled owned offer. */
    private boolean verifiedEdit(EnchantGeOrder o, int expectedPrice) {
        if (o.pendingPrice<=0 || o.beforeModify==null || !geSetupOpen()
                || !Rs2GrandExchange.isOpen() || setupOfferPrice()!=expectedPrice
                || Microbot.getVarbitValue(GE_SETUP_QUANTITY_VARBIT)!=o.quantity) return false;
        boolean identity=Microbot.getClientThread().runOnClientThreadOptional(() ->
            Microbot.getClient().getVarpValue(net.runelite.api.VarPlayer.CURRENT_GE_ITEM)==o.id
            && Microbot.getClient().getVarbitValue(net.runelite.api.gameval.VarbitID.GE_SELECTEDSLOT)==editorSlotIndex(o)
        ).orElse(false);
        if (!identity) return false;
        EnchantGeOrder.Snapshot observed=offers().get(o.slot);
        return o.matchesEditingSnapshot(observed) || (observed!=null && observed.empty()
            && o.beforeModify.filled==0 && o.beforeModify.spent==0);
    }

    private boolean geSetupOpen() { return Rs2Widget.isWidgetVisible(InterfaceID.GeOffers.SETUP); }
    private boolean gePriceInputOpen() { return Rs2Widget.isWidgetVisible(GE_PRICE_INPUT); }
    private long setupOfferPrice() {
        return Microbot.getClientThread().runOnClientThreadOptional(() -> {
            try { return Microbot.getClient().getVarpLongValue(GE_SETUP_PRICE_VARP); }
            catch (IllegalArgumentException ex) { return (long)Microbot.getClient().getVarpValue(GE_SETUP_PRICE_VARP); }
        }).orElse(0L);
    }

    private Map<GrandExchangeSlots,EnchantGeOrder.Snapshot> offers() {
        return Microbot.getClientThread().runOnClientThreadOptional(() -> {
            Map<GrandExchangeSlots,EnchantGeOrder.Snapshot> out=new EnumMap<>(GrandExchangeSlots.class);
            GrandExchangeOffer[] all=Microbot.getClient().getGrandExchangeOffers();
            if (all==null) return out;
            int limit=Math.min(all.length,GrandExchangeSlots.values().length);
            for (int i=0;i<limit;i++) out.put(GrandExchangeSlots.values()[i],new EnchantGeOrder.Snapshot(all[i]));
            return out;
        }).orElseGet(() -> new EnumMap<>(GrandExchangeSlots.class));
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
        for (EnchantGeOrder order:activeOrders.values())
            if (order.pendingPrice>0) return false;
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
    private void waitFor(String reason) { waitFor(reason,config.priceRefresh()); }
    private void waitFor(String reason,int seconds) { state=SmartEnchantState.WAITING; status=reason; batch=0; nextScan=System.currentTimeMillis()+Math.max(1,seconds)*1000L; }
    private void fail(String reason) { state=SmartEnchantState.ERROR; status=reason; LOG.warn("Smart Enchant stopped safely: {}",reason); }
    SmartEnchantState getState() { return state; }
    String getStatus() { return status; }
    EnchantQuote getQuote() { return quote; }
    EnchantQuote getMarketPreview() { return marketPreview; }
    String getMarketSource() { return marketSource; }
    String getMarketCoverage() { return quotedRoutes+" / "+eligibleRoutes; }
    long getSpendable() { return spendable; }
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
