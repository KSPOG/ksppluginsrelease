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
        v.offers.clear(); v.inventory.put(560,302); v.inventory.put(1660,34);
        assert GlobalCollection.received(List.of(first,second),v);
        Trade settled = GlobalCollection.settle(first,v,2);
        assert settled.phase == Trade.Phase.HELD;
        assert GlobalCollection.received(List.of(settled,second),v);
        assert new SlotBook(List.of(settled,second)).open.size()==2;
    }
}
