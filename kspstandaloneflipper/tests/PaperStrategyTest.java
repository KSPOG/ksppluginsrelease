package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import static net.runelite.client.plugins.microbot.kspstandaloneflipper.MarketTape.*;

public final class PaperStrategyTest {
    public static void main(String[] args) {
        long now = 1800000000000L;
        for (var wallet : Research.strategies(100000)) {
            var p = new Point(now, 100, 150, 1000, 10);
            wallet.step(p);
            wallet.step(p);
            assert wallet.held == 0 && wallet.realized == 0 && wallet.requested == 10;
            wallet.step(new Point(now + HOUR, 100, 150, 1000, 10));
            assert wallet.held == 10 && wallet.realized == 0;
            wallet.step(new Point(now + 2 * HOUR, 100, 150, 100, 10));
            assert wallet.held == 5 && wallet.count == 0;
            wallet.step(new Point(now + 3 * HOUR, 100, 150, 100, 10));
            assert wallet.held == 0 && wallet.count == 1;
            assert wallet.realized == wallet.cash - wallet.initial;
            assert wallet.fees == 10 * StandaloneFlipperStrategy.tax(wallet.ask);
            assert wallet.realized == wallet.forecast;
            wallet.step(new Point(now + 4 * HOUR, 100, 150, 100, 10));
            assert wallet.requested == 0;
            for (int i = 5; i <= 6; i++) wallet.step(new Point(now + i * HOUR, 100, 150, 1000, 10));
            wallet.step(new Point(now + 10 * HOUR, 10, 11, 1000, 10));
            assert wallet.drawdown > 0 && wallet.forecast > wallet.realized && wallet.held == 0;
        }
        Research r = new Research();
        r.startPaper(558, 12345);
        assert r.paper().contains("12345");
        r.tickPaper(java.util.Map.of(), true, now);
        assert r.paper().contains("Running");
        r.stopPaper();
        assert r.paper().contains("Stopped");
    }
}
