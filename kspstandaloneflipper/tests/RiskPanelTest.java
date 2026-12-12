package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import javax.swing.SwingUtilities;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.RiskModelTest.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ResearchSignalTest.NOW;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.CapitalRiskTest.policyFor;

public final class RiskPanelTest {
    public static void main(String[] args) throws Exception {
        ResearchPanel[] ui = new ResearchPanel[1];
        SwingUtilities.invokeAndWait(() -> ui[0] = new ResearchPanel());
        var model = sample(sample(RiskModel.EMPTY, NOW, 1000, 6000), NOW + STEP, 1000, 500);
        ui[0].publishRisk(policyFor(model, SlotBook.EMPTY, 100000), SlotBook.EMPTY, NOW + STEP);
        SwingUtilities.invokeAndWait(() -> {
            String text = ui[0].riskText.getText();
            assert text.contains("Liquidity collapse") && text.contains("18000 GP") && text.contains("#42");
            assert !ui[0].riskText.isEditable();
            ui[0].publishRisk(policyFor(RiskModel.EMPTY, SlotBook.EMPTY, 0), SlotBook.EMPTY, NOW + 2 * STEP);
            ui[0].close();
        });
        SwingUtilities.invokeAndWait(() -> { assert ui[0].riskText.getText().contains("#42"); });
    }
}
