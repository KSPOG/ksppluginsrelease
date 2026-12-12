package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import com.google.inject.Inject;
import java.util.*;
import java.util.concurrent.TimeUnit;
import net.runelite.api.Client;
import net.runelite.api.GrandExchangeOffer;
import net.runelite.api.GrandExchangeOfferState;
import net.runelite.api.WorldType;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.Script;
import net.runelite.client.plugins.microbot.util.grandexchange.Rs2GrandExchange;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class StandaloneFlipperScript extends Script {
    private static final Logger LOG=LoggerFactory.getLogger(StandaloneFlipperScript.class);
    private final Client client;
    private final StandaloneFlipperConfig config;
    private StandaloneFlipperMarket market;
    private final Map<Integer,Long> cooldown=new HashMap<>();
    private volatile String status="Starting", recommendation="-";
    private volatile long expectedProfit;
    private int itemId,quantity,buyPrice,sellPrice;
    private String itemName,account;
    private boolean buySubmitted,sellSubmitted;
    private long nextAction;
    @Inject StandaloneFlipperScript(Client client,StandaloneFlipperConfig config){this.client=client;this.config=config;}
    String status(){return status;}
    String recommendation(){return recommendation;}
    long expectedProfit(){return expectedProfit;}
    public boolean run(){
        market=new StandaloneFlipperMarket();market.start();
        mainScheduledFuture=scheduledExecutorService.scheduleWithFixedDelay(this::safeTick,0,1000,TimeUnit.MILLISECONDS);
        return true;
    }
    private void safeTick(){
        try{if(super.run()&&Microbot.isLoggedIn())tick();}
        catch(RuntimeException ex){status="Error - see log";LOG.error("Standalone flipper tick failed",ex);}
    }
    private void tick(){
        String name=Microbot.getClientThread().runOnClientThreadOptional(()->client.getLocalPlayer()==null?"":client.getLocalPlayer().getName()).orElse("");
        if(name.isEmpty())return;
        if(account!=null&&!account.equals(name)){status="Account changed - restart required";return;}
        account=name;
        long now=System.currentTimeMillis();
        if(now<nextAction)return;
        GrandExchangeOffer[] offers=Microbot.getClientThread().runOnClientThreadOptional(()->client.getGrandExchangeOffers().clone()).orElse(null);
        if(offers==null)return;
        GrandExchangeOffer active=null;int occupied=0;
        for(GrandExchangeOffer offer:offers){
            if(offer!=null&&offer.getState()!=GrandExchangeOfferState.EMPTY){occupied++;active=offer;}
        }
        if(!config.execute()){choose(now);status="Scan only - offers disabled";return;}
        if(occupied>1||occupied==1&&(itemId==0||active.getItemId()!=itemId)){
            status="Existing/unowned GE offers - manual review required";return;
        }
        if(occupied==1){
            GrandExchangeOfferState state=active.getState();
            if(state==GrandExchangeOfferState.BUYING||state==GrandExchangeOfferState.SELLING){
                status="Waiting for "+state+" "+itemName+" ("+active.getQuantitySold()+"/"+active.getTotalQuantity()+")";return;
            }
            if(state==GrandExchangeOfferState.BOUGHT||state==GrandExchangeOfferState.SOLD||state==GrandExchangeOfferState.CANCELLED_BUY||state==GrandExchangeOfferState.CANCELLED_SELL){
                if(!open())return;
                status="Collecting "+itemName;
                Rs2GrandExchange.collectAllToInventory();nextAction=now+3000;
                return;
            }
            status="Unrecognized offer state";return;
        }
        if(itemId!=0){
            int held=Rs2Inventory.itemQuantity(itemId);
            if(held>0){
                if(!buySubmitted){status="Unexpected inventory - manual review";return;}
                if(sellSubmitted){status="Sell confirmation uncertain - manual review";return;}
                if(!open())return;
                status="Submitting sell "+itemName;
                sellSubmitted=true;
                Rs2GrandExchange.sellItem(itemName,held,sellPrice);
                nextAction=now+5000;return;
            }
            if(sellSubmitted){
                cooldown.put(itemId,now+14400000L);
                itemId=quantity=buyPrice=sellPrice=0;itemName=null;buySubmitted=sellSubmitted=false;
            }else if(buySubmitted){status="Buy confirmation or collection uncertain - manual review";return;}
        }
        StandaloneFlipperMarket.Quote selected=choose(now);
        if(selected==null){status="No fresh profitable candidates";return;}
        if(!open())return;
        if(Rs2Inventory.itemQuantity(selected.id)>0){status="Existing candidate inventory - remove before execution";return;}
        int coins=Rs2Inventory.itemQuantity(995);
        int qty=StandaloneFlipperStrategy.quantity(coins,Math.max(0,config.budget()),selected.low,selected.limit,Math.max(1,config.maxQuantity()),selected.volume);
        if(qty<=0){status="Insufficient inventory coins";return;}
        itemId=selected.id;itemName=selected.name;quantity=qty;buyPrice=selected.low;sellPrice=selected.high;
        buySubmitted=true;
        status="Submitting buy "+itemName;
        Rs2GrandExchange.buyItem(itemName,buyPrice,quantity);
        nextAction=now+5000;
    }
    private boolean open(){
        if(Rs2GrandExchange.isOpen())return true;
        status="Opening GE - start near a clerk";
        Rs2GrandExchange.openExchange();nextAction=System.currentTimeMillis()+3000;return false;
    }
    private StandaloneFlipperMarket.Quote choose(long now){
        int coins=Rs2Inventory.itemQuantity(995);
        boolean members=config.allowMembers()&&Microbot.getClientThread().runOnClientThreadOptional(()->client.getWorldType().contains(WorldType.MEMBERS)).orElse(false);
        Set<Integer> excluded=new HashSet<>();
        for(String token:config.excludedIds().split(",")){try{excluded.add(Integer.parseInt(token.trim()));}catch(NumberFormatException ignored){}}
        cooldown.entrySet().removeIf(e->e.getValue()<=now);
        StandaloneFlipperMarket.Quote best=null;long score=0;
        for(StandaloneFlipperMarket.Quote q:market.quotes()){
            if(q.members&&!members||excluded.contains(q.id)||cooldown.containsKey(q.id)||q.volume<Math.max(1,config.minVolume()))continue;
            if(!StandaloneFlipperStrategy.fresh(q.lowTime,now/1000)||!StandaloneFlipperStrategy.fresh(q.highTime,now/1000))continue;
            long margin=StandaloneFlipperStrategy.margin(q.low,q.high);
            if(margin<Math.max(1,config.minMargin()))continue;
            int qty=StandaloneFlipperStrategy.quantity(coins,Math.max(0,config.budget()),q.low,q.limit,Math.max(1,config.maxQuantity()),q.volume);
            long profit=margin*qty;
            if(profit>score){best=q;score=profit;}
        }
        expectedProfit=score;
        recommendation=best==null?"-":best.name+" | "+best.low+" -> "+best.high+" GP";
        return best;
    }
    @Override public void shutdown(){super.shutdown();if(market!=null)market.close();status="Stopped";}
}
