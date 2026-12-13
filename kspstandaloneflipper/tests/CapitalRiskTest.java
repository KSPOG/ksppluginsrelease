package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.RiskModelTest.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ResearchSignalTest.*;

public final class CapitalRiskTest {
    static final StandaloneFlipperConfig AUTO = new StandaloneFlipperConfig() {
        public boolean adaptiveMarketRisk() { return true; }
    };
    static AdaptivePolicy policyFor(RiskModel model, SlotBook book, int coins) {
        return new AdaptivePolicy(AUTO, book, coins, RANKING, NOW + STEP, model);
    }

    public static void main(String[] args) {
        var normal = sample(RiskModel.EMPTY, NOW, 1000, 6000);
        var drop = sample(normal, NOW+STEP, 1000, 3000);
        var crash = sample(normal, NOW+STEP, 800, 6000);
        var q = item(42, NOW+STEP, 1000, 6000);
        assert policyFor(drop, SlotBook.EMPTY, 1000000).rules(q).allocation == POLICY.rules(q).allocation/2;
        assert policyFor(crash, SlotBook.EMPTY, 1000000).rules(q).allocation == 0;
        var t = new Trade(42, "Item 42", 500, 1000, 1100, 0);
        t.phase = Trade.Phase.BUYING;
        var book = new SlotBook(List.of(t));
        var guarded = policyFor(crash, book, 500000);
        assert guarded.protection.moderate == 150000 && guarded.protection.severe == 200000;
        assert guarded.protection.allowance == 180000 && guarded.cash == 0;
        assert policyFor(normal, book, 500000).cash == 400000;
        t.phase = Trade.Phase.REVIEW;
        assert policyFor(crash, new SlotBook(List.of(t)), 500000).cash == 0;
        t.phase = Trade.Phase.SELLING;
        t.purchased = 500;
        t.sold = 250;
        t.cost = t.proceeds = 500000;
        var partial = policyFor(crash, new SlotBook(List.of(t)), 750000);
        assert partial.protection.severe == 100000;
        assert partial.total == 750000 && partial.protection.allowance == 135000;
        assert partial.cash == 175000;
        var broad = RiskModel.EMPTY.observe(batch(NOW, 0), NOW).observe(batch(NOW+STEP, 8), NOW+STEP);
        assert policyFor(broad, SlotBook.EMPTY, Integer.MAX_VALUE).cash == 0;
        var manual = new StandaloneFlipperConfig() {
            public boolean manualCapital() { return true; }
            public int budget() { return 200000; }
            public int itemCap() { return 50000; }
            public int reserve() { return 17000; }
        };
        var user = new AdaptivePolicy(manual, SlotBook.EMPTY, 100000, RANKING, NOW, broad);
        var existing = new AdaptivePolicy(manual, SlotBook.EMPTY, 100000, RANKING, NOW);
        assert user.cash == 83000 && user.budget == 200000 && user.cap == 50000;
        var member = item(1, NOW, 1000, 6000);
        assert user.rules(member).allocation == existing.rules(member).allocation;
        assert policyFor(normal, SlotBook.EMPTY, Integer.MAX_VALUE).cash > 0;
    }
}
