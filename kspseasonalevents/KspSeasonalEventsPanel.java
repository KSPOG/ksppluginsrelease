package net.runelite.client.plugins.microbot.kspseasonalevents;

import net.runelite.client.ui.PluginPanel;
import net.runelite.client.ui.ColorScheme;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JComboBox;
import javax.swing.SwingConstants;
import javax.swing.Timer;
import java.awt.Font;
import java.awt.Color;
import java.awt.GridLayout;

final class KspSeasonalEventsPanel extends PluginPanel {
    private final KspSeasonalEventsPlugin plugin;
    private final KspHalloween2026Script script;
    private final KspChristmas2026Script christmas;
    private final JComboBox<KspSeasonalEvent> events = new JComboBox<>(KspSeasonalEvent.values());
    private final JComboBox<KspChristmas2026Step> checkpoint = new JComboBox<>(KspChristmas2026Step.values());
    private final JButton confirm = new JButton("Confirm objective completed");
    private final JLabel warning = new JLabel("", SwingConstants.CENTER);
    private final JLabel checkpointLabel = new JLabel("Christmas restart checkpoint", SwingConstants.CENTER);
    private boolean updatingSelection;
    private final JButton start = new JButton("Start");
    private final JButton pause = new JButton("Pause");
    private final JButton stop = new JButton("Stop");
    private final JButton reset = new JButton("Reset progress");
    private final JButton stateCheck = new JButton("Recheck state with Angel / Henja");
    private final JLabel state = new JLabel("", SwingConstants.CENTER);
    private final Timer timer;

    KspSeasonalEventsPanel(KspSeasonalEventsPlugin plugin,
                            KspHalloween2026Script script, KspChristmas2026Script christmas) {
        this.plugin = plugin;
        this.script = script;
        this.christmas = christmas;
        JLabel title = new JLabel("KSP Seasonal Events", SwingConstants.CENTER);
        title.setFont(title.getFont().deriveFont(Font.BOLD, 15f));
        title.setForeground(Color.WHITE);
        add(title);
        events.setSelectedItem(plugin.selectedEvent());
        add(events);
        add(checkpointLabel);
        checkpoint.setPrototypeDisplayValue(KspChristmas2026Step.GET_DUST);
        add(checkpoint);
        events.addActionListener(e -> {
            if (!updatingSelection) plugin.selectEvent((KspSeasonalEvent) events.getSelectedItem());
            update();
        });
        JPanel buttons = new JPanel(new GridLayout(1, 3, 5, 0));
        buttons.setBackground(ColorScheme.DARK_GRAY_COLOR);
        buttons.add(start);
        buttons.add(pause);
        buttons.add(stop);
        add(buttons);
        add(reset);
        reset.addActionListener(e -> {
            if (plugin.selectedEvent() == KspSeasonalEvent.CHRISTMAS)
                checkpoint.setSelectedItem(KspChristmas2026Step.INTRO);
            else script.resetProgress();
            update();
        });
        add(confirm);
        confirm.setToolTipText("Only confirm after verifying this objective in the game");
        confirm.addActionListener(e -> { christmas.confirmStep(); update(); });
        add(stateCheck);
        stateCheck.setToolTipText(
                "Ask Angel/Henja to resolve the current event objective from dialogue");
        stateCheck.addActionListener(e -> {
            script.requestStarterStateCheck();
            update();
        });
        state.setForeground(Color.LIGHT_GRAY);
        add(state);
        warning.setText("<html><center>Halloween event walkthrough.<br>"
                + "Unrecognised quest interfaces pause<br>for review instead of random clicks.</center></html>");
        warning.setForeground(new Color(245, 182, 103));
        add(warning);
        start.addActionListener(e -> { plugin.startEvent((KspChristmas2026Step) checkpoint.getSelectedItem()); update(); });
        pause.addActionListener(e -> { plugin.togglePause(); update(); });
        stop.addActionListener(e -> { plugin.stopEvent(); update(); });
        timer = new Timer(700, e -> update());
        timer.start();
        update();
    }

    private void update() {
        boolean running = script.isActive() || christmas.isActive();
        boolean isChristmas = christmas.isActive() || (!script.isActive()
                && plugin.selectedEvent() == KspSeasonalEvent.CHRISTMAS);
        events.setEnabled(!running);
        KspSeasonalEvent shown = isChristmas ? KspSeasonalEvent.CHRISTMAS : KspSeasonalEvent.HALLOWEEN;
        if (events.getSelectedItem() != shown) {
            updatingSelection = true;
            events.setSelectedItem(shown);
            updatingSelection = false;
        }
        checkpointLabel.setVisible(isChristmas);
        checkpoint.setVisible(isChristmas);
        checkpoint.setEnabled(!running);
        confirm.setVisible(isChristmas);
        confirm.setEnabled(christmas.isActive() && christmas.isReview()
                && christmas.getStep().allowsManualConfirmation());
        stateCheck.setVisible(!isChristmas);
        start.setEnabled(!running);
        stop.setEnabled(running);
        pause.setEnabled(running);
        reset.setEnabled(!running);
        stateCheck.setEnabled(script.canRequestStarterStateCheck());
        pause.setText((isChristmas ? christmas.isPaused() : script.isPaused()) ? "Resume" : "Pause");
        if (isChristmas) {
            if (christmas.isActive()) checkpoint.setSelectedItem(christmas.getStep());
            KspChristmas2026Step current = (KspChristmas2026Step) checkpoint.getSelectedItem();
            state.setText("<html><center>" + (current == null ? "" : current.toString())
                    + "<br>" + christmas.getStatus() + "</center></html>");
            warning.setText("<html><center>Christmas 2026: JOLLY lock.<br>"
                    + "Confirm only objectives completed in-game.<br>"
                    + "Choose the current checkpoint to resume.</center></html>");
            return;
        }
        warning.setText("<html><center>Halloween event walkthrough.<br>"
                + "Unrecognised quest interfaces pause<br>for review instead of random clicks.</center></html>");
        state.setText("<html><center>" + script.getStage() + "<br>"
                + "Lanterns: " + script.getLanternCount() + "/8 | Adults: "
                + script.getAdultsGiven() + "/5<br>"
                + "Child scares verified: " + script.getChildSpookAttempts()
                + "/" + script.getChildSpookCheckpoint()
                + " | Objective: "
                + (script.isChildObjectiveConfirmed() ? "Confirmed" : "Not verified")
                + "<br>" + script.getStatus() + "</center></html>");
    }

    void dispose() { timer.stop(); }
}
