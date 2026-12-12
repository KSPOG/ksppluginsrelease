package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.nio.file.Files;
import java.util.Properties;

public final class PurchasedReviewTest {
    private static final long NOW = 1800000000000L;

    private static Trade purchase(int item, String name, int qty, int price, int slot) {
        Trade t = new Trade(item, name, qty, price, price + 10, slot);
        t.dispatched = true;
        t.observe(new Trade.Offer(item, slot, qty, qty, price, (long) price * qty, "BOUGHT"));
        return t;
    }

    private static Trade priorProfit() {
        Trade t = purchase(123, "Previous trade", 1, 100, 2);
        t.beginCollection(1000);
        t.settle(1, 1000);
        t.beginSale(2, 15465);
        t.dispatched = true;
        t.observe(new Trade.Offer(123, 2, 1, 1, 15465, 15465, "SOLD"));
        t.beginCollection(1000);
        t.settle(0, 16465);
        assert t.phase == Trade.Phase.COMPLETE && t.net() == 15365;
        return t;
    }

    private static void run(boolean chaosFirst) throws Exception {
        var dir = Files.createTempDirectory("missing-rune-stock");
        var journal = new StandaloneFlipperJournal(dir, "Player");
        journal.save(priorProfit().snapshot());
        Trade chaos = purchase(562, "Chaos rune", 1160, 99, 0);
        Trade fire = purchase(554, "Fire rune", 3683, 5, 1);
        chaos.submissionCoins = 518230;
        fire.submissionCoins = 403390;
        Properties firstBid = chaos.snapshot();
        firstBid.setProperty("gpDebits", chaos.id);
        firstBid.setProperty("gpBalance", "403390");
        journal.save(firstBid);
        Properties secondBid = fire.snapshot();
        secondBid.setProperty("gpDebits", chaos.id + "," + fire.id);
        secondBid.setProperty("gpBalance", "384975");
        journal.save(secondBid);
        chaos.receiptStarted = NOW - 86400000;
        chaos.receiptWorld = 301;
        chaos.beginCollection(384975);
        journal.save(chaos.snapshot());
        chaos.review("Collection unconfirmed");
        journal.save(chaos.snapshot());
        fire.review("Missing offer or unexpected stock");
        journal.save(fire.snapshot());
        assert chaos.awaitingReceipt() && !fire.awaitingReceipt() && !OrphanRecovery.eligible(fire);
        var v = new StandaloneFlipperScript.View();
        v.name = "Player";
        v.world = 301;
        v.capacity = 3;
        v.coins = 384975;
        v.inventory.put(995, 384975);
        var state = journal.restore(new BuyLimits(), NOW);
        var book = new SlotBook(state.trades.values());
        assert book.reserved == 133255 && book.open.size() == 2;
        assert state.receipts.observe(book, v, NOW, 2) == null && !state.receipts.sampling();
        assert !book.safeForEntry(v);
        String[] ids = chaosFirst ? new String[]{chaos.id, fire.id} : new String[]{fire.id, chaos.id};
        for (int i = 0; i < ids.length; i++) {
            Trade t = state.trades.get(ids[i]);
            assert t.phase == Trade.Phase.REVIEW && History.position(t)[14].equals(t.id);
            var request = new History.ArchiveRequest(t.id, 0);
            assert request.confirmed == null;
            v.freshBank = false;
            v.bankEpoch = 5;
            v.bank = 0;
            assert StandaloneFlipperScript.archiveRejection(request, t, v, false) != null;
            v.freshBank = true;
            assert StandaloneFlipperScript.archiveRejection(request, t, v, true) != null;
            assert StandaloneFlipperScript.archiveRejection(request, t, v, false) == null;
            assert journal.inspect(t, v, NOW, new Properties(), state.receipts) == null;
            ReviewEvidence check = journal.inspect(t, v, NOW, state.last, state.receipts);
            assert check.summary.contains(t.reason) && check.summary.contains("384975");
            assert check.summary.contains("verified bid debit " + t.cost + " GP");
            assert check.summary.contains(t.item == 562 ? "3 retained" : "2 retained");
            assert check.summary.contains(t.item == 562 ? "observed difference 0" : "No verified");
            assert journal.load().equals(state.last);
            assert check.resolve(t, v, true, NOW) == null;
            assert check.resolve(t, v, false, NOW + 120001) == null;
            assert check.resolve(state.trades.get(ids[1-i]), v, false, NOW) == null;
            v.bankItems.put(t.item, (long) t.purchased);
            assert ReviewEvidence.conflict(t, v, false).contains("in bank " + t.purchased);
            assert check.resolve(t, v, false, NOW) == null;
            v.bankItems.clear();
            v.inventory.put(t.item, 1);
            assert check.resolve(t, v, false, NOW) == null;
            v.inventory.remove(t.item);
            v.offers.put(2, new Trade.Offer(t.item, 2, 1, 0, 10, 0, "BUYING"));
            assert check.resolve(t, v, false, NOW) == null;
            v.offers.clear();
            v.coins++;
            assert check.resolve(t, v, false, NOW) == null;
            v.coins--;
            v.bankEpoch++;
            assert check.resolve(t, v, false, NOW) == null;
            v.bankEpoch--;
            v.name = "Other";
            assert check.resolve(t, v, false, NOW) == null;
            v.name = "Player";
            v.offers.put(2, new Trade.Offer(999, 2, 1, 0, 10, 0, "BUYING"));
            var confirmed = new History.ArchiveRequest(t.id, 0, check);
            Trade archived = confirmed.confirmed.resolve(t, v, false, NOW + 1000);
            assert archived.phase == Trade.Phase.ARCHIVED && t.phase == Trade.Phase.REVIEW;
            assert archived.cost == t.cost && archived.purchased == t.purchased;
            assert archived.sold == 0 && archived.proceeds == 0 && History.row(archived)[13] == null;
            assert check.resolve(archived, v, false, NOW + 2000) == null;
            Properties row = archived.snapshot();
            state.receipts.stage(t, archived, row);
            journal.save(row, state.last);
            journal = new StandaloneFlipperJournal(dir, "PLAYER");
            state = journal.restore(new BuyLimits(), NOW);
            book = new SlotBook(state.trades.values());
            assert book.reserved == (i == 1 ? 0 : chaosFirst ? 18415 : 114840);
            assert book.open.size() == 1-i && state.trades.size() == 3;
            assert new History.Stats(state.trades.values(), 0).net == 15365;
            assert v.coins == 384975 && v.offers.get(2).item == 999;
            v.offers.clear();
        }
        assert book.safeForEntry(v) && book.available(v.coins, 500000, 0) == 384975;
    }

    public static void main(String[] args) throws Exception {
        run(true);
        run(false);
        System.out.println("Missing rune stock, confirmed independent releases and prior profit passed");
    }
}
