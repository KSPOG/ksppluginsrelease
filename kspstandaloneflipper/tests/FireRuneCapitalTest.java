package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.RiskModelTest.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ResearchSignalTest.NOW;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.CapitalRiskTest.policyFor;

public final class FireRuneCapitalTest {
    static Trade sale(long now) {
        Trade t = new Trade(554, "Fire rune", 3658, 5, 6, 2);
        t.created = now - 1032000;
        t.updated = now - 707000;
        t.legStarted = t.created;
        t.dispatched = true;
        t.phase = Trade.Phase.SELLING;
        t.purchased = 3658;
        t.cost = 18290;
        t.observe(new Trade.Offer(554, 2, 3658, 1500, 6, 9000, "SELLING"));
        return Trade.read(t.snapshot());
    }

    static List<StandaloneFlipperMarket.Quote> market(long time, int shocks) {
        List<StandaloneFlipperMarket.Quote> quotes = new ArrayList<>();
        for (int id = 1; id <= 40; id++)
            quotes.add(item(id, time, id <= shocks ? 700 : 1000, 6000));
        return quotes;
    }

    public static void main(String[] args) {
        var t = sale(NOW);
        var book = new SlotBook(List.of(t));
        assert t.outstanding() == 2158 && t.invested() == 10790 && t.proceeds == 0;
        assert book.reserved == 18290 && book.entrySlots(2, 3) == 2;
        var normal = policyFor(RiskModel.EMPTY, book, 441762);
        assert normal.total == 460052 && normal.reserve == 46006 && normal.cash == 395756;
        var risk = RiskModel.EMPTY.observe(market(NOW, 0), NOW);
        long now = NOW + STEP;
        risk = risk.observe(market(now, 16), now);
        var paused = policyFor(risk, book, 441762);
        assert paused.cash == 0 && paused.capitalReason().contains("Market pause");
        for (int i = 1; i <= 6; i++) {
            now += STEP;
            risk = risk.observe(market(now, 8), now);
            assert risk.market.percent == (i / 3) * 25 : risk.status;
            assert risk.percent(1) == 0;
            if (i == 3) assert policyFor(risk, book, 441762).cash == 85221;
            var repeated = risk.observe(market(now, 8), now + 60000);
            assert repeated.market.clean == risk.market.clean;
        }
        assert risk.observe(market(now + STEP, 8), now + STEP).market.percent == 50;
        assert risk.observe(market(now + STEP, 16), now + STEP).market.percent == 0;
    }
}
