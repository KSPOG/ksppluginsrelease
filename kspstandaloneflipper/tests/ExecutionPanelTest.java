package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import javax.swing.SwingUtilities;
import java.util.List;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ExecutionReceiptTest.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ResearchSignalTest.NOW;

public final class ExecutionPanelTest {
    public static void main(String[] args) throws Exception {
        ResearchPanel[] ui = new ResearchPanel[1];
        SwingUtilities.invokeAndWait(() -> ui[0] = new ResearchPanel());
        var t = order(EMPTY, 100);
        t.phase = Trade.Phase.BUYING;
        var m = new ExecutionModel(batch(75, 8, 0), NOW);
        ui[0].publishExecution(m, NOW, ExecutionModel.active(List.of(t)));
        SwingUtilities.invokeAndWait(() -> {
            String text = ui[0].executionText.getText();
            assert text.contains("Example") && text.contains("Rollback") && text.contains("Brier");
            assert !ui[0].executionText.isEditable();
            ui[0].publishExecution(EMPTY, NOW, "");
            ui[0].close();
        });
        SwingUtilities.invokeAndWait(() -> { assert ui[0].executionText.getText().contains("Rollback"); });
    }
}
