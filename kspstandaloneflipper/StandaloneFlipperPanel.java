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
    private final JTextArea recentActivity;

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
        activity = section("LIVE STATUS");
        accounting = section("CAPITAL AND PERFORMANCE");
        positions = section("OFFERS AND RECOVERY");
        diagnostics = section("MARKET & DIAGNOSTICS");
        recentActivity = section("RECENT ACTIVITY");
        JButton advanced = new JButton("Open Advanced Dashboard");
        advanced.setAlignmentX(LEFT_ALIGNMENT);
        advanced.setMaximumSize(new Dimension(Integer.MAX_VALUE, 32));
        advanced.addActionListener(event -> openDashboard.run());
        add(Box.createVerticalStrut(8));
        add(advanced);
        add(Box.createVerticalStrut(8));
        JLabel priceSources = new JLabel("PRICE REFERENCES");
        priceSources.setForeground(ACCENT);
        priceSources.setAlignmentX(LEFT_ALIGNMENT);
        add(priceSources);
        JButton copilot = new JButton("Flipping Copilot live prices");
        copilot.setAlignmentX(LEFT_ALIGNMENT);
        copilot.setMaximumSize(new Dimension(Integer.MAX_VALUE, 32));
        copilot.setToolTipText("Open the public price reference. Select Price Source in Trading & Market Filters to use Copilot prices.");
        copilot.addActionListener(event -> {
            try {
                if (!java.awt.Desktop.isDesktopSupported()
                        || !java.awt.Desktop.getDesktop().isSupported(java.awt.Desktop.Action.BROWSE))
                    throw new UnsupportedOperationException("Browser unavailable");
                java.awt.Desktop.getDesktop().browse(java.net.URI.create("https://flippingcopilot.com/live-prices"));
            } catch (java.io.IOException | RuntimeException failure) {
                javax.swing.JOptionPane.showMessageDialog(this,
                        "Open https://flippingcopilot.com/live-prices in your browser.",
                        "Flipping Copilot", javax.swing.JOptionPane.INFORMATION_MESSAGE);
            }
        });
        add(copilot);
        add(Box.createVerticalGlue());
        refresh = new Timer(1000, event -> update());
        refresh.setCoalesce(true);
        update();
    }

    private JTextArea section(String heading) {
        JPanel section = new JPanel();
        section.setLayout(new BoxLayout(section, BoxLayout.Y_AXIS));
        section.setAlignmentX(LEFT_ALIGNMENT);
        section.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, new Color(65, 65, 65)), BorderFactory.createEmptyBorder(10, 4, 8, 4)));
        JLabel label = new JLabel(heading);
        label.setForeground(ACCENT);
        label.setFont(label.getFont().deriveFont(Font.BOLD));
        label.setAlignmentX(LEFT_ALIGNMENT);
        javax.swing.JToggleButton disclosure = new javax.swing.JToggleButton(heading, true);
        disclosure.setForeground(ACCENT);
        disclosure.setFont(label.getFont());
        disclosure.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        disclosure.setAlignmentX(LEFT_ALIGNMENT);
        disclosure.setMaximumSize(new Dimension(Integer.MAX_VALUE, 28));
        disclosure.setToolTipText("Expand or collapse " + heading.toLowerCase(Locale.ROOT));
        section.add(disclosure);
        JTextArea area = new JTextArea(2, 18);
        configurePassiveText(area);
        area.setEditable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setOpaque(false);
        area.setFont(label.getFont().deriveFont(Font.PLAIN));
        area.setForeground(javax.swing.UIManager.getColor("Label.foreground"));
        area.setBorder(BorderFactory.createEmptyBorder(5, 0, 0, 0));
        area.setAlignmentX(LEFT_ALIGNMENT);
        section.add(area);
        disclosure.addActionListener(event -> {
            boolean expanded = disclosure.isSelected();
            area.setVisible(expanded);
            disclosure.getAccessibleContext().setAccessibleDescription(expanded ? "Expanded" : "Collapsed");
            section.revalidate();
            section.repaint();
        });
        disclosure.getAccessibleContext().setAccessibleDescription("Expanded");
        add(section);
        return area;
    }

    void start() { refresh.start(); }

    void stop() { refresh.stop(); }

    private void update() {
        PresentationSnapshot data = script.presentation();
        boolean verified = data.verified;
        set(activity, "Runtime: " + data.runtime() + "\nMode: " + (script.executionEnabled() ? "Automatic" : "Scan only") + "\n" + data.status);
        StringBuilder finances = new StringBuilder();
        finances.append("Inventory: ").append(data.gp(data.coins));
        finances.append("\nAvailable to trade: ").append(data.gp(data.capital));
        finances.append("\nCommitted: ").append(data.gp(data.committed));
        if (script.showSession()) {
            finances.append("\nSession realized: ").append(data.gp(data.sessionNet));
            finances.append("\nProfit/hour: ").append(data.gp(data.profitPerHour));
            finances.append("\nSession flips: ").append(data.count(data.sessionCount));
        }
        if (script.showLifetime()) {
            finances.append("\nLifetime realized: ").append(data.gp(data.lifetimeNet));
            finances.append("\nLifetime flips: ").append(data.count(data.lifetimeCount));
        }
        finances.append("\nManaged exposure: ").append(data.managedExposure < 0 ? PresentationSnapshot.UNAVAILABLE : data.gp(data.managedExposure));
        finances.append("\nUnresolved value: ").append(data.unresolved < 0 ? PresentationSnapshot.UNAVAILABLE : data.gp(data.unresolved));
        finances.append("\nCapital utilization: ").append(data.utilization);
        RecoverySnapshot recovery = data.recovery;
        finances.append("\nRecovery cost: ").append(RecoverySnapshot.gp(recovery.verified ? recovery.cost : null));
        finances.append("\nRecovery net value: ").append(RecoverySnapshot.gp(recovery.estimatedNetValue));
        finances.append("\nRecovery unrealized P/L: ").append(RecoverySnapshot.gp(recovery.unrealized));
        finances.append("\nValuation coverage: ").append(recovery.coverage());
        set(accounting, finances.toString());
        StringBuilder rows = new StringBuilder();
        rows.append("Occupied / free: ").append(data.slots());
        rows.append("\nRecovery holds: ").append(data.recoveryHolds());
        for (String position : data.positions) rows.append("\n\n").append(position);
        set(positions, rows.toString());
        long age = data.marketAge;
        String blocker = data.blocker;
        set(diagnostics, "Client: " + (verified ? "Snapshot available" : data.status)
                + "\nMarket: " + data.marketStatus
                + "\nQuote age: " + (age < 0 ? "Unavailable" : age + "s")
                + "\nJournal: " + (verified ? data.journalStatus : "Unavailable")
                + "\nRecovery: " + (verified ? data.recoveryStatus : "Unavailable")
                + "\nBlocker: " + (!verified ? "Awaiting verified account data" : blocker.isEmpty() ? "None reported" : blocker));
        java.util.List<String> events = ActivityLog.recent(8);
        set(recentActivity, events.isEmpty() ? "No activity recorded yet" : String.join("\n", events));
    }

    // These text areas sit inside RuneLite's shared sidebar viewport. Document
    // refreshes must not scroll that viewport to the caret of each section.
    static void configurePassiveText(JTextArea area) {
        javax.swing.text.DefaultCaret caret = new javax.swing.text.DefaultCaret();
        caret.setUpdatePolicy(javax.swing.text.DefaultCaret.NEVER_UPDATE);
        area.setCaret(caret);
    }

    static void set(JTextArea target, String value) {
        if (value.equals(target.getText())) return;
        target.setText(value);
        // No caret repositioning or viewport writes during periodic updates.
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
