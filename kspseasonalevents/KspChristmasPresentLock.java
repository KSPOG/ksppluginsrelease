package net.runelite.client.plugins.microbot.kspseasonalevents;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.runelite.api.Client;
import net.runelite.api.SpriteID;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.plugins.microbot.Microbot;

/** Read the player-confirmed group 809 combination lock; never guess wheel coordinates or letters. */
final class KspChristmasPresentLock {
    private static final long RESPONSE_TIMEOUT = 1_800L;
    private static final int MAX_CLICKS = 135;
    private static final long CONFIRM_TIMEOUT = 15_000L;
    private static final String CODE = KspChristmas2026Step.LOCK_CODE;
    private static final int DIAL_DOWN_SPRITE = 4742;
    private static final int DIAL_UP_SPRITE = 4743;
    private static final int FIRST_CENTER_CHILD = 2;
    private static final int CHILDREN_PER_DIAL = 7;

    static final class Element {
        final int id, index, sprite;
        final String text;
        final String[] actions;
        final Rectangle bounds;
        final boolean listener;

        Element(int id, int index, int sprite, String text, String[] actions, Rectangle bounds, boolean listener) {
            this.id = id;
            this.index = index;
            this.sprite = sprite;
            this.text = text == null ? "" : text.replaceAll("<[^>]*>", "").trim();
            this.actions = actions == null ? new String[0] : actions.clone();
            this.bounds = new Rectangle(bounds);
            this.listener = listener;
        }

        int x() { return bounds.x + bounds.width / 2; }
        int y() { return bounds.y + bounds.height / 2; }

        boolean letter() { return text.matches("[A-Za-z]"); }

        boolean turnDial() {
            for (String action : actions)
                if (action != null && "Turn Dial".equalsIgnoreCase(action.replaceAll("<[^>]*>", "").trim()))
                    return true;
            return false;
        }

        boolean rotation() {
            // The live Christmas lock uses Turn Dial rather than Rotate/Up/Down.
            if (id == InterfaceID.CombinationLock.LOCK && turnDial()) return true;
            for (String action : actions) {
                if (action == null) continue;
                String value = action.replaceAll("<[^>]*>", "").trim().toLowerCase(Locale.ROOT);
                if (value.matches("(up|down|next|previous|increase|decrease|increment|decrement|rotate|spin|change)"
                        + "( (up|down|left|right|letter|wheel))?")) return true;
            }
            if (!listener) return false;
            return "▲".equals(text) || "▼".equals(text) || "↑".equals(text) || "↓".equals(text)
                    || sprite == SpriteID.UNKNOWN_DECORATED_ARROW_UP || sprite == SpriteID.UNKNOWN_DECORATED_ARROW_DOWN
                    || sprite == SpriteID.UNKNOWN_SMALL_GREEN_UP_ARROW || sprite == SpriteID.UNKNOWN_SMALL_RED_DOWN_ARROW;
        }
    }

    static final class Snapshot {
        final boolean open;
        final String letters;
        final List<Element> controls;
        final Rectangle confirm;
        final String diagnostic;

        Snapshot(boolean open, String letters, List<Element> controls, Rectangle confirm, String diagnostic) {
            this.open = open;
            this.letters = letters;
            this.controls = controls;
            this.confirm = confirm == null || confirm.width <= 0 || confirm.height <= 0
                    ? null : new Rectangle(confirm);
            this.diagnostic = diagnostic;
        }

        boolean ready() {
            if (!open || letters == null || letters.length() != CODE.length()
                    || controls.size() != CODE.length()) return false;
            for (int i = 0; i < CODE.length(); i++)
                if (letters.charAt(i) != CODE.charAt(i) && controls.get(i) == null) return false;
            return true;
        }
    }

    enum Kind { WAIT, ROTATE, CONFIRM, REVIEW }

    static final class Decision {
        final Kind kind;
        final Rectangle bounds;
        final int wheel;
        final String reason;

        Decision(Kind kind, Rectangle bounds, int wheel, String reason) {
            this.kind = kind;
            this.bounds = bounds == null ? null : new Rectangle(bounds);
            this.wheel = wheel;
            this.reason = reason;
        }
    }

    private String previous;
    private int pendingWheel = -1;
    private long clickedAt, confirmMissingSince = -1L;
    private int retries, clicks;
    private boolean confirmed;
    private final Set<Character> visited = new HashSet<>();
    private int visitedWheel = -1;

    void reset() {
        previous = null;
        pendingWheel = -1;
        clickedAt = 0L;
        confirmMissingSince = -1L;
        retries = clicks = 0;
        confirmed = false;
        visited.clear();
        visitedWheel = -1;
    }

    boolean submitted() { return confirmed; }

    Decision decide(Snapshot snapshot, long now) {
        if (snapshot == null || !snapshot.ready()) return waitFor("Waiting for verified lock wheels");
        if (confirmed) {
            return now - clickedAt >= RESPONSE_TIMEOUT * 3
                    ? review("JOLLY submitted but lock remains open") : waitFor("Waiting for presents");
        }
        String letters = snapshot.letters;
        if (previous != null) {
            if (previous.equals(letters)) {
                if (now - clickedAt < RESPONSE_TIMEOUT) return waitFor("Waiting for wheel change");
                if (retries >= 2) return review("Wheel did not change");
                return new Decision(Kind.ROTATE, snapshot.controls.get(pendingWheel).bounds, pendingWheel, "Retry wheel");
            }
            for (int i = 0; i < CODE.length(); i++) {
                if (i != pendingWheel && previous.charAt(i) != letters.charAt(i))
                    return review("A different wheel changed; inspect lock layout");
            }
            previous = null;
            pendingWheel = -1;
            retries = 0;
        }
        if (CODE.equals(letters)) {
            if (snapshot.confirm != null) {
                confirmMissingSince = -1L;
                return new Decision(Kind.CONFIRM, snapshot.confirm, -1, "Confirm JOLLY");
            }
            if (confirmMissingSince < 0L) confirmMissingSince = now;
            return now - confirmMissingSince >= CONFIRM_TIMEOUT
                    ? review("JOLLY set but Confirm control is unavailable")
                    : waitFor("JOLLY set; waiting for Confirm control");
        }
        confirmMissingSince = -1L;
        if (clicks >= MAX_CLICKS) return review("Maximum wheel rotations reached");
        for (int i = 0; i < CODE.length(); i++) {
            if (letters.charAt(i) == CODE.charAt(i)) continue;
            if (visitedWheel != i) {
                visited.clear();
                visitedWheel = i;
            }
            if (!visited.add(letters.charAt(i))) return review("Wheel cycled without reaching target");
            Element control = snapshot.controls.get(i);
            return new Decision(Kind.ROTATE, control.bounds, i,
                    "Set wheel " + (i + 1) + " to " + CODE.charAt(i));
        }
        return review("Unrecognised wheel state");
    }

    void dispatched(Decision decision, Snapshot snapshot, long now) {
        clickedAt = now;
        if (decision.kind == Kind.CONFIRM) {
            confirmed = true;
        } else if (decision.kind == Kind.ROTATE) {
            if (previous != null) retries++;
            previous = snapshot.letters;
            pendingWheel = decision.wheel;
            clicks++;
        }
    }

    private static Decision waitFor(String reason) { return new Decision(Kind.WAIT, null, -1, reason); }
    private static Decision review(String reason) { return new Decision(Kind.REVIEW, null, -1, reason); }

    static Snapshot inspect() {
        return Microbot.getClientThread().runOnClientThreadOptional(() -> scan(Microbot.getClient())).orElse(null);
    }

    static Snapshot scan(Client client) {
        if (client == null) return null;
        Widget root = client.getWidget(InterfaceID.CombinationLock.LOCK);
        Widget confirm = client.getWidget(InterfaceID.CombinationLock.CONFIRM_BUTTON);
        Widget universe = client.getWidget(InterfaceID.CombinationLock.UNIVERSE);
        if (!visible(root) && !visible(confirm) && !visible(universe))
            return new Snapshot(false, null, Collections.emptyList(), null, "");
        List<Element> elements = new ArrayList<>();
        collect(root, elements, Collections.newSetFromMap(new IdentityHashMap<>()), 0);

        // A disabled or missing Confirm must not prevent reading/turning the wheels.
        // Look only in the known group 809 hierarchy for the verified 809:5 component.
        List<Element> buttonElements = new ArrayList<>();
        Set<Widget> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        collect(confirm, buttonElements, seen, 0);
        Rectangle confirmBounds = findConfirm(buttonElements);
        if (confirmBounds == null) {
            collect(client.getWidget(InterfaceID.CombinationLock.MAIN), buttonElements, seen, 0);
            collect(client.getWidget(InterfaceID.CombinationLock.CONTENTS), buttonElements, seen, 0);
            collect(universe, buttonElements, seen, 0);
            confirmBounds = findConfirm(buttonElements);
        }
        String confirmDiagnostic = "Confirm parent=" + (confirm == null ? "missing"
                : "hidden=" + confirm.isHidden() + " bounds=" + confirm.getBounds()
                + " actions=" + java.util.Arrays.toString(confirm.getActions()))
                + " resolved=" + confirmBounds + "; ";
        StringBuilder buttonDiagnostic = new StringBuilder(confirmDiagnostic);
        for (Element element : buttonElements) {
            if (element.id == InterfaceID.CombinationLock.CONFIRM_BUTTON)
                appendDiagnostic(buttonDiagnostic, element);
        }
        Snapshot parsed = parse(elements, confirmBounds);
        return new Snapshot(parsed.open, parsed.letters, parsed.controls, parsed.confirm,
                buttonDiagnostic + parsed.diagnostic);
    }

    private static Rectangle findConfirm(List<Element> elements) {
        Rectangle label = null, container = null;
        for (Element element : elements) {
            if (element.id != InterfaceID.CombinationLock.CONFIRM_BUTTON) continue;
            for (String action : element.actions)
                if (action != null && "Confirm".equalsIgnoreCase(action.replaceAll("<[^>]*>", "").trim()))
                    return element.bounds;
            if ("Confirm".equalsIgnoreCase(element.text)) label = element.bounds;
            if (element.index == -1) container = element.bounds;
        }
        return label != null ? label : container;
    }

    private static boolean visible(Widget widget) { return widget != null && !widget.isHidden(); }

    private static void collect(Widget widget, List<Element> elements, Set<Widget> seen, int depth) {
        if (!visible(widget) || depth > 12 || !seen.add(widget)
                || (widget.getId() >>> 16) != InterfaceID.COMBINATION_LOCK) return;
        Rectangle bounds = widget.getBounds();
        if (bounds != null && bounds.width > 0 && bounds.height > 0)
            elements.add(new Element(widget.getId(), widget.getIndex(), widget.getSpriteId(), widget.getText(),
                    widget.getActions(), bounds, widget.hasListener()));
        for (Widget[] children : new Widget[][]{widget.getChildren(), widget.getStaticChildren(),
                widget.getDynamicChildren(), widget.getNestedChildren()})
            if (children != null) for (Widget child : children) collect(child, elements, seen, depth + 1);
    }

    /**
     * Player log verifies all five identical seven-child dial sections. Validate
     * their live signature before trusting their indices.
     * Each selected letter is the centre child, not either adjacent preview.
     */
    private static Snapshot parseVerifiedDials(List<Element> elements, Rectangle confirm, String diagnostic) {
        StringBuilder selected = new StringBuilder(CODE.length());
        List<Element> controls = new ArrayList<>();
        int previousX = Integer.MIN_VALUE;
        for (int i = 0; i < CODE.length(); i++) {
            int index = FIRST_CENTER_CHILD + CHILDREN_PER_DIAL * i;
            Element center = child(elements, index);
            Element down = child(elements, index + 1);
            Element up = child(elements, index + 2);
            Element below = child(elements, index + 3);
            Element above = child(elements, index + 4);
            if (center == null || below == null || above == null || down == null || up == null
                    || !center.letter() || !below.letter() || !above.letter()
                    || !down.turnDial() || !up.turnDial()
                    || down.sprite != DIAL_DOWN_SPRITE || up.sprite != DIAL_UP_SPRITE
                    || center.x() <= previousX || above.y() >= center.y() || below.y() <= center.y()
                    || up.y() >= center.y() || down.y() <= center.y()
                    || !sameColumn(center, above) || !sameColumn(center, below)
                    || !sameColumn(center, up) || !sameColumn(center, down)) return null;
            selected.append(center.text.toUpperCase(Locale.ROOT));
            // Use one stable direction throughout each wheel. Do not assume a
            // normal alphabetical sequence: the live log shows custom letters.
            controls.add(down);
            previousX = center.x();
        }
        return new Snapshot(true, selected.toString(), controls, confirm, diagnostic);
    }

    private static boolean sameColumn(Element first, Element second) {
        return Math.abs(first.x() - second.x()) <= 10;
    }

    private static Element child(List<Element> elements, int index) {
        Element found = null;
        for (Element element : elements) {
            if (element.id != InterfaceID.CombinationLock.LOCK || element.index != index) continue;
            if (found != null && (!found.text.equals(element.text) || found.sprite != element.sprite
                    || !found.bounds.equals(element.bounds)
                    || !java.util.Arrays.equals(found.actions, element.actions))) return null;
            found = element;
        }
        return found;
    }

    private static void appendDiagnostic(StringBuilder diagnostic, Element element) {
        if (diagnostic.length() < 16_000)
            diagnostic.append(element.id).append(':').append(element.index).append(" text=")
                    .append(element.text).append(" sprite=").append(element.sprite)
                    .append(" listener=").append(element.listener)
                    .append(" actions=").append(java.util.Arrays.toString(element.actions))
                    .append(" bounds=").append(element.bounds).append("; ");
    }

    /** Accept only five independently identifiable, horizontally arranged letter wheels. */
    static Snapshot parse(List<Element> elements, Rectangle confirm) {
        List<Element> letters = new ArrayList<>(), rotations = new ArrayList<>();
        StringBuilder diagnostic = new StringBuilder();
        for (Element element : elements) {
            if (element.letter()) letters.add(element);
            if (element.rotation()) rotations.add(element);
            appendDiagnostic(diagnostic, element);
        }
        Snapshot verified = parseVerifiedDials(elements, confirm, diagnostic.toString());
        if (verified != null) return verified;
        // A hover may change an arrow sprite. In that case the explicit Turn Dial
        // action and independently verified live three-row geometry remain usable.
        letters.sort(Comparator.comparingInt(Element::x).thenComparingInt(Element::y));
        List<List<Element>> columns = new ArrayList<>();
        for (Element letter : letters) {
            if (columns.isEmpty() || Math.abs(columns.get(columns.size() - 1).get(0).x() - letter.x()) > 6)
                columns.add(new ArrayList<>());
            List<Element> column = columns.get(columns.size() - 1);
            // RuneLite may expose the same dynamic child through more than one child array.
            if (column.stream().noneMatch(e -> e.bounds.equals(letter.bounds) && e.text.equals(letter.text)))
                column.add(letter);
        }
        StringBuilder code = new StringBuilder();
        List<Element> controls = new ArrayList<>();
        if (columns.size() == CODE.length()) {
            for (List<Element> column : columns) {
                column.sort(Comparator.comparingInt(Element::y));
                if (column.size() != 1 && column.size() != 3) break;
                Element selected = column.get(column.size() / 2);
                // When three neighboring letters are visible, their middle row
                // is usable only if the wheel has controls bracketing that column.
                List<Element> sameColumn = new ArrayList<>();
                for (Element control : rotations)
                    if (Math.abs(control.x() - selected.x()) <= 10
                            && Math.abs(control.y() - selected.y()) <= 70) sameColumn.add(control);
                if (column.size() == 3 && (!sameColumn.stream().anyMatch(e -> e.y() < column.get(0).y())
                        || !sameColumn.stream().anyMatch(e -> e.y() > column.get(2).y()))) break;
                sameColumn.sort(Comparator.comparingInt(Element::y).reversed());
                code.append(selected.text.toUpperCase(Locale.ROOT));
                // If this wheel is already correct, its rotation controls need not
                // be recognised. Never try to rotate an unrecognised control.
                controls.add(sameColumn.isEmpty() ? null : sameColumn.get(0));
            }
        }
        return new Snapshot(true, code.length() == CODE.length() ? code.toString() : null,
                controls, confirm, diagnostic.toString());
    }
}
