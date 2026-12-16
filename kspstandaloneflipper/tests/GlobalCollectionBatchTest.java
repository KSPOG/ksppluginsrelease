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

    }
}
