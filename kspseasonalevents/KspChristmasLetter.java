package net.runelite.client.plugins.microbot.kspseasonalevents;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.Collections;
import net.runelite.api.Client;
import net.runelite.api.SpriteID;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.plugins.microbot.Microbot;

/** Recognises a document opened by Read and closes only that document's own widget. */
final class KspChristmasLetter {
    private static final long SETTLE_MS = 600L;
    private static final long RETRY_MS = 1_200L;
    private static final int MAX_CLOSE_ATTEMPTS = 3;

    // Generated RuneLite interface definitions for reusable letter/scroll readers.
    // Group 220 is confirmed by the player; other readers remain compatibility fallbacks.
    private static final int[][] READERS = {
            {InterfaceID.Letterscroll.ROOT_MODEL0, -1},
            {InterfaceID.Messagescroll.ROOT_MODEL0, InterfaceID.Messagescroll.MESSAGESCROLL_CLOSE_BUTTON},
            {InterfaceID.Messagescroll2.ROOT_MODEL1, InterfaceID.Messagescroll2.MESSAGESCROLL2_CLOSE},
            {InterfaceID.MessagescrollHandwriting.ROOT_MODEL0,
                    InterfaceID.MessagescrollHandwriting.MESSAGESCROLL_HANDWRITING_CLOSE_BUTTON},
            {InterfaceID.MessagescrollHandwriting2.ROOT_MODEL0,
                    InterfaceID.MessagescrollHandwriting2.MESSAGESCROLL_HANDWRITING_2_CLOSE},
            {InterfaceID.MessagescrollHandwriting3.ROOT_MODEL0,
                    InterfaceID.MessagescrollHandwriting3.MESSAGESCROLL_HANDWRITING_3_CLOSE},
            {InterfaceID.Longscroll.UNIVERSE, InterfaceID.Longscroll.CLOSE},
            {InterfaceID.Scroll.UNIVERSE, InterfaceID.Scroll.CLOSE},
            {InterfaceID.Note.UNIVERSE, InterfaceID.Note.CLOSE},
            {InterfaceID.Book.UNIVERSE, InterfaceID.Book.CLOSE_BUTTON}
    };

    enum Decision { WAIT, CLOSE, COMPLETE, REVIEW }

    static final class Document {
        final int group;
        boolean knownReader;
        boolean confirmedParchmentLayout;
        final StringBuilder text = new StringBuilder();
        Rectangle closeBounds;
        int closeId = -1;

        Document(int group) { this.group = group; }

        boolean eventLetter() {
            String content = text.toString().toLowerCase(Locale.ROOT);
            return (content.contains("santa") && (content.contains("letter")
                    || content.contains("present") || content.contains("christmas")
                    || content.contains("jolly")))
                    || (content.contains("jolly") && content.contains("present"));
        }
    }

    static final class Snapshot {
        final Map<Integer, Document> groups = new HashMap<>();

        Document get(int group) { return groups.get(group); }

        Document uniqueLetter(boolean requestedRead) {
            List<Document> recognised = new ArrayList<>();
            List<Document> readers = new ArrayList<>();
            for (Document document : groups.values()) {
                // A custom layout must contain event-specific text and an actual Close control.
                if (document.eventLetter() && (document.knownReader || document.closeBounds != null))
                    recognised.add(document);
                if (requestedRead && document.knownReader) readers.add(document);
            }
            List<Document> candidates = recognised.isEmpty() ? readers : recognised;
            return candidates.size() == 1 ? candidates.get(0) : null;
        }

        /** Existing group 220 can be recovered when the event letter is still held. */
        boolean hasConfirmedParchmentLayout() {
            Document candidate = uniqueLetter(true);
            return candidate != null && candidate.confirmedParchmentLayout;
        }

        boolean hasReader() {
            return groups.values().stream().anyMatch(d -> d.knownReader
                    || d.eventLetter() && d.closeBounds != null);
        }
    }

    private boolean readRequested;
    private int observedGroup = -1;
    private long visibleSince, closedSince, lastCloseAt;
    private int closeAttempts;

    void reset() {
        readRequested = false;
        observedGroup = -1;
        visibleSince = closedSince = lastCloseAt = 0L;
        closeAttempts = 0;
    }

    void readRequested() { readRequested = true; }
    int group() { return observedGroup; }

    Decision observe(Snapshot snapshot, long now) {
        if (snapshot == null) {
            closedSince = 0L; // a client-thread failure is never closure evidence
            return Decision.WAIT;
        }
        if (observedGroup < 0) {
            Document candidate = snapshot.uniqueLetter(readRequested);
            if (candidate == null) return Decision.WAIT;
            observedGroup = candidate.group;
            visibleSince = now;
            return Decision.WAIT;
        }
        Document document = snapshot.get(observedGroup);
        if (document == null) {
            if (closedSince == 0L) closedSince = now;
            return now - closedSince >= SETTLE_MS ? Decision.COMPLETE : Decision.WAIT;
        }
        closedSince = 0L;
        if (now - visibleSince < SETTLE_MS || now - lastCloseAt < RETRY_MS)
            return Decision.WAIT;
        if (closeAttempts >= MAX_CLOSE_ATTEMPTS) return Decision.REVIEW;
        if (document.closeBounds == null) return Decision.WAIT;
        return Decision.CLOSE;
    }

    void closeDispatched(long now) {
        lastCloseAt = now;
        closeAttempts++;
    }

    static Snapshot inspect() {
        return Microbot.getClientThread().runOnClientThreadOptional(() -> scan(Microbot.getClient()))
                .orElse(null);
    }

    static Snapshot scan(Client client) {
        if (client == null) return null;
        Widget[] roots = client.getWidgetRoots();
        if (roots == null || roots.length == 0) return null;
        Snapshot snapshot = new Snapshot();
        Set<Widget> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Widget root : roots) collect(root, snapshot, seen, 0);
        // Explicit definitions handle reader buttons outside their main widget subtree.
        for (int[] reader : READERS) {
            int group = reader[0] >>> 16;
            Widget root = client.getWidget(reader[0]);
            Widget close = reader[1] >= 0 ? client.getWidget(reader[1]) : null;
            if (visible(root)) collect(root, snapshot, seen, 0);
            if (visible(close)) collect(close, snapshot, seen, 0);
            Document document = snapshot.get(group);
            if (document != null) {
                document.knownReader = true;
                if (visible(close)) recordClose(document, close);
            }
        }
        // The live inspector shows the parchment X at 220:16 (14417936).
        // The newer named Close components at 220:17/18 may be hidden or missing.
        // Confirm the actual parchment-close sprite before using its live bounds.
        Widget parchmentX = client.getWidget(InterfaceID.Messagescroll.ROOT_GRAPHIC16);
        if (visible(parchmentX) && parchmentX.getId() == InterfaceID.Messagescroll.ROOT_GRAPHIC16
                && (parchmentX.getSpriteId() == SpriteID.WINDOW_CLOSE_BUTTON_PARCHMENT
                || parchmentX.getSpriteId() == SpriteID.WINDOW_CLOSE_BUTTON_PARCHMENT_HOVERED)) {
            collect(parchmentX, snapshot, seen, 0);
            Document document = snapshot.get(InterfaceID.MESSAGESCROLL);
            document.knownReader = true;
            document.confirmedParchmentLayout = true;
            // Keep a visible conventional Close button if one is available.
            if (document.closeBounds == null) recordClose(document, parchmentX);
        }
        return snapshot;
    }

    private static boolean visible(Widget widget) {
        return widget != null && !widget.isHidden();
    }

    private static void collect(Widget widget, Snapshot snapshot, Set<Widget> seen, int depth) {
        if (!visible(widget) || depth > 16 || !seen.add(widget)) return;
        int group = widget.getId() >>> 16;
        Document document = snapshot.groups.computeIfAbsent(group, Document::new);
        String text = widget.getText();
        if (text != null && !text.isEmpty())
            document.text.append(' ').append(text.replaceAll("<[^>]*>", " "));
        String[] actions = widget.getActions();
        if (actions != null) {
            for (String action : actions) {
                if ("Close".equalsIgnoreCase(action)) {
                    recordClose(document, widget);
                    break;
                }
            }
        }
        for (Widget[] children : new Widget[][]{widget.getStaticChildren(),
                widget.getDynamicChildren(), widget.getNestedChildren()}) {
            if (children != null)
                for (Widget child : children) collect(child, snapshot, seen, depth + 1);
        }
    }

    private static void recordClose(Document document, Widget widget) {
        Rectangle bounds = widget.getBounds();
        if (bounds != null && bounds.width > 0 && bounds.height > 0) {
            document.closeBounds = new Rectangle(bounds);
            document.closeId = widget.getId();
        }
    }
}
