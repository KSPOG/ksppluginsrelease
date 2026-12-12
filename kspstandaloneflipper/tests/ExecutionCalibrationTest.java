package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ExecutionReceiptTest.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ResearchSignalTest.NOW;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperConfig.Pricing.*;

public final class ExecutionCalibrationTest {
    public static void main(String[] args) {
        var data = batch(75, 7, 0);
        assert !new ExecutionModel(data, NOW).rollback(Q, BALANCED, 75, NOW);
        data.add(receipt(75, 3));
        var m = new ExecutionModel(data, NOW);
        assert m.rollback(Q, BALANCED, 75, NOW);
        assert !m.rollback(Q, AGGRESSIVE, 75, NOW) && !m.rollback(Q, BALANCED, 125, NOW);
        var predicted = m.predict(Q, true, BALANCED, false, 75, 10, 1000, NOW);
        assert predicted.samples == 8 && predicted.probabilityBps == 1667;
        assert m.report(NOW).contains("0.250") && m.report(NOW).contains("Rollback");
        assert m.report(NOW + ExecutionModel.WINDOW).contains("Waiting");
        var control = batch(100, 8, 8);
        control.addAll(batch(75, 8, 5));
        assert new ExecutionModel(control, NOW).rollback(Q, BALANCED, 75, NOW);
        var many = batch(125, 64, 64);
        var f = new ExecutionModel(many, NOW).predict(Q, true, BALANCED, false, 125, 10, 1000, NOW);
        assert f.samples == 32 && f.probabilityBps == 9444;
        assert predicted.probabilityBps == 1667;
    }
}
