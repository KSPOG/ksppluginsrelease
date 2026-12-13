package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.List;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.HoldRecoveryTest.*;

public final class RecoveryCapitalTest {
    public static void main(String[] args) {
        Trade first = held(), second = held();
        second.item = 554;
        second.name = "Fire rune";
        var book = new SlotBook(List.of(first, second));
        var ranking = new Ranking(List.of());
        var auto = new StandaloneFlipperConfig() {};
        var p = new AdaptivePolicy(auto, book, 450, ranking, NOW);
        // Both fills returned 588 GP against 1,000 GP purchases. Six units at 100 GP remain each.
        assert book.reserved == 824 && book.riskExposure == 1200;
        assert p.cash == 285 : "Expected 450 - 165 GP after reserve, got " + p.cash;
        assert p.total == 1650 && p.reserve == 165 && p.budget == 1485;
        assert p.protection.severe == 240;
        assert new AdaptivePolicy(auto, book, 0, ranking, NOW).cash == 0;
        var manual = new StandaloneFlipperConfig() {
            public boolean manualCapital() { return true; }
            public int reserve() { return 100; }
            public int budget() { return 1250; }
        };
        assert new AdaptivePolicy(manual, book, 450, ranking, NOW).cash == 50;
        assert book.available(450, 1200, 0) == 0;
        var caps = new Concentration.Remaining(new Concentration(0, 50), 2000, book);
        assert caps.cash("Earth rune") == 0;
        assert caps.cash("Iron ore") == 1000;
        first.beginSale(2, 150);
        var pending = new SlotBook(List.of(first, second));
        assert pending.riskExposure == 1200;
        assert new AdaptivePolicy(auto, pending, 450, ranking, NOW).cash == 285;
        first.dispatched = true;
        first.observe(new Trade.Offer(558, 2, 6, 2, 150, 300, "SELLING"));
        var live = new SlotBook(List.of(first, second));
        assert live.riskExposure == 1200;
        assert new AdaptivePolicy(auto, live, 450, ranking, NOW).cash == 285;
        assert first.proceeds == 588;
    }
}
