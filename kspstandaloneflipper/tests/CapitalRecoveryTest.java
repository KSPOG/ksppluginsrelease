package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.nio.file.Files;
import java.util.List;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.RiskModelTest.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ResearchSignalTest.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.CapitalRiskTest.policyFor;

public final class CapitalRecoveryTest {
    public static void main(String[] args) throws Exception {
        var sale = FireRuneCapitalTest.sale(NOW);
        var book = new SlotBook(List.of(sale));
        var normal = policyFor(RiskModel.EMPTY, book, 450762);
        assert normal.total == 469052 && normal.reserve == 46906;
        assert normal.cash == 403856 && book.reserved == 18290 && sale.outstanding() == 2158;
        var pending = policyFor(RiskModel.PENDING, book, 450762);
        assert pending.cash == 0 && pending.budget == 0 && pending.exposurePercent == 0;
        assert pending.capitalReason().equals("Awaiting verified market risk evidence");
        assert pending.ceilingSource().contains("observed=pending applied=0%");
        assert RiskModel.PENDING.forWorld(false) == RiskModel.PENDING;
        assert RiskModel.PENDING.forWorld(true) == RiskModel.PENDING;
        assert book.reserved == 18290 && sale.outstanding() == 2158;
        var disabled = new StandaloneFlipperConfig() {
            public boolean adaptiveMarketRisk() { return false; }
        };
        var unrestricted = new AdaptivePolicy(disabled, book, 450762, RANKING, NOW, RiskModel.PENDING);
        var baseline = new AdaptivePolicy(disabled, book, 450762, RANKING, NOW, RiskModel.EMPTY);
        assert unrestricted.cash == baseline.cash && unrestricted.budget == baseline.budget;
        assert unrestricted.ceilingSource().contains("observed=pending applied=off");
        // Missing initial evidence must not authorize automatic bank funding,
        // even when optional adaptive market restrictions are disabled.
        assert baseline.fundingRiskBlocked(true);
        assert unrestricted.fundingRiskBlocked(true);
        assert !baseline.fundingRiskBlocked(false);
        assert !unrestricted.fundingRiskBlocked(false);
        assert pending.fundingRiskBlocked(true);
        assert pending.fundingRiskBlocked(false);
        assert normal.fundingRiskBlocked(true);
        assert !normal.fundingRiskBlocked(false);
        var verified = new RiskModel(java.util.Map.of(), RiskModel.Gate.OPEN, NOW / 1000, "Verified");
        var verifiedPolicy = new AdaptivePolicy(disabled, book, 450762, RANKING, NOW, verified);
        assert !verifiedPolicy.fundingRiskBlocked(true);
        assert !policyFor(verified, book, 450762).fundingRiskBlocked(true);
        var path = Files.createTempDirectory("staggered-risk");
        RiskStore.update(path, batch(NOW, 0), NOW, false);
        var paused = RiskStore.update(path, batch(NOW + STEP, 20), NOW + STEP, false);
        assert policyFor(paused, book, 450762).cash == 0;
        // The two groups refresh a minute apart. Neither alone can authorize a step.
        for (int minute = 1; minute <= 16; minute++) {
            long now = NOW + STEP + minute * 60000L;
            var quotes = batch(now, 0);
            if (minute % 5 == 0) for (int id = 11; id <= 20; id++)
                quotes.set(id - 1, item(id, now - 60000, 1000, 6000));
            var risk = RiskStore.update(path, quotes, now, false);
            var p = policyFor(risk, book, 450762);
            if (minute < 16) {
                assert p.cash == 0 && p.capitalReason().contains("Market pause");
                assert risk.market.clean == (minute - 1) / 5;
            } else {
                assert risk.market.percent == 25 && p.cash == 87246 : p.cash;
                assert risk.percent(1) == 25;
                assert risk.observe(quotes, now + STEP).market.clean == 0;
                assert risk.observe(batch(now + STEP, 20), now + STEP).market.percent == 0;
            }
        }
        var manual = new StandaloneFlipperConfig() {
            public boolean manualCapital() { return true; }
            public int budget() { return 18290; }
        };
        var capped = new AdaptivePolicy(manual, book, 450762, RANKING, NOW);
        assert capped.cash == 0 && capped.capitalReason().contains("Exposure");
        assert policyFor(RiskModel.EMPTY, SlotBook.EMPTY, 1).capitalReason().contains("reserve");
    }
}
