package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ResearchSignalTest.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperMarket.Quote;

public final class QuietMarketRecoveryTest {
    static List<Quote> market(long time, int pending, int healthy) {
        List<Quote> rows = new ArrayList<>();
        for (int id = 1; id <= 54; id++) {
            int fast = id <= pending ? 100 : 500;
            rows.add(new Quote(id, "Item " + id, false, 5000, 100, 110, 6000, time/1000, time/1000,
                    id > pending + healthy ? Integer.MAX_VALUE : 0, 9, 9,
                    new MarketAnalysis(100, 110, 100, 110, 100, 110, 6000, 6000, fast, fast)));
        }
        return rows;
    }

    public static void main(String[] args) {
        var before = RiskModel.EMPTY.observe(market(NOW, 0, 54), NOW);
        var paused = new RiskModel(before.items, new RiskModel.Gate(0, 0, NOW/1000), NOW/1000, "Migrated");
        long t = NOW + 300000;
        var snapshot = paused.observe(market(t, 18, 3), t);
        assert snapshot.status.contains("0/54") && snapshot.status.contains("18 pending • 3 fresh healthy");
        assert snapshot.market.clean == 0;
        var book = new SlotBook(List.of(FireRuneCapitalTest.sale(NOW)));
        var baseline = new AdaptivePolicy(new StandaloneFlipperConfig() {}, book, 450762, RANKING, t, snapshot);
        assert baseline.cash == 403856 && baseline.total == 469052;
        assert CapitalRiskTest.policyFor(snapshot, book, 450762).cash == 0;
        assert paused.observe(market(t + 60000, 18, 2), t + 60000).market.clean == 0;
        var persistent = snapshot.observe(market(t + 300000, 18, 3), t + 300000);
        assert persistent.market.clean == 0 && persistent.status.contains("18/54");
        for (int i = 1; i <= 3; i++) {
            long now = NOW + i * 360000L;
            var rows = market(now, i == 1 ? 18 : 0, 3);
            snapshot = snapshot.observe(rows, now);
            assert snapshot.market.clean == i % 3 : snapshot.status;
            assert snapshot.observe(rows, now + 360000).market.clean == i % 3;
        }
        assert snapshot.market.percent == 25 && snapshot.memberGate.percent == 0;
        assert CapitalRiskTest.policyFor(snapshot, book, 450762).cash == 87246;
    }
}
