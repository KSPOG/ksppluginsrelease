package net.runelite.client.plugins.microbot.kspstandaloneflipper;
import com.google.inject.Inject;
import java.awt.Dimension;
import java.awt.Graphics2D;
import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.components.TitleComponent;
import net.runelite.client.ui.overlay.components.LineComponent;
final class StandaloneFlipperOverlay extends OverlayPanel {
    private final StandaloneFlipperScript script;
    @Inject StandaloneFlipperOverlay(StandaloneFlipperPlugin plugin,StandaloneFlipperScript script){super(plugin);this.script=script;setPosition(OverlayPosition.TOP_LEFT);}
    @Override public Dimension render(Graphics2D graphics){
        panelComponent.getChildren().clear();
        panelComponent.getChildren().add(TitleComponent.builder().text("KSP Standalone GE Flipper").build());
        panelComponent.getChildren().add(LineComponent.builder().left("Status").right(script.status()).build());
        panelComponent.getChildren().add(LineComponent.builder().left("Candidate").right(script.recommendation()).build());
        panelComponent.getChildren().add(LineComponent.builder().left("Estimated net GP").right(Long.toString(script.expectedProfit())).build());
        return super.render(graphics);
    }
}
