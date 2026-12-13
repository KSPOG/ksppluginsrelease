package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.Map;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.OpportunityReplayTest.*;

public final class ScannerRiskTest {
    public static void main(String[] args) throws Exception {
        var c = new IntelligenceTest.Settings();
        var pause = new RiskModel(Map.of(), new RiskModel.Gate(0, 0, NOW), NOW, "Market pause");
        var quotes = Map.of(43, SecondaryScanTest.near(43, 1200, 0, 0));
        c.mask = 17;
        var stopped = scan(c, quotes, 3, pause, new Research());
        assert stopped.best() == null && !stopped.filters.contains("Secondary");
        c.mask = 1;
        var normal = scan(c, quotes, 3, pause, new Research());
        assert normal.best() != null && normal.filters.contains("Secondary");
        var restricted = scan(c, Map.of(43, item(43, true, 150, 50000, 0)), 3, pause, new Research());
        assert restricted.best() == null && restricted.filters.contains("MEMBERS=1");
        var manual = new StandaloneFlipperConfig() {
            @Override public boolean manualCapital() { return true; }
            @Override public int budget() { return 4910; }
        };
        var spent = scan(manual, quotes, 3, HALF, new Research());
        assert spent.best() == null && !spent.filters.contains("Secondary");
    }
}
