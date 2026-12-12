package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import net.runelite.client.ui.ClientUI;

import java.awt.Frame;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;

import javax.swing.SwingUtilities;

/** A temporary suffix owned only while the frame still shows our exact last write. */
final class SmartLogoutTitle {
    private static final String MARKER = " | KSP Flipper | ";
    private final Supplier<String> read;
    private final Consumer<String> write;
    private volatile Object pending;
    // Accessed only by the EDT.
    private String original, installed;
    private boolean yielded;

    SmartLogoutTitle() {
        this(
                () -> {
                    Frame frame = ClientUI.getFrame();
                    return frame == null ? null : frame.getTitle();
                },
                title -> ClientUI.getFrame().setTitle(title));
    }

    SmartLogoutTitle(Supplier<String> read, Consumer<String> write) {
        this.read = read;
        this.write = write;
    }

    static String reason(SlotBook positions) {
        int buys = 0, sells = 0;
        for (Trade t : positions.open) {
            if (t.phase == Trade.Phase.BUYING) buys++;
            if (t.phase == Trade.Phase.SELLING) sells++;
        }
        if (buys + sells == 0) return null;
        return "Waiting for "
                + (buys > 0 && sells > 0 ? "buy and sell" : buys > 0 ? "buy" : "sell")
                + " offers";
    }

    static String status(String reason, long deadline, long now) {
        if (reason == null) return "Logging back in...";
        long remaining = Math.max(0, deadline - now);
        long seconds = remaining / 1000 + (remaining % 1000 == 0 ? 0 : 1);
        return reason + String.format(Locale.ROOT, " | %02d:%02d", seconds / 60, seconds % 60);
    }

    void update(SessionPolicy.Rest rest, SlotBook positions) {
        String reason = null;
        if (rest.phase == SessionPolicy.Rest.Phase.OFFLINE) {
            reason = reason(positions);
            if (reason == null) {
                clear();
                return;
            }
        } else if (rest.phase != SessionPolicy.Rest.Phase.RETURNING) {
            clear();
            return;
        }
        String label = reason;
        long deadline = rest.deadline;
        Object token = new Object();
        pending = token;
        SwingUtilities.invokeLater(
                () -> {
                    if (pending != token || yielded) return;
                    String current = read.get();
                    if (current == null) return;
                    if (installed == null) {
                        if (current.contains(MARKER) || current.contains(" - KSP GE Flipper | ")) {
                            yielded = true;
                            return;
                        }
                        original = current;
                    } else if (!installed.equals(current)) {
                        yielded = true;
                        return;
                    }
                    String next =
                            original + MARKER + status(label, deadline, System.currentTimeMillis());
                    if (!next.equals(current)) {
                        installed = next;
                        write.accept(next);
                    }
                });
    }

    void clear() {
        if (pending == null) return;
        pending = null;
        Runnable restore =
                () -> {
                    if (!yielded && installed != null && installed.equals(read.get()))
                        write.accept(original);
                    installed = original = null;
                    yielded = false;
                };
        if (SwingUtilities.isEventDispatchThread()) restore.run();
        else SwingUtilities.invokeLater(restore);
    }
}
