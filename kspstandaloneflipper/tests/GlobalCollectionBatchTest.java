package net.runelite.client.plugins.microbot.kspstandaloneflipper;
import java.util.List;
public final class GlobalCollectionBatchTest {
    public static void main(String[] args) {
        long now = System.currentTimeMillis();
        Trade a = new Trade(560, "Death rune", 302, 214, 222, 0);
        Trade b = new Trade(1660, "Ruby necklace", 34, 999, 1037, 2);
        StandaloneFlipperScript.View v = new StandaloneFlipperScript.View();
        v.world = 301; v.capacity = 3; v.spaces = 27; v.coins = 190636;
        for (Trade t : List.of(a,b)) {
            t.dispatched = true; t.offerWorld = v.world;
            Trade.Offer offer = new Trade.Offer(t.item,t.slot,t.requested,t.requested,t.buy,
                    (long)t.requested*t.buy,"BOUGHT");
            v.offers.put(t.slot,offer); t.observe(offer);
        }
        // First offer is cancelled/completed before a second terminal offer arrives.
        Trade.Offer later = v.offers.remove(b.slot);
        List<Trade> original = GlobalCollection.prepare(new SlotBook(List.of(a,b)),v,now);
        assert original.size()==1;
        v.offers.put(b.slot,later);
        SlotBook interrupted = new SlotBook(List.of(original.get(0),b));
        assert !GlobalCollection.live(original,v);
        List<Trade> expanded = GlobalCollection.expand(interrupted,original,v,now+60000);
        assert expanded.size()==2;
        assert expanded.get(0).id.equals(original.get(0).id);
        assert expanded.get(0).collectBatch.equals(original.get(0).collectBatch);
        assert new SlotBook(expanded).open.size()==2;
        assert GlobalCollection.live(expanded,v);
        Trade third = new Trade(1775, "Chisel", 1, 200, 220, 1);
        third.dispatched = true; third.offerWorld = v.world;
        Trade.Offer thirdOffer = new Trade.Offer(third.item, third.slot, third.requested,
                third.requested, third.buy, (long) third.requested * third.buy, "BOUGHT");
        third.observe(thirdOffer);
        v.offers.put(third.slot, thirdOffer);
        SlotBook twoMembers = new SlotBook(List.of(expanded.get(0), expanded.get(1), third));
        List<Trade> three = GlobalCollection.expand(twoMembers, expanded, v, now + 61000);
        assert three.size() == 3 : "Existing multi-offer batches must expand";
        assert three.stream().allMatch(t -> t.collectBatch.equals(original.get(0).collectBatch));
        assert GlobalCollection.live(three, v);
        assert new SlotBook(List.of(three.get(0), expanded.get(1), third)).open.size() == 3;
        assert new SlotBook(List.of(three.get(0), three.get(1), third)).open.size() == 3;
        assert !GlobalCollection.live(List.of(three.get(0), expanded.get(1)), v);
        v.offers.remove(third.slot);
        v.coins++;
        assert GlobalCollection.expand(interrupted,original,v,now+60000).isEmpty();
        v.coins--;
        v.inventory.put(a.item,302);
        assert GlobalCollection.expand(interrupted,original,v,now+60000).isEmpty();
        v.inventory.clear();
        List<Trade> batch = GlobalCollection.prepare(new SlotBook(List.of(a,b)),v,now);
        assert batch.size()==2;
        assert new SlotBook(batch).open.size()==2;
        Trade first = Trade.read(batch.get(0).snapshot());
        Trade second = Trade.read(batch.get(1).snapshot());
        assert new SlotBook(List.of(first)).open.size()==1;
        assert !GlobalCollection.live(List.of(first),v);
        assert GlobalCollection.live(List.of(first,second),v);
        second.collectBatch = "unrelated";
        try { new SlotBook(List.of(first,second)); throw new AssertionError("Accepted unrelated receipts"); }
        catch (IllegalStateException expected) { }
        second.collectBatch = first.collectBatch;
        Trade.Offer remaining = v.offers.get(second.slot);
        v.offers.remove(first.slot);
        v.inventory.put(first.item, first.batchStock);
        assert GlobalCollection.verifiedSubset(List.of(first,second),v).size()==1;
        v.coins += 1085;
        assert GlobalCollection.verifiedSubset(List.of(first,second),v).size()==1;
        assert GlobalCollection.verifiedSubset(List.of(first,second),v).get(0).batchCredit==0;
        v.coins -= 1085;
        Trade partial = GlobalCollection.settle(first,v,2);
        assert GlobalCollection.verifiedSubset(List.of(partial,second),v).isEmpty();
        assert GlobalCollection.live(List.of(partial,second),v);
        assert remaining != null;
        v.offers.clear(); v.inventory.put(560,302); v.inventory.put(1660,34);
        assert GlobalCollection.received(List.of(first,second),v);
        Trade settled = GlobalCollection.settle(first,v,2);
        assert settled.phase == Trade.Phase.HELD;
        assert GlobalCollection.received(List.of(settled,second),v);
        assert new SlotBook(List.of(settled,second)).open.size()==2;
        // One sale plus a fixed purchase refund: only the sale residual can vary.
        Trade sale = new Trade(561, "Nature rune", 100, 100, 200, 0);
        sale.purchased = 100; sale.cost = 10000; sale.phase = Trade.Phase.COLLECT_SELL;
        sale.sold = 100; sale.saleValue = 20000; sale.terminal = "SOLD";
        sale.collectBatch = first.collectBatch; sale.batchSize = 2;
        sale.batchBase = first.batchBase; sale.receiptStarted = first.receiptStarted;
        sale.receiptWorld = v.world; sale.batchCredit = 19600; sale.batchStock = 0;
        Trade purchase = Trade.read(second.snapshot());
        v.inventory.clear(); v.inventory.put(purchase.item, purchase.batchStock);
        v.coins = sale.batchBase + 19800 + purchase.batchCredit;
        List<Trade> recovered = GlobalCollection.verifiedSubset(List.of(sale,purchase),v);
        assert recovered.size() == 2;
        assert recovered.get(0).batchCredit == 19800;
        Trade credited = GlobalCollection.settle(recovered.get(0),v,2);
        assert credited.phase == Trade.Phase.COMPLETE && credited.proceeds == 19800;
        v.coins = sale.batchBase + 20001 + purchase.batchCredit;
        assert GlobalCollection.verifiedSubset(List.of(sale,purchase),v).stream()
                .noneMatch(t -> t.id.equals(sale.id));


        // Live report: 511 cancelled Chaos runes plus five Death rune fills.
        Trade refund = new Trade(562, "Chaos rune", 511, 101, 105, 0);
        refund.phase = Trade.Phase.COLLECT_BUY;
        refund.terminal = "CANCELLED_BUY";
        refund.collectBatch = "partial-sale-regression";
        refund.batchSize = 1; refund.batchBase = 227728;
        refund.receiptStarted = now; refund.receiptWorld = v.world;
        refund.batchCredit = 51611; refund.coinsBefore = refund.batchBase;
        Trade seller = new Trade(560, "Death rune", 221, 214, 221, 1);
        seller.phase = Trade.Phase.SELLING; seller.dispatched = true;
        seller.offerWorld = v.world; seller.purchased = 221; seller.cost = 47294;
        seller.sold = 5; seller.saleValue = 1105;
        v.inventory.clear(); v.offers.clear(); v.coins = 280424;
        v.offers.put(1, new Trade.Offer(560,1,221,5,221,1105,"SELLING"));
        assert GlobalCollection.verifiedSubset(List.of(refund),v).isEmpty();
        Trade early = GlobalCollection.earlySaleReceipt(List.of(refund),List.of(refund,seller),v);
        assert early != null && early.earlySaleCredit == 1085;
        early = Trade.read(early.snapshot());
        assert early.earlySaleBatchCredit == 1085;
        assert GlobalCollection.earlySaleReceipt(List.of(refund),List.of(refund,early),v) == null;
        assert GlobalCollection.verifiedSubset(List.of(refund),v,early.earlySaleBatchCredit).size()==1;
        assert GlobalCollection.settle(refund,v,2).phase == Trade.Phase.CANCELLED;
        // Final sale credits only the remaining units; profit counts all proceeds once.
        early.observe(new Trade.Offer(560,1,221,221,221,48841,"SOLD"));
        v.offers.put(1,new Trade.Offer(560,1,221,221,221,48841,"SOLD"));
        List<Trade> finalSale = GlobalCollection.prepare(new SlotBook(List.of(early)),v,now+1000);
        assert finalSale.size()==1 && finalSale.get(0).batchCredit==46872;
        v.offers.clear(); v.coins += 46872;
        Trade finished = GlobalCollection.settle(finalSale.get(0),v,2);
        assert finished.phase==Trade.Phase.COMPLETE && finished.proceeds==47957;
        assert finished.earlySaleCredit==0;

        // Manually collected group after the original receipt was persisted.
        Trade sapphire = new Trade(1607,"Sapphire",70,226,230,2);
        sapphire.phase = Trade.Phase.BUYING; sapphire.dispatched = true;
        sapphire.offerWorld = v.world; sapphire.purchased = 1; sapphire.cost = 226;
        v.offers.clear(); v.occupied.clear(); v.inventory.clear();
        v.inventory.put(1607,70); v.coins = 327296;
        List<Trade> missing = GlobalCollection.missingReceipts(List.of(refund),
                List.of(refund,seller,sapphire),v,2);
        assert missing.size()==3;
        assert missing.get(0).phase==Trade.Phase.HELD && missing.get(0).purchased==70;
        assert missing.get(1).phase==Trade.Phase.COMPLETE && missing.get(1).proceeds==47957;
        assert missing.get(2).phase==Trade.Phase.CANCELLED;
        // Crash after the purchase and sale were committed but before the refund.
        List<Trade> resumed = GlobalCollection.missingReceipts(List.of(refund),
                List.of(refund,Trade.read(missing.get(0).snapshot()),
                        Trade.read(missing.get(1).snapshot())),v,2);
        assert resumed.size()==1 && resumed.get(0).id.equals(refund.id);
        v.coins++;
        assert GlobalCollection.missingReceipts(List.of(refund),List.of(refund,seller,sapphire),v,2).isEmpty();
        v.coins--; v.inventory.put(1607,69);
        assert GlobalCollection.missingReceipts(List.of(refund),List.of(refund,seller,sapphire),v,2).isEmpty();

        // Historical Eternal boots receipt with unrelated GP movement must
        // neither consume that GP nor block the Dragonfire shield collection.
        Trade boots = new Trade(13235, "Eternal boots", 1, 3911697, 4004520, 0);
        boots.dispatched = true; boots.offerWorld = v.world;
        boots.observe(new Trade.Offer(boots.item, boots.slot, 1, 1, boots.buy, boots.buy, "BOUGHT"));
        boots.beginCollection(7246984);
        boots.receiptStarted = now; boots.receiptWorld = v.world;
        boots.review("Collection unconfirmed");
        Trade shield = new Trade(11284, "Dragonfire shield", 1, 2553279, 2632227, 1);
        shield.dispatched = true; shield.offerWorld = v.world;
        Trade.Offer shieldOffer = new Trade.Offer(shield.item, shield.slot, 1, 1, shield.buy, shield.buy, "BOUGHT");
        shield.observe(shieldOffer);
        v.offers.clear(); v.occupied.clear(); v.inventory.clear(); v.coins = 8805283;
        v.offers.put(shield.slot, shieldOffer);
        SlotBook historical = new SlotBook(List.of(boots, shield));
        assert GlobalCollection.stockOnlyReview(historical,v) == null;
        List<Trade> fresh = GlobalCollection.prepare(historical,v,now+1000);
        assert fresh.size()==1 && fresh.get(0).id.equals(shield.id);
        assert GlobalCollection.live(fresh,v);
        v.inventory.put(boots.item,1);
        Trade stockRecovered = GlobalCollection.stockOnlyReview(historical,v);
        assert stockRecovered != null && stockRecovered.phase == Trade.Phase.HELD;
        assert stockRecovered.cost == 3911697 && stockRecovered.proceeds == 0;
        assert stockRecovered.coinsBefore == 7246984;
        assert GlobalCollection.stockOnlyReview(new SlotBook(List.of(stockRecovered,shield)),v)==null;
        v.inventory.put(boots.item,2);
        assert GlobalCollection.stockOnlyReview(historical,v)==null;
        v.inventory.clear();
        v.offers.put(boots.slot,new Trade.Offer(boots.item,boots.slot,1,1,boots.buy,boots.buy,"BOUGHT"));
        assert !GlobalCollection.detachedReview(boots,v);

        // One stock-only sibling settled; a cancelled partial sale disappeared
        // without its cash receipt. Preserve both records, never invent proceeds.
        Trade partialSale = new Trade(5295, "Seed", 118, 23016, 24000, 4);
        partialSale.phase = Trade.Phase.SELLING;
        partialSale.dispatched = true; partialSale.offerWorld = v.world;
        partialSale.purchased = 118; partialSale.cost = 2715888;
        partialSale.abortSent = true; partialSale.abortAt = now;
        Trade.Offer cancelled = new Trade.Offer(5295,4,118,45,24000,1080000,"CANCELLED_SELL");
        partialSale.observe(cancelled);
        Trade newShield = new Trade(11284,"Dragonfire shield",1,2553279,2632227,1);
        newShield.dispatched = true; newShield.offerWorld = v.world;
        Trade.Offer boughtShield = new Trade.Offer(11284,1,1,1,2553279,2553279,"BOUGHT");
        newShield.observe(boughtShield);
        v.offers.clear(); v.occupied.clear(); v.inventory.clear(); v.coins = 8805283;
        v.capacity = 8; v.spaces = 20;
        v.offers.put(4,cancelled); v.offers.put(1,boughtShield);
        List<Trade> stalled = GlobalCollection.prepare(new SlotBook(List.of(partialSale,newShield)),v,now);
        assert stalled.size()==2;
        v.offers.clear(); v.inventory.put(11284,1); v.inventory.put(5295,73);
        List<Trade> subset = GlobalCollection.verifiedSubset(stalled,v);
        assert subset.size()==1 && subset.get(0).item==11284;
        Trade settledShield = GlobalCollection.settle(subset.get(0),v,2);
        Trade pendingSale = stalled.stream().filter(t -> t.item==5295).findFirst().orElseThrow();
        List<Trade> residual = List.of(settledShield,pendingSale);
        assert GlobalCollection.detachExpired(residual,v,now+29999)==null;
        v.offers.put(4,cancelled);
        assert GlobalCollection.detachExpired(residual,v,now+30000)==null;
        v.offers.clear();
        Trade detached = GlobalCollection.detachExpired(residual,v,now+30000);
        assert detached != null && detached.awaitingReceipt() && detached.detachedBatchReceipt;
        assert detached.proceeds==0 && detached.cost==2715888;
        assert detached.collectBatch.equals(pendingSale.collectBatch);
        assert Trade.read(detached.snapshot()).detachedBatchReceipt;
        assert GlobalCollection.detachExpired(List.of(settledShield,detached),v,now+31000)==null;
        Trade nextBuy = new Trade(1775,"Chisel",1,200,220,2);
        nextBuy.dispatched=true; nextBuy.offerWorld=v.world;
        Trade.Offer nextOffer = new Trade.Offer(1775,2,1,1,200,200,"BOUGHT");
        nextBuy.observe(nextOffer); v.offers.put(2,nextOffer);
        assert GlobalCollection.prepare(new SlotBook(List.of(settledShield,detached,nextBuy)),v,now+31000).size()==1;
    }
}
