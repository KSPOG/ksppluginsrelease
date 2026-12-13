package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.Locale;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.Timer;
import net.runelite.client.ui.PluginPanel;

/** Read-only runtime overview. All component updates belong to the Swing EDT. */
final class StandaloneFlipperPanel extends PluginPanel {
    private static final Color ACCENT = new Color(184, 247, 4);
    private final StandaloneFlipperScript script;
    private final Timer refresh;
    private final JTextArea activity;
    private final JTextArea accounting;
    private final JTextArea positions;
    private final JTextArea diagnostics;

    StandaloneFlipperPanel(StandaloneFlipperScript script, Runnable openDashboard) {
        this.script = script;
        setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
        setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        JLabel title = new JLabel("KSP Standalone GE Flipper");
        title.setForeground(ACCENT);
        title.setFont(title.getFont().deriveFont(Font.BOLD));
        title.setAlignmentX(LEFT_ALIGNMENT);
        add(title);
        add(Box.createVerticalStrut(4));
        JLabel version = new JLabel("v" + StandaloneFlipperPlugin.VERSION);
        version.setAlignmentX(LEFT_ALIGNMENT);
        add(version);
        activity = section("ACTIVITY");
        accounting = section("CAPITAL & PROFIT");
        positions = section("MANAGED POSITIONS");
        diagnostics = section("MARKET & DIAGNOSTICS");
        JButton advanced = new JButton("Open Advanced Dashboard");
        advanced.setAlignmentX(LEFT_ALIGNMENT);
        advanced.setMaximumSize(new Dimension(Integer.MAX_VALUE, 32));
        advanced.addActionListener(event -> openDashboard.run());
        add(Box.createVerticalStrut(8));
        add(advanced);
        add(Box.createVerticalGlue());
        refresh = new Timer(1000, event -> update());
        refresh.setCoalesce(true);
        update();
    }

    private JTextArea section(String heading) {
        JPanel section = new JPanel();
        section.setLayout(new BoxLayout(section, BoxLayout.Y_AXIS));
        section.setAlignmentX(LEFT_ALIGNMENT);
        section.setBorder(BorderFactory.createEmptyBorder(10, 0, 4, 0));
        JLabel label = new JLabel(heading);
        label.setForeground(ACCENT);
        label.setFont(label.getFont().deriveFont(Font.BOLD));
        label.setAlignmentX(LEFT_ALIGNMENT);
        section.add(label);
        JTextArea area = new JTextArea(2, 18);
        area.setEditable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setOpaque(false);
        area.setFont(label.getFont().deriveFont(Font.PLAIN));
        area.setForeground(javax.swing.UIManager.getColor("Label.foreground"));
        area.setBorder(BorderFactory.createEmptyBorder(5, 0, 0, 0));
        area.setAlignmentX(LEFT_ALIGNMENT);
        section.add(area);
        add(section);
        return area;
    }

    void start() { refresh.start(); }

    void stop() { refresh.stop(); }

    private void update() {
        long seconds = script.runtimeSeconds();
        int coins = script.availableCoins();
        SlotBook book = script.book;
        History.Stats session = script.session;
        History.Stats lifetime = script.lifetime;
        boolean verified = coins >= 0 && script.presentationVerified();
        set(activity, "Runtime: " + String.format(Locale.ROOT, "%02d:%02d:%02d", seconds / 3600,
                seconds / 60 % 60, seconds % 60) + "\nMode: "
                + (script.executionEnabled() ? "Automatic" : "Scan only") + "\n" + script.presentationStatus());
        StringBuilder finances = new StringBuilder();
        finances.append("Inventory: ").append(verified ? gp(coins) : "Unavailable");
        finances.append("\nAvailable to trade: ").append(verified ? gp(script.capital()) : "Unavailable");
        finances.append("\nCommitted: ").append(verified ? gp(book.reserved) : "Unavailable");
        if (script.showSession()) {
            finances.append("\nSession realized: ").append(verified ? gp(session.net) : "Unavailable");
            finances.append("\nProfit/hour: ").append(verified ? gp(session.perHour(seconds)) : "Unavailable");
        }
        if (script.showLifetime())
            finances.append("\nLifetime realized: ").append(verified ? gp(lifetime.net) : "Unavailable");
        set(accounting, finances.toString());
        StringBuilder rows = new StringBuilder();
        rows.append("Occupied / free: ").append(verified ? script.occupiedSlots() + " / " + script.freeSlots() : "Unavailable");
        rows.append("\nRecovery holds: ").append(verified ? Integer.toString(book.parked()) : "Unavailable");
        if (verified) {
            for (Trade trade : book.open) {
                rows.append("\n\n").append(trade.name).append(" - ")
                        .append(trade.recoveryHold() ? "HOLD" : trade.phase.name())
                        .append("\nRequested / bought / sold: ").append(trade.requested)
                        .append(" / ").append(trade.purchased).append(" / ").append(trade.sold);
            }
        }
        set(positions, rows.toString());
        long age = script.marketAgeSeconds();
        String blocker = script.entryBlocker();
        set(diagnostics, "Client: " + (verified ? "Snapshot available" : script.presentationStatus())
                + "\nMarket: " + script.marketStatus()
                + "\nQuote age: " + (age < 0 ? "Unavailable" : age + "s")
                + "\nJournal: " + (verified ? script.journalStatus() : "Unavailable")
                + "\nRecovery: " + (verified ? script.recoveryStatus() : "Unavailable")
                + "\nBlocker: " + (!verified ? "Awaiting verified account data" : blocker.isEmpty() ? "None reported" : blocker));
    }

    private static void set(JTextArea target, String value) {
        if (!value.equals(target.getText())) {
            target.setText(value);
            target.setCaretPosition(0);
        }
    }

    private static String gp(long value) {
        return String.format(Locale.US, "%,d GP", value);
    }

    static BufferedImage icon() {
        BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        try {
            g.setColor(ACCENT);
            g.fillRect(2, 10, 3, 5);
            g.fillRect(7, 6, 3, 9);
            g.fillRect(12, 2, 3, 13);
        } finally {
            g.dispose();
        }
        return image;
    }
}
