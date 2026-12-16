package net.runelite.client.plugins.microbot.kspstandaloneflipper;
import java.util.List;
public final class GlobalCollectionIntentTest {
    public static void main(String[] args) {
        long now = System.currentTimeMillis();
        Trade buy = new Trade(1660, "Ruby necklace", 34, 999, 1037, 2);
        buy.dispatched = true;
        buy.submissionCoins = 224602;
        StandaloneFlipperScript.View v = new StandaloneFlipperScript.View();
        v.world = 301; v.capacity = 3; v.spaces = 27; v.coins = 190636;
        Trade.Offer offer = new Trade.Offer(1660, 2, 34, 34, 999, 33966, "BOUGHT");
        v.offers.put(2, offer);
        SlotBook book = new SlotBook(List.of(buy));
        assert StandaloneFlipperScript.pendingCollectionIntent(book) != null;
        assert GlobalCollection.prepare(book, v, now).isEmpty();
        assert GlobalCollection.blocker(book, v).contains("BUY_INTENT");
        assert buy.submissionCoins - v.coins == (long) buy.buy * buy.requested;
        buy.observe(offer); buy.offerWorld = v.world;
        book = new SlotBook(List.of(buy));
        assert buy.phase == Trade.Phase.BUYING;
        assert StandaloneFlipperScript.pendingCollectionIntent(book) == null;
        assert GlobalCollection.prepare(book, v, now).size() == 1;
        Trade sale = new Trade(1660, "Ruby necklace", 34, 999, 1037, 2);
        sale.phase = Trade.Phase.SELL_INTENT;
        sale.purchased = 34; sale.cost = 33966; sale.dispatched = true;
        offer = new Trade.Offer(1660, 2, 34, 34, 1037, 35258, "SOLD");
        v.offers.put(2, offer);
        book = new SlotBook(List.of(sale));
        assert StandaloneFlipperScript.pendingCollectionIntent(book) != null;
        sale.observe(offer); sale.offerWorld = v.world;
        book = new SlotBook(List.of(sale));
        assert sale.phase == Trade.Phase.SELLING;
        assert StandaloneFlipperScript.pendingCollectionIntent(book) == null;
        assert GlobalCollection.prepare(book, v, now).size() == 1;
    }
}
