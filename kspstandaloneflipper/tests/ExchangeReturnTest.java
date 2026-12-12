package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ExchangeReturn.Step.*;

import java.util.ArrayList;
import java.util.List;

public final class ExchangeReturnTest {
    private static final long NOW = 1800000000000L;
    private final ExchangeReturn gate = new ExchangeReturn();
    private final StandaloneFlipperScript.View view = new StandaloneFlipperScript.View();
    private final List<Trade> trades = new ArrayList<>();
    private final SlotBook book;

    private ExchangeReturnTest() {
        view.capacity = 3;
        view.world = 301;
        view.spaces = 20;
        for (int i = 0; i < 3; i++) {
            Trade t = new Trade(100 + i, "Item " + i, 10, 100, 150, i);
            Trade.Offer offer = new Trade.Offer(t.item, i, 10, 0, 100, 0, "BUYING");
            t.dispatched = true;
            t.observe(offer);
            t.updated = NOW - 180000;
            trades.add(t);
            view.offers.put(i, offer);
            view.occupied.add(t.item);
        }
        book = new SlotBook(trades);
    }

    private ExchangeReturn.Step step(long offset, boolean opened) {
        return gate.advance(1L, view, book, NOW + offset, opened, null);
    }

    private void unchanged() {
        assert step(0, false) == IDLE;
        assert book.next(view, NOW, 20, true, 0) == null && book.owned(view) == 3;
        SessionPolicy.Rest rest = new SessionPolicy.Rest();
        rest.start(1L, 301, NOW - 61000);
        rest.offline(NOW - 60000, 1);
        assert rest.beginReturn(1L, NOW, 0);
        gate.start(rest.profile, rest.world);
        rest.clear(); // Welcome screen dismissed before inventory and slots arrive.
        assert gate.pending();
        assert gate.advance(1L, null, book, NOW, false, null) == WAIT;
        assert gate.advance(2L, view, book, NOW, false, null) == WAIT;
        assert !gate.matches(2L, 301) && !gate.matches(1L, 302);
        view.world = 302;
        assert step(1000, false) == WAIT;
        view.world = 301;
        assert gate.advance(1L, view, book, NOW + 2000, false, "User input") == WAIT;
        assert step(3000, false) == OPEN;
        assert step(4000, false) == WAIT;
        assert step(5000, true) == WAIT;
        assert step(6000, true) == RESUME;
        assert !gate.pending() && step(7000, false) == IDLE;
        long checked = NOW + 6000;
        long due = SessionPolicy.checkAt(book, checked, 2);
        assert due == checked + 120000;
        assert SessionPolicy.countdown(due, checked).equals("02:00");
        assert SessionPolicy.countdown(due, checked + 18000).equals("01:42");
        assert SessionPolicy.countdown(due, due - 1).equals("00:01");
        assert SessionPolicy.countdown(due, due + 1).equals("00:00");
        Trade first = trades.get(0);
        assert SessionPolicy.decideAt(first, due - 1, true, 20, true, due)
                == SessionPolicy.Action.MONITOR;
        assert SessionPolicy.decideAt(first, due, true, 20, true, due)
                == SessionPolicy.Action.LOGOUT;
        trades.get(2).updated = checked + 50000;
        assert SessionPolicy.checkAt(book, checked, 2) == due + 50000;
        assert SessionPolicy.decideAt(first, due, true, 1, true, due)
                == SessionPolicy.Action.ABORT;
    }

    private void changed() {
        gate.start(1L, 301);
        assert step(0, true) == WAIT;
        Trade.Offer late = view.offers.remove(2);
        assert step(1000, true) == WAIT && gate.reason.contains("slot 3");
        view.offers.put(2, late);
        Trade partial = trades.get(0), complete = trades.get(1);
        view.offers.put(0, new Trade.Offer(partial.item, 0, 10, 3, 100, 300, "BUYING"));
        view.offers.put(1, new Trade.Offer(complete.item, 1, 10, 10, 100, 1000, "BOUGHT"));
        assert step(2000, true) == RECONCILE;
        assert book.next(view, NOW, 20, true, 0) == complete;
        complete.observe(view.offers.get(1));
        complete.beginCollection(5000);
        view.offers.remove(1);
        view.occupied.remove(complete.item);
        assert step(3000, false) == RECONCILE;
        assert book.next(view, NOW, 20, true, 0) == complete;
        complete.settle(10, 5000);
        view.inventory.put(complete.item, 10);
        assert step(4000, false) == OPEN;
        assert step(5000, true) == WAIT;
        assert step(6000, true) == RECONCILE;
        partial.observe(view.offers.get(0));
        assert step(7000, true) == RESUME;
        assert complete.phase == Trade.Phase.HELD && partial.purchased == 3;
    }

    private void retries() {
        gate.start(1L, 301);
        for (int i = 0; i < 3; i++) {
            assert step(i * 5000, false) == OPEN;
            assert step(i * 5000 + 4999, false) == WAIT;
        }
        assert step(15000, false) == WAIT && gate.reason.contains("manually");
        assert step(16000, true) == WAIT;
        view.offers.clear();
        assert step(25999, true) == WAIT;
        assert step(26000, true) == RECONCILE;
        gate.clear();
        assert step(27000, false) == IDLE;
    }

    public static void main(String[] args) {
        new ExchangeReturnTest().unchanged();
        new ExchangeReturnTest().changed();
        new ExchangeReturnTest().retries();
        System.out.println("GE reopening, three-slot reconciliation, return guards and countdown passed");
    }
}
