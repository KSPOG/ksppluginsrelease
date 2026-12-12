package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.nio.file.Files;
import java.util.List;
import java.util.Properties;

public final class AutomaticReviewTest {
    private static final long NOW = 1800000000000L;
    private static final long GP = 384975;

    private static Trade buy(int id, int quantity, int price, int slot) {
        Trade t = new Trade(id, id == 562 ? "Chaos rune" : "Fire rune",
                quantity, price, price + 5, slot);
        t.dispatched = true;
        t.submissionCoins = GP + (long) quantity * price;
        t.observe(new Trade.Offer(id, slot, quantity, quantity, price, t.submissionCoins - GP, "BOUGHT"));
        return t;
    }

    private static StandaloneFlipperScript.View view() {
        var v = new StandaloneFlipperScript.View();
        v.world = 301;
        v.name = "Player";
        v.capacity = 3;
        v.bankEpoch = 5;
        v.bank = 0;
        v.coins = GP;
        v.inventory.put(995, (int) GP);
        return v;
    }

    private static void runes() throws Exception {
        var journal = new StandaloneFlipperJournal(Files.createTempDirectory("auto-review"), "Player");
        Trade chaos = buy(562, 1160, 99, 0), fire = buy(554, 3683, 5, 1);
        chaos.submissionCoins += fire.cost;
        chaos.receiptWorld = 301;
        chaos.receiptStarted = NOW - 86400000;
        chaos.beginCollection(GP);
        journal.save(chaos.snapshot());
        chaos.review("Collection unconfirmed");
        journal.save(chaos.snapshot());
        journal.save(fire.snapshot());
        fire.review(OrphanRecovery.MISSING);
        journal.save(fire.snapshot());
        var state = journal.restore(new BuyLimits(), NOW);
        var book = new SlotBook(state.trades.values());
        var review = new AutomaticReview();
        var v = view();
        v.historyItems.add(554);
        review.refresh(book, v);
        assert review.needed(book, v, NOW);
        assert review.inspect(book, v, NOW, journal, state.last, state.receipts) == null;
        assert !review.sampling() && !book.safeForEntry(v);
        v.freshBank = true;
        assert review.inspect(book, v, NOW + 1000, journal, state.last, state.receipts) == null;
        assert review.sampling() && review.isolated.isEmpty();
        assert review.inspect(book, v, NOW + 2000, journal, state.last, state.receipts) == null;
        assert review.isolated.size() == 2 && review.isolated.get(fire.id).contains("history item");
        assert journal.load().equals(state.last);
        book = new SlotBook(state.trades.values(), review.isolated);
        assert book.reserved == 133255 && book.entrySlots(3, 3) == 3;
        assert book.next(v, NOW, 20, true, 0) == null;
        assert book.canOpen(v, 0, 100) && !book.canOpen(v, 0, 562) && !book.canOpen(v, 0, 554);
        var policy = new AdaptivePolicy(new StandaloneFlipperConfig() {}, book, GP, new Ranking(List.of()));
        assert policy.total == GP && policy.cash == policy.budget - 133255;
        assert new History.Stats(state.trades.values(), 0).count == 0;
        v.offers.put(2, new Trade.Offer(999, 2, 1, 0, 10, 0, "BUYING"));
        assert book.canOpen(v, 1, 100) && !book.canOpen(v, 2, 100);
        v.offers.put(0, new Trade.Offer(554, 0, 1, 0, 5, 0, "BUYING"));
        assert !book.safeForEntry(v) && review.refresh(book, v);
        assert !review.isolated.containsKey(fire.id);
        v.offers.clear();
        v.world++;
        assert review.refresh(book, v) && review.isolated.isEmpty();

        History history = new History();
        History.ArchiveRequest first = new History.ArchiveRequest(chaos.id, 0);
        History.ArchiveRequest second = new History.ArchiveRequest(fire.id, 0);
        history.enqueue(first);
        history.enqueue(second);
        history.enqueue(first);
        assert history.takeRequest() == first && history.takeRequest() == second;
        assert history.takeRequest() == null;
        v.world = 301;
        history.enqueue(first);
        history.enqueue(second);
        for (String id : List.of(chaos.id, fire.id)) {
            var inspection = history.takeRequest();
            assert inspection.id.equals(id);
            Trade current = state.trades.get(id);
            var evidence = journal.inspect(current, v, NOW, state.last, state.receipts);
            history.enqueue(new History.ArchiveRequest(id, 0, evidence));
            var confirmed = history.takeRequest();
            assert confirmed.id.equals(id) && confirmed.confirmed == evidence;
            Trade archived = evidence.resolve(current, v, false, NOW + 1000);
            assert archived != null && archived.phase == Trade.Phase.ARCHIVED;
            journal.save(archived.snapshot(), state.last);
            state = journal.restore(new BuyLimits(), NOW);
            assert new SlotBook(state.trades.values()).reserved == (id.equals(chaos.id) ? 18415 : 0);
        }
        assert history.takeRequest() == null;
        history.enqueue(second);
        history.close();
        assert history.takeRequest() == null;
    }

    private static void proof(boolean debit, boolean terminal, int held, int bank, int delta,
            boolean changed) throws Exception {
        var journal = new StandaloneFlipperJournal(Files.createTempDirectory("auto-proof"), "Player");
        Trade t = buy(554, 3683, 5, 1);
        if (!terminal) t.terminal = "";
        Properties row = t.snapshot();
        if (debit) {
            row.setProperty("gpWorld", "301");
            row.setProperty("gpDebits", t.id);
            row.setProperty("gpBalance", Long.toString(GP));
        }
        journal.save(row);
        t.review(OrphanRecovery.MISSING);
        journal.save(t.snapshot());
        var state = journal.restore(new BuyLimits(), NOW);
        var book = new SlotBook(state.trades.values());
        var review = new AutomaticReview();
        var v = view();
        v.freshBank = true;
        if (held > 0) v.inventory.put(554, held);
        if (bank > 0) v.bankItems.put(554, (long) bank);
        v.coins += delta;
        review.refresh(book, v);
        assert review.inspect(book, v, NOW, journal, state.last, state.receipts) == null;
        if (changed) v.bankEpoch++;
        Trade result = review.inspect(book, v, NOW + 1000, journal, state.last, state.receipts);
        if (debit && terminal && held == 3683 && bank == 0 && delta == 0 && !changed) {
            assert result != null && result.phase == Trade.Phase.HELD;
            assert result.proceeds == 0 && result.sold == 0 && result.cost == 18415;
            journal.save(result.snapshot(), state.last);
            var replay = journal.restore(new BuyLimits(), NOW);
            assert !review.needed(new SlotBook(replay.trades.values()), v, NOW);
        } else assert result == null;
        assert review.isolated.containsKey(t.id) == (held == 0 && !changed);
        assert t.phase == Trade.Phase.REVIEW;
    }

    public static void main(String[] args) throws Exception {
        runes();
        proof(true, true, 3683, 0, 0, false);
        proof(false, true, 3683, 0, 0, false);
        proof(true, false, 3683, 0, 0, false);
        proof(true, false, 0, 0, 0, false);
        proof(true, true, 3683, 0, 1, false);
        proof(true, true, 3683, 0, 0, true);
        proof(true, true, 3682, 0, 0, false);
        proof(true, true, 3683, 1, 0, false);
        proof(true, true, 0, 3683, 0, false);
        System.out.println("Automatic review, missing runes, reserved exposure and archive queue passed");
    }
}
