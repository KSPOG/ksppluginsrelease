package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.components.LineComponent;
import net.runelite.client.ui.overlay.components.TitleComponent;

import javax.inject.Inject;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.time.Duration;
import java.time.Instant;

public class KspF2pGatheringProfitOverlay extends OverlayPanel
{
    private final KspF2pGatheringProfitPlugin plugin;

    @Inject
    public KspF2pGatheringProfitOverlay(KspF2pGatheringProfitPlugin plugin)
    {
        super(plugin);
        this.plugin = plugin;
        setPosition(OverlayPosition.TOP_LEFT);
        setNaughty();
    }

    @Override
    public Dimension render(Graphics2D graphics)
    {
        KspF2pGatheringProfitScript script = plugin.getScript();
        if (script == null)
        {
            return super.render(graphics);
        }

        panelComponent.setPreferredSize(new Dimension(
                script.isCombatMode() || script.isProcessingMode() ? 320 : 260, 0));
        panelComponent.getChildren().add(TitleComponent.builder()
                .text("KSP F2P Gathering Profit v" + KspF2pGatheringProfitPlugin.VERSION)
                .build());
        panelComponent.getChildren().add(LineComponent.builder().left("Skill").right(script.getActiveSkill()).build());
        panelComponent.getChildren().add(LineComponent.builder().left("Status").right(script.getStatus()).build());
        panelComponent.getChildren().add(LineComponent.builder()
                .left("GE").right(script.getGeStatus()).build());
        if (script.getGeSpent() > 0 || script.getGeReceived() > 0)
        {
            panelComponent.getChildren().add(LineComponent.builder()
                    .left("GE spend (est)").right(String.format("%,d", script.getGeSpent())).build());
            panelComponent.getChildren().add(LineComponent.builder()
                    .left("GE sales (est)").right(String.format("%,d", script.getGeReceived())).build());
        }
        panelComponent.getChildren().add(LineComponent.builder().left("Method").right(script.getMethodName()).build());
        panelComponent.getChildren().add(LineComponent.builder()
                .left(script.isCombatMode() ? "Guide GP/h*" : script.isProcessingMode() ? "Projected margin/h*" : "Est GP/h")
                .right(script.isCombatMode() && script.getGpHour() == 0 ? "-" : String.format("%,d", script.getGpHour())).build());
        if (!script.isProcessingMode())
            panelComponent.getChildren().add(LineComponent.builder()
                    .left(script.isCombatMode() ? "Loot GP/h**" : "Measured GP/h")
                    .right(String.format("%,d", script.getRealGpHour())).build());
        if (script.isProcessingMode())
        {
            panelComponent.getChildren().add(LineComponent.builder()
                    .left("Gross output value").right(String.format("%,d", script.getCombatLootGp())).build());
            panelComponent.getChildren().add(LineComponent.builder()
                    .left("Realized margin**").right(String.format("%,d", script.getProcessingMargin())).build());
        }
        if (script.isCombatMode())
        {
            panelComponent.getChildren().add(LineComponent.builder()
                    .left("Loot value").right(String.format("%,d", script.getCombatLootGp())).build());
            panelComponent.getChildren().add(LineComponent.builder()
                    .left("Gear").right(script.getGearHint()).build());
        }
        panelComponent.getChildren().add(LineComponent.builder().left("Location").right(script.getLocation()).build());
        if (!script.isCombatMode() && !script.isProcessingMode())
        {
            panelComponent.getChildren().add(LineComponent.builder().left("World hops").right(Integer.toString(script.getHops())).build());
            panelComponent.getChildren().add(LineComponent.builder().left("Escape").right(script.getEscape().name()).build());
        }
        if (!script.isCombatMode() && !script.isProcessingMode())
            panelComponent.getChildren().add(LineComponent.builder().left("Est XP/h").right(String.format("%,d", script.getXpHour())).build());
        panelComponent.getChildren().add(LineComponent.builder().left("Actual XP/h").right(String.format("%,d", script.getActualXpHour())).build());
        panelComponent.getChildren().add(LineComponent.builder().left("XP gained").right(String.format("%,d", script.getXpGained())).build());
        panelComponent.getChildren().add(LineComponent.builder()
                .left(script.isCombatMode() ? "Items looted" : script.isProcessingMode() ? "Items made" : "Failures")
                .right(Integer.toString(script.isCombatMode() || script.isProcessingMode() ? script.getGathered() : script.getFailures())).build());
        if (script.isCombatMode())
        {
            panelComponent.getChildren().add(LineComponent.builder().left("Failures")
                    .right(Integer.toString(script.getFailures())).build());
            panelComponent.getChildren().add(LineComponent.builder().left("*Guide / **Gross loot").right("Not net profit").build());
        }
        if (script.isProcessingMode())
            panelComponent.getChildren().add(LineComponent.builder()
                    .left("*Price estimate").right("**Before travel").build());

        Instant started = plugin.getStarted();
        if (started != null)
        {
            long seconds = Duration.between(started, Instant.now()).getSeconds();
            panelComponent.getChildren().add(LineComponent.builder()
                    .left("Runtime")
                    .right(String.format("%02d:%02d:%02d", seconds / 3600, (seconds % 3600) / 60, seconds % 60))
                    .build());
        }

        return super.render(graphics);
    }
}
