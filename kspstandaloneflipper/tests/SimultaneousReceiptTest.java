package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.nio.file.Files;
import java.util.List;

public final class SimultaneousReceiptTest {
    private static final long NOW = 1800000000000L;

    private static Trade purchase(int item, int slot, int cost) {
        Trade t = new Trade(item, "Rune", 10, 100, 120, slot);
        t.dispatched = true;
        t.observe(new Trade.Offer(item, slot, 10, 10, 100, cost, "BOUGHT"));
        t.receiptStarted = NOW - 60000;
        t.receiptWorld = 301;
        t.beginCollection(5000);
        t.review("Slot changed during collection");
        assert t.awaitingReceipt();
        return t;
    }

    public static void main(String[] args) throws Exception {
        Trade a = purchase(562, 0, 990), b = purchase(554, 1, 980);
        var journal = new StandaloneFlipperJournal(Files.createTempDirectory("shared"), "Player");
        journal.save(a.snapshot());
        journal.save(b.snapshot(), a.snapshot());
        var state = journal.restore(new BuyLimits(), NOW);
        var book = new SlotBook(state.trades.values());
        var proof = state.receipts;
        var v = new StandaloneFlipperScript.View();
        v.capacity = v.spaces = 3;
        v.world = 301;
        v.coins = 5029;
        v.inventory.put(a.item, 10);
        v.inventory.put(b.item, 10);
        v.offers.put(0, new Trade.Offer(999, 0, 10, 0, 1, 0, "BUYING"));
        assert proof.observe(book, v, NOW, 0) == null && !proof.sampling();
        v.coins++;
        v.offers.put(2, new Trade.Offer(a.item, 2, 10, 0, 100, 0, "BUYING"));
        assert proof.observe(book, v, NOW + 1000, 0) == null && !proof.sampling();
        v.offers.remove(2);
        v.inventory.put(b.item, 9);
        assert proof.observe(book, v, NOW + 2000, 0) == null && !proof.sampling();
        v.inventory.put(b.item, 10);
        assert proof.observe(book, v, NOW + 3000, 0) == null && proof.sampling();
        Trade first = proof.observe(book, v, NOW + 4000, 0);
        assert first.phase == Trade.Phase.HELD && first.proceeds == 0;
        Trade other = first.id.equals(a.id) ? b : a;
        var row = first.snapshot();
        row.setProperty("gpBalance", "5030");
        proof.stage(state.trades.get(first.id), first, row);
        journal.save(row, state.last);
        var restart = journal.restore(new BuyLimits(), NOW + 5000);
        book = new SlotBook(restart.trades.values());
        proof = restart.receipts;
        assert proof.baseline(first.id) == null && proof.baseline(other.id) == 5000 + 1000 - first.cost;
        assert proof.observe(book, v, NOW + 6000, 0) == null;
        Trade second = proof.observe(book, v, NOW + 7000, 0);
        assert second.id.equals(other.id) && second.phase == Trade.Phase.HELD;
        assert new SlotBook(List.of(first, second)).reserved == 1970 && second.proceeds == 0;
        assert v.offers.get(0).item == 999;
    }
}
