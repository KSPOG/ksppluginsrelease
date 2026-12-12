package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.AutoResearch.*;

public final class AutonomousResearchTest {
    static final long NOW = 1800000000000L;
    static StandaloneFlipperMarket.Quote quote(int id, long time, int low, int high) {
        long stamp = time / 1000;
        return new StandaloneFlipperMarket.Quote(id, "Item " + id, id % 2 == 0,
                100, low, high, 6000, stamp, stamp, 0, 0, 0);
    }

    public static void main(String[] args) {
        Dataset data = new Dataset();
        for (int batch = 0; batch < 36; batch++) {
            long now = NOW + batch * INTERVAL;
            List<StandaloneFlipperMarket.Quote> quotes = new ArrayList<>();
            for (int i = 2300; i > 0; i--) quotes.add(quote(i, now, 100, 150 + i));
            assert data.sample(quotes, now) == BATCH;
            assert data.sample(quotes, now + 100) == 0;
            assert data.profiles.containsKey(2300) && data.profiles.size() <= LIMIT;
            if (batch == 1) assert data.profiles.containsKey(128);
            data.check();
        }
        assert data.profiles.size() == LIMIT && data.profiles.get(2300).samples == 36;
        assert data.profiles.get(2300).wallet.count > 0;
        assert data.sample(List.of(), data.saved + RETENTION) == 0 && data.profiles.isEmpty();
        long t = data.saved + INTERVAL;
        assert data.sample(List.of(quote(1, t - 301000, 10, 20), quote(2, t, 100, 101)), t) == 1;
        var item = data.profiles.get(2);
        assert item.positive == 0 && item.meanMargin == -1 && item.wallet.requested == 0;
        assert data.sample(List.of(quote(2, t, 100, 101)), t + INTERVAL) == 0;
        assert data.sample(List.of(new StandaloneFlipperMarket.Quote(2, "Item 2", true,
                100, 100, 150, 1000, t/1000, t/1000+120, 0, 0, 0)), t + 2*INTERVAL) == 0;
        data.sample(List.of(quote(2, t+3*INTERVAL, 100, 150)), t+3*INTERVAL);
        assert item.volatility() == null;
        data.sample(List.of(quote(2, t+4*INTERVAL, 95, 155)), t+4*INTERVAL);
        assert item.volatility() > 0 && item.positive == 2 && item.meanFlow == 6000;
        assert item.wallet.held > 0 && item.wallet.realized == 0;
    }
}
