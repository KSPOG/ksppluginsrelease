package net.runelite.client.plugins.microbot.kspseasonalevents;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import javax.inject.Inject;
import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.components.LineComponent;
import net.runelite.client.ui.overlay.components.TitleComponent;

public final class KspSeasonalEventsOverlay extends OverlayPanel {
    private final KspHalloween2026Script script;
    private final KspSeasonalEventsConfig config;
    private final KspChristmas2026Script christmas;

    @Inject
    KspSeasonalEventsOverlay(KspSeasonalEventsPlugin plugin,
                              KspHalloween2026Script script, KspSeasonalEventsConfig config,
                              KspChristmas2026Script christmas) {
        super(plugin);
        this.script = script;
        this.config = config;
        this.christmas = christmas;
        setPosition(OverlayPosition.TOP_LEFT);
    }

    @Override public Dimension render(Graphics2D graphics) {
        if (!config.showOverlay()) return null;
        if (christmas.isActive()) {
            panelComponent.getChildren().clear();
            panelComponent.setPreferredSize(new Dimension(270, 100));
            panelComponent.setBackgroundColor(new Color(17, 13, 22, 200));
            panelComponent.getChildren().add(TitleComponent.builder()
                    .text("KSP Seasonal Events - Christmas").color(Color.WHITE).build());
            panelComponent.getChildren().add(LineComponent.builder()
                    .left("Checkpoint").right((christmas.getStep().ordinal() + 1) + "/"
                            + KspChristmas2026Step.values().length).build());
            panelComponent.getChildren().add(LineComponent.builder()
                    .left("State").right(christmas.isReview() ? "Review required"
                            : christmas.isPaused() ? "Paused" : "Running").build());
            if (christmas.getStep() == KspChristmas2026Step.OPEN_PRESENTS)
                panelComponent.getChildren().add(LineComponent.builder()
                        .left("Lock code").right(KspChristmas2026Step.LOCK_CODE).build());
            return super.render(graphics);
        }
        if (!script.isActive()) return null;
        panelComponent.getChildren().clear();
        panelComponent.setPreferredSize(new Dimension(270, 143));
        panelComponent.setBackgroundColor(new Color(17, 13, 22, 200));
        panelComponent.getChildren().add(TitleComponent.builder()
                .text("KSP Seasonal Events").color(Color.WHITE).build());
        panelComponent.getChildren().add(LineComponent.builder()
                .left("Event").right("Halloween").build());
        panelComponent.getChildren().add(LineComponent.builder()
                .left("Stage").right(script.getStage().toString()).build());
        panelComponent.getChildren().add(LineComponent.builder()
                .left("Lanterns").right(script.getLanternCount() + "/8").build());
        panelComponent.getChildren().add(LineComponent.builder()
                .left("Child scares verified")
                .right(script.getChildSpookAttempts() + "/"
                        + script.getChildSpookCheckpoint()).build());
        panelComponent.getChildren().add(LineComponent.builder()
                .left("Child objective")
                .right(script.isChildObjectiveConfirmed() ? "Confirmed" : "Not verified").build());
        panelComponent.getChildren().add(LineComponent.builder()
                .left("Adults").right(script.getAdultsGiven() + "/5").build());
        return super.render(graphics);
    }
}
