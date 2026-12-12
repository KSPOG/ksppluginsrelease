package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import com.google.inject.Inject;
import java.util.*;
import java.util.concurrent.TimeUnit;
import net.runelite.api.Client;
import net.runelite.api.ItemContainer;
import net.runelite.api.Item;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.GrandExchangeOffer;
import net.runelite.api.GrandExchangeOfferState;
import net.runelite.api.WorldType;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.Script;
import net.runelite.client.plugins.microbot.util.grandexchange.Rs2GrandExchange;
import net.runelite.client.plugins.microbot.util.grandexchange.GrandExchangeSlots;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class StandaloneFlipperScript extends Script {
    private static final Logger LOG=LoggerFactory.getLogger(StandaloneFlipperScript.class);
    private final Client client;
    private final StandaloneFlipperConfig config;
    private volatile StandaloneFlipperMarket market;
    private final Map<Integer,Long> cooldown=new HashMap<>();
    private volatile String status="Starting", recommendation="-";
    private volatile long expectedProfit;
    private volatile long startedAt;
    private volatile int scanCount, eligibleCount, availableCoins, occupiedSlots;
    private volatile int candidateQuantity, candidateBuy, candidateSell;
    private long nextStatusLog, nextScanLog, nextErrorLog;
    private String previousStatus="";
    long runtimeSeconds(){long start=startedAt;return start==0?0:TimeUnit.NANOSECONDS.toSeconds(Math.max(0,System.nanoTime()-start));}
    int scanCount(){return scanCount;}
    int eligibleCount(){return eligibleCount;}
    int availableCoins(){return availableCoins;}
    int occupiedSlots(){return occupiedSlots;}
    int candidateQuantity(){return candidateQuantity;}
    int candidateBuy(){return candidateBuy;}
    int candidateSell(){return candidateSell;}
    String marketStatus(){return market==null?"Starting":market.status();}
    long marketAgeSeconds(){return market==null?-1:market.ageSeconds();}
    boolean executionEnabled(){return config.execute();}
    private void report(String value){
        status=value;
        long now=System.currentTimeMillis();
        if(!value.equals(previousStatus)||now>=nextStatusLog){
            LOG.info("Standalone Flipper | status={} mode={} itemId={} quantity={} occupiedSlots={} coins={}",
                value,config.execute()?"AUTO":"SCAN",itemId,quantity,occupiedSlots,availableCoins);
            previousStatus=value;nextStatusLog=now+30000;
        }
    }
    private int itemId,quantity,buyPrice,sellPrice;
    private String itemName,account;
    private boolean buySubmitted,sellSubmitted;
    private long nextAction;
    private StandaloneFlipperJournal journal;
    private Properties lastObserved=new Properties();
    private boolean journalBlocked;
    private String transactionId;
    private volatile String recoveryStatus="Not loaded";
    private volatile long observedBuyCost, observedSaleValue;
    String recoveryStatus(){return recoveryStatus;}
    long observedBuyCost(){return observedBuyCost;}
    long observedSaleValue(){return observedSaleValue;}

    private boolean observeTransaction(GrandExchangeOffer offer, int slot){
        if(journal==null)return false;
        Properties snapshot=new Properties();
        snapshot.setProperty("transactionId",transactionId);
        snapshot.setProperty("itemId",Integer.toString(offer.getItemId()));
        snapshot.setProperty("slot",Integer.toString(slot));
        snapshot.setProperty("state",offer.getState().name());
        snapshot.setProperty("quantity",Integer.toString(offer.getTotalQuantity()));
        snapshot.setProperty("filled",Integer.toString(offer.getQuantitySold()));
        snapshot.setProperty("price",Long.toString(offer.getPrice()));
        snapshot.setProperty("spent",Long.toString(offer.getSpent()));
        if(snapshot.equals(lastObserved))return true;
        try{
            journal.save(snapshot);
            lastObserved=snapshot;
            recoveryStatus="Observed offer recorded";
            LOG.info("Standalone Flipper | journal observed slot={} item={} state={} filled={} spent={}",slot,offer.getItemId(),offer.getState(),offer.getQuantitySold(),offer.getSpent());
        }catch(java.io.IOException ex){
            recoveryStatus="Journal write failed";
            LOG.warn("Standalone Flipper | journal write failed",ex);
            journalBlocked=true;
            return false;
        }
        return true;
    }

    private boolean recordIntent(String state,int price){
        Properties intent=new Properties();
        intent.setProperty("transactionId",transactionId);
        intent.setProperty("state",state);
        intent.setProperty("itemId",Integer.toString(itemId));
        intent.setProperty("quantity",Integer.toString(quantity));
        intent.setProperty("price",Integer.toString(price));
        try{journal.save(intent);lastObserved=intent;return true;}
        catch(java.io.IOException ex){journalBlocked=true;recoveryStatus="Journal write failed";LOG.warn("Standalone Flipper | intent persistence failed",ex);return false;}
    }
    private void loadJournal(String name){
        if(journal!=null)return;
        journal=new StandaloneFlipperJournal(name);
        try{
            lastObserved=journal.load();
            journalBlocked=!lastObserved.isEmpty()&&!"CLOSED_OBSERVED".equals(lastObserved.getProperty("state"));
            recoveryStatus=lastObserved.isEmpty()?"No previous record":"Previous offer recorded - review";
            LOG.info("Standalone Flipper | journal loaded state={} item={} slot={}",lastObserved.getProperty("state","none"),lastObserved.getProperty("itemId","-"),lastObserved.getProperty("slot","-"));
        }catch(java.io.IOException|IllegalArgumentException ex){
            journalBlocked=true;
            recoveryStatus="Journal read failed";
            LOG.warn("Standalone Flipper | journal read failed",ex);
        }
    }
    private int ownedSlot=-1;
    private Set<Integer> occupiedItemIds=Collections.emptySet();
    private String previousSlots="";
    private volatile int freeSlots, ownedSlots;
    int freeSlots(){return freeSlots;}
    int ownedSlots(){return ownedSlots;}
    @Inject StandaloneFlipperScript(Client client,StandaloneFlipperConfig config){this.client=client;this.config=config;}
    String status(){return status;}
    String recommendation(){return recommendation;}
    long expectedProfit(){return expectedProfit;}
    public boolean run(){
        startedAt=System.nanoTime();
        previousStatus="";nextStatusLog=nextScanLog=nextErrorLog=0;
        report("Starting market worker");
        LOG.info("Standalone Flipper | worker identity={}",System.identityHashCode(this));
        LOG.info("Standalone Flipper v{} startup | execute={} budget={} minMargin={} minVolume={} maxQuantity={} allowMembers={} excludedIds={}",
            StandaloneFlipperPlugin.VERSION,config.execute(),config.budget(),config.minMargin(),config.minVolume(),config.maxQuantity(),config.allowMembers(),config.excludedIds());
        market=new StandaloneFlipperMarket();market.start();
        mainScheduledFuture=scheduledExecutorService.scheduleWithFixedDelay(this::safeTick,0,1000,TimeUnit.MILLISECONDS);
        return true;
    }
    private void safeTick(){
        try{
            if(!Microbot.isLoggedIn()){report("Waiting for login");return;}
            int balance=readCoins();
            availableCoins=balance;
            if(balance<0){report("Waiting for inventory data");return;}
            if(Microbot.pauseAllScripts.get()){report("Paused by Microbot");return;}
            if(!config.execute()){choose(System.currentTimeMillis());report(market.quotes().isEmpty()?"Waiting for market data":"Scan only - offers disabled");return;}
            if(!super.run()){report("Waiting for Microbot action gate");return;}
            tick();
        }catch(RuntimeException ex){
            report("Error - see log");
            long now=System.currentTimeMillis();
            if(now>=nextErrorLog){nextErrorLog=now+30000;LOG.error("Standalone Flipper tick failed",ex);}
        }
    }
    private void tick(){
        String name=Microbot.getClientThread().runOnClientThreadOptional(()->client.getLocalPlayer()==null?"":client.getLocalPlayer().getName()).orElse("");
        if(name.isEmpty()){report("Waiting for player data");return;}
        if(account!=null&&!account.equals(name)){report("Account changed - restart required");return;}
        account=name;
        loadJournal(name);
        if(journalBlocked){report("Journal requires manual review - offers disabled");return;}
        long now=System.currentTimeMillis();
        if(now<nextAction)return;
        GrandExchangeOffer[] offers=Microbot.getClientThread().runOnClientThreadOptional(()->client.getGrandExchangeOffers().clone()).orElse(null);
        if(offers==null){report("Waiting for GE offer data");return;}
        GrandExchangeOffer active=null;
        int occupied=0, matching=0, matchSlot=-1;
        Set<Integer> ids=new HashSet<>();
        StringBuilder details=new StringBuilder();
        int capacity=Microbot.getClientThread().runOnClientThreadOptional(()->client.getWorldType().contains(WorldType.MEMBERS)?8:3).orElse(0);
        if(capacity==0){report("Waiting for world data");return;}
        int free=0;
        for(int i=0;i<Math.min(capacity,offers.length);i++){
            GrandExchangeOffer offer=offers[i];
            if(offer==null||offer.getState()==GrandExchangeOfferState.EMPTY){free++;continue;}
            occupied++;ids.add(offer.getItemId());
            details.append("slot=").append(i+1).append(" item=").append(offer.getItemId())
                .append(" state=").append(offer.getState()).append(" filled=").append(offer.getQuantitySold())
                .append("/").append(offer.getTotalQuantity()).append("; ");
            if(itemId!=0&&offer.getItemId()==itemId){matching++;matchSlot=i;active=offer;}
        }
        occupiedSlots=occupied;freeSlots=free;occupiedItemIds=ids;
        String snapshot=details.toString();
        if(!snapshot.equals(previousSlots)){LOG.info("Standalone Flipper | GE slots occupied={} free={} {}",occupied,free,snapshot);previousSlots=snapshot;}
        if(itemId==0)choose(now);
        if(!config.execute()){report("Scan only - offers disabled");return;}
        if(matching>1){report("Ambiguous matching offers - manual review");return;}
        if(active!=null){
            boolean sellState=active.getState()==GrandExchangeOfferState.SELLING||active.getState()==GrandExchangeOfferState.SOLD||active.getState()==GrandExchangeOfferState.CANCELLED_SELL;
            boolean buyState=active.getState()==GrandExchangeOfferState.BUYING||active.getState()==GrandExchangeOfferState.BOUGHT||active.getState()==GrandExchangeOfferState.CANCELLED_BUY;
            if((ownedSlot>=0&&ownedSlot!=matchSlot)||(!sellState&&!buyState)||sellState!=sellSubmitted||!buySubmitted
                    ||active.getPrice()!=(sellSubmitted?sellPrice:buyPrice)||active.getTotalQuantity()!=quantity){
                report("Offer identity mismatch - manual review");return;
            }
            ownedSlot=matchSlot;ownedSlots=1;
            if(!observeTransaction(active,matchSlot))return;
        }else{ownedSlots=0;ownedSlot=-1;}
        if(active!=null){
            GrandExchangeOfferState state=active.getState();
            if(state==GrandExchangeOfferState.BUYING||state==GrandExchangeOfferState.SELLING){
                report("Waiting for "+state+" "+itemName+" ("+active.getQuantitySold()+"/"+active.getTotalQuantity()+")");return;
            }
            if(state==GrandExchangeOfferState.BOUGHT||state==GrandExchangeOfferState.SOLD||state==GrandExchangeOfferState.CANCELLED_BUY||state==GrandExchangeOfferState.CANCELLED_SELL){
                if(state==GrandExchangeOfferState.BOUGHT)observedBuyCost=active.getSpent();
                if(state==GrandExchangeOfferState.SOLD)observedSaleValue=active.getSpent();
                if(!open())return;
                report("Collecting "+itemName);
                if(ownedSlot<0||ownedSlot>=GrandExchangeSlots.values().length){report("Owned slot unavailable");return;}
                boolean dispatched=Rs2GrandExchange.collectOffer(GrandExchangeSlots.values()[ownedSlot], true);
                LOG.info("Standalone Flipper | collect dispatched={} itemId={} state={} filled={} spent={}",dispatched,itemId,state,active.getQuantitySold(),active.getSpent());
                nextAction=now+3000;
                return;
            }
            report("Unrecognized offer state");return;
        }
        if(itemId!=0){
            int held=Rs2Inventory.itemQuantity(itemId);
            if(held>0){
                String previous=lastObserved.getProperty("state","");
                if(!previous.equals("BOUGHT")&&!previous.equals("CANCELLED_BUY")){report("Inventory ownership uncertain - manual review");return;}
                if(held!=Integer.parseInt(lastObserved.getProperty("filled","0"))){report("Inventory quantity mismatch - manual review");return;}
                if(!buySubmitted){report("Unexpected inventory - manual review");return;}
                if(sellSubmitted){report("Sell confirmation uncertain - manual review");return;}
                if(!open())return;
                report("Submitting sell "+itemName);
                if(freeSlots==0){report("Waiting for a free GE slot");return;}
                quantity=held;
                if(!recordIntent("SELL_INTENT",sellPrice))return;
                sellSubmitted=true;
                boolean dispatched=Rs2GrandExchange.sellItem(itemName,held,sellPrice);
                LOG.info("Standalone Flipper | sell dispatched={} item={} id={} quantity={} unitPrice={}",dispatched,itemName,itemId,held,sellPrice);
                nextAction=now+5000;return;
            }
            if(sellSubmitted){
                if(!"SOLD".equals(lastObserved.getProperty("state"))){report("Sale outcome uncertain - manual review");return;}
                if(!recordIntent("CLOSED_OBSERVED",sellPrice))return;
                cooldown.put(itemId,now+14400000L);
                itemId=quantity=buyPrice=sellPrice=0;itemName=null;buySubmitted=sellSubmitted=false;
            }else if(buySubmitted){report("Buy confirmation or collection uncertain - manual review");return;}
        }
        if(freeSlots==0){report("Waiting for a free GE slot");return;}
        StandaloneFlipperMarket.Quote selected=choose(now);
        if(selected==null){report("No fresh profitable candidates");return;}
        if(!open())return;
        if(Rs2Inventory.itemQuantity(selected.id)>0){report("Existing candidate inventory - remove before execution");return;}
        int coins=readCoins();
        int qty=StandaloneFlipperStrategy.quantity(coins,Math.max(0,config.budget()),selected.low,selected.limit,Math.max(1,config.maxQuantity()),selected.volume);
        if(qty<=0){report("Insufficient inventory coins");return;}
        itemId=selected.id;itemName=selected.name;quantity=qty;buyPrice=selected.low;sellPrice=selected.high;
        transactionId=UUID.randomUUID().toString();
        if(!recordIntent("BUY_INTENT",buyPrice))return;
        buySubmitted=true;
        report("Submitting buy "+itemName);
        boolean dispatched=Rs2GrandExchange.buyItem(itemName,buyPrice,quantity);
        LOG.info("Standalone Flipper | buy dispatched={} item={} id={} quantity={} unitPrice={} targetSell={} estimatedNet={}",dispatched,itemName,itemId,quantity,buyPrice,sellPrice,expectedProfit);
        nextAction=now+5000;
    }
    private int readCoins(){
        return Microbot.getClientThread().runOnClientThreadOptional(()->{
            ItemContainer inventory=client.getItemContainer(InventoryID.INV);
            if(inventory==null)return -1;
            long total=0;
            for(Item item:inventory.getItems())if(item!=null&&item.getId()==ItemID.COINS)total+=Math.max(0,item.getQuantity());
            return (int)Math.min(Integer.MAX_VALUE,total);
        }).orElse(-1);
    }
    private boolean open(){
        if(Rs2GrandExchange.isOpen())return true;
        report("Opening GE - start near a clerk");
        boolean dispatched=Rs2GrandExchange.openExchange();
        LOG.debug("Standalone Flipper | open GE dispatched={}",dispatched);
        nextAction=System.currentTimeMillis()+3000;return false;
    }
    private StandaloneFlipperMarket.Quote choose(long now){
        int coins=readCoins();
        availableCoins=coins;
        boolean members=config.allowMembers()&&Microbot.getClientThread().runOnClientThreadOptional(()->client.getWorldType().contains(WorldType.MEMBERS)).orElse(false);
        Set<Integer> excluded=new HashSet<>();
        for(String token:config.excludedIds().split(",")){try{excluded.add(Integer.parseInt(token.trim()));}catch(NumberFormatException ignored){}}
        cooldown.entrySet().removeIf(e->e.getValue()<=now);
        StandaloneFlipperMarket.Quote best=null;long score=0;
        int scanned=0,eligible=0,filtered=0,stale=0,marginRejected=0,unaffordable=0,bestQuantity=0;
        for(StandaloneFlipperMarket.Quote q:market.quotes()){
            scanned++;
            if(occupiedItemIds.contains(q.id)||q.members&&!members||excluded.contains(q.id)||cooldown.containsKey(q.id)||q.volume<Math.max(1,config.minVolume())){filtered++;continue;}
            if(!StandaloneFlipperStrategy.fresh(q.lowTime,now/1000)||!StandaloneFlipperStrategy.fresh(q.highTime,now/1000)){stale++;continue;}
            long margin=StandaloneFlipperStrategy.margin(q.low,q.high);
            if(margin<Math.max(1,config.minMargin())){marginRejected++;continue;}
            int qty=StandaloneFlipperStrategy.quantity(coins,Math.max(0,config.budget()),q.low,q.limit,Math.max(1,config.maxQuantity()),q.volume);
            long profit=margin*qty;
            if(qty<=0){unaffordable++;continue;}
            eligible++;
            if(profit>score){best=q;score=profit;bestQuantity=qty;}
        }
        expectedProfit=score;
        recommendation=best==null?"-":best.name;
        scanCount=scanned;eligibleCount=eligible;candidateQuantity=bestQuantity;
        candidateBuy=best==null?0:best.low;candidateSell=best==null?0:best.high;
        if(now>=nextScanLog){
            nextScanLog=now+30000;
            LOG.info("Standalone Flipper | scan market={} scanned={} eligible={} filtered={} stale={} marginRejected={} unaffordable={} coins={} members={} candidate={} buy={} sell={} qty={} net={}",
                market.status(),scanned,eligible,filtered,stale,marginRejected,unaffordable,coins,members,recommendation,candidateBuy,candidateSell,bestQuantity,score);
        }
        return best;
    }
    @Override public void shutdown(){super.shutdown();if(market!=null)market.close();report("Stopped");}
}
