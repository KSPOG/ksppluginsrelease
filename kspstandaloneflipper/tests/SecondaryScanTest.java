package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperMarket.Quote;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.OpportunityReplayTest.*;

public final class SecondaryScanTest {
    static Quote near(int id, int high, int age, int deviation) {
        long now = NOW / 1000;
        PriceHistory history = PriceHistory.EMPTY;
        for (int i = 3; i > 0; i--)
            history = history.update(now, now - 300L * i, 1000, high, 400);
        return new Quote(id, "Item " + id, false, 10000, 1000, high, 600, now, now - age,
                deviation, 100, 100, new MarketAnalysis(1000, high, 1000, high, 1000, high,
                        600, 600, -1, -1), history);
    }

    public static void main(String[] args) throws Exception {
        var c = new StandaloneFlipperConfig() {};
        var q = near(43, 1200, 0, 0);
        var audit = new ScanAudit();
        audit.flow(q, 375, 500, "below floor");
        assert audit.details().stream().anyMatch(s -> s.contains("no lower secondary threshold"));
        assert audit.details().stream().anyMatch(s -> s.contains("retryStatus=no lower secondary threshold"));
        var manualAudit = new ScanAudit();
        manualAudit.flow(q, 375, 500, "manual");
        assert manualAudit.details().stream().anyMatch(s -> s.contains("retryStatus=manual"));
        var validAudit = new ScanAudit();
        validAudit.flow(q, 1000, 500, null);
        assert validAudit.details().stream().anyMatch(s -> s.contains("retryStatus=eligible for review"));
        var quotes = new LinkedHashMap<Integer, Quote>();
        quotes.put(43, q);
        quotes.put(44, near(44, 1200, 400, 0));
        quotes.put(45, near(45, 1200, 0, 20));
        quotes.put(46, near(46, 1030, 0, 0));
        quotes.put(557, near(557, 1300, 0, 0));
        var result = scan(c, quotes, 3, HALF, new Research());
        assert result.scanned == 5 && result.eligible == 1 : result.filters;
        assert result.filters.contains("Secondary checked=4") && result.filters.contains("STALE_HIGH=1")
                && result.filters.contains("DEVIATION=1") && result.filters.contains("MIN_NET=1");
        assert result.best().quote == q && result.best().profit >= 545;
        assert scan(c, quotes, 0, HALF, new Research()).best() == null;
        var manual = new StandaloneFlipperConfig() {
            public boolean manualMarket() { return true; }
            public int minVolume() { return 1000; }
        };
        assert scan(manual, quotes, 3, HALF, new Research()).best() == null;
        var loss = new Research();
        loss.lossLimit = 100;
        loss.dailyNet = -100;
        assert scan(c, quotes, 3, HALF, loss).best() == null;
        quotes.put(47, item(47, false, 150, 50000, 0));
        result = scan(c, quotes, 3, HALF, new Research());
        assert !result.filters.contains("Secondary") && result.best().quote.id == 47;
        quotes.clear();
        for (int i = 100; i > 0; i--) quotes.put(i, near(i, 1200, 0, 0));
        result = scan(c, quotes, 3, HALF, new Research());
        assert result.scanned == 100 && result.eligible == 64 && result.filters.contains("Secondary checked=64");
    }
}
