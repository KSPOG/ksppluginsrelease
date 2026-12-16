package net.runelite.client.plugins.microbot.kspseasonalevents;

import java.awt.Rectangle;
import java.lang.reflect.Proxy;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import java.util.ArrayList;
import java.util.List;

public final class KspChristmasPresentLockTest {
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    private static KspChristmasPresentLock.Snapshot wheels(String letters) {
        List<KspChristmasPresentLock.Element> elements = new ArrayList<>();
        for (int i = 0; i < letters.length(); i++) {
            int x = 30 + i * 40;
            elements.add(new KspChristmasPresentLock.Element(53018628, i * 2, -1,
                    letters.substring(i, i + 1), null, new Rectangle(x, 50, 20, 20), false));
            elements.add(new KspChristmasPresentLock.Element(53018628, i * 2 + 1, -1,
                    "", new String[]{"Rotate down"}, new Rectangle(x, 80, 20, 20), true));
        }
        return KspChristmasPresentLock.parse(elements, new Rectangle(70, 120, 100, 25));
    }

    private static Widget widget(int id, int index, String text, String[] actions, Rectangle bounds,
                                 Widget... children) {
        return (Widget) Proxy.newProxyInstance(Widget.class.getClassLoader(), new Class<?>[]{Widget.class},
                (instance, method, args) -> {
                    switch (method.getName()) {
                        case "getId": return id;
                        case "getIndex": return index;
                        case "getText": return text;
                        case "getActions": return actions;
                        case "getBounds": return bounds;
                        case "getSpriteId": return -1;
                        case "isHidden": return false;
                        case "hasListener": return actions != null;
                        case "getChildren": return children;
                        default: return null;
                    }
                });
    }

    private static KspChristmasPresentLock.Snapshot inspect(Map<Integer, Widget> components) {
        Client client = (Client) Proxy.newProxyInstance(Client.class.getClassLoader(), new Class<?>[]{Client.class},
                (instance, method, args) -> {
                    if ("getWidget".equals(method.getName())) return components.get((Integer) args[0]);
                    throw new UnsupportedOperationException(method.getName());
                });
        return KspChristmasPresentLock.scan(client);
    }

    /**
     * Recreate the player's log: first four dial sections are observed;
     * the fifth is synthetic, using the same seven-child signature.
     */
    private static List<KspChristmasPresentLock.Element> loggedDials(String centers, int downSprite) {
        List<KspChristmasPresentLock.Element> elements = new ArrayList<>();
        int id = InterfaceID.CombinationLock.LOCK;
        String below = "RAESX", above = "CENUZ";
        for (int i = 0; i < centers.length(); i++) {
            int x = 590 + i * 56, center = 2 + i * 7;
            elements.add(new KspChristmasPresentLock.Element(id, center - 2, i == 0 ? 4740 : 4739,
                    "", null, new Rectangle(x - 24, 262, 10, 112), false));
            elements.add(new KspChristmasPresentLock.Element(id, center - 1, 4738,
                    "", null, new Rectangle(x - 14, 262, 46, 112), false));
            elements.add(new KspChristmasPresentLock.Element(id, center, -1,
                    centers.substring(i, i + 1), null, new Rectangle(x, 310, 18, 18), false));
            elements.add(new KspChristmasPresentLock.Element(id, center + 1, downSprite,
                    "", new String[]{"Turn Dial"}, new Rectangle(x - 6, 337, 30, 30), false));
            elements.add(new KspChristmasPresentLock.Element(id, center + 2, 4743,
                    "", new String[]{"Turn Dial"}, new Rectangle(x - 6, 269, 30, 30), false));
            elements.add(new KspChristmasPresentLock.Element(id, center + 3, -1,
                    below.substring(i, i + 1), null, new Rectangle(x, 342, 18, 18), false));
            elements.add(new KspChristmasPresentLock.Element(id, center + 4, -1,
                    above.substring(i, i + 1), null, new Rectangle(x, 278, 18, 18), false));
        }
        elements.add(new KspChristmasPresentLock.Element(id, 35, 4741,
                "", null, new Rectangle(846, 262, 10, 112), false));
        return elements;
    }

    public static void main(String[] args) {
        KspChristmasPresentLock solver = new KspChristmasPresentLock();
        KspChristmasPresentLock.Snapshot start = wheels("IOLLY");
        check(start.ready() && "IOLLY".equals(start.letters), "Read five identifiable live letters");
        KspChristmasPresentLock.Decision rotate = solver.decide(start, 1000);
        check(rotate.kind == KspChristmasPresentLock.Kind.ROTATE && rotate.wheel == 0,
                "Rotate only the incorrect wheel");
        solver.dispatched(rotate, start, 1000);
        check(solver.decide(start, 1300).kind == KspChristmasPresentLock.Kind.WAIT, "Wait for server wheel update");
        KspChristmasPresentLock.Snapshot solved = wheels("JOLLY");
        KspChristmasPresentLock.Decision confirm = solver.decide(solved, 1500);
        check(confirm.kind == KspChristmasPresentLock.Kind.CONFIRM, "Confirm only the observed JOLLY");
        solver.dispatched(confirm, solved, 1500);
        check(solver.decide(solved, 1800).kind == KspChristmasPresentLock.Kind.WAIT, "Do not repeat Confirm");
        check(!wheels("JOLL").ready(), "Reject an unfamiliar lock layout instead of guessing");
        solver.reset();
        rotate = solver.decide(start, 2000);
        solver.dispatched(rotate, start, 2000);
        check(solver.decide(wheels("IPLLY"), 2300).kind == KspChristmasPresentLock.Kind.REVIEW,
                "Reject an unexpected change to a different wheel");
        solver.reset();
        rotate = solver.decide(start, 3000);
        solver.dispatched(rotate, start, 3000);
        for (long now : new long[]{4800, 6600}) {
            rotate = solver.decide(start, now);
            check(rotate.kind == KspChristmasPresentLock.Kind.ROTATE, "Bounded wheel retry");
            solver.dispatched(rotate, start, now);
        }
        check(solver.decide(start, 8400).kind == KspChristmasPresentLock.Kind.REVIEW,
                "Stop when wheel fails to change");
        // The player screenshot confirms group 809 and children 4 and 5.
        int lockId = InterfaceID.CombinationLock.LOCK;
        int confirmId = InterfaceID.CombinationLock.CONFIRM_BUTTON;
        check(InterfaceID.CombinationLock.CONTENTS == 53018625 && lockId == 53018628
                && confirmId == 53018629, "Player-confirmed combination lock hierarchy");
        Widget[] lettersOnly = new Widget[5];
        for (int i = 0; i < 5; i++)
            lettersOnly[i] = widget(lockId, i, "jolly".substring(i, i + 1), null,
                    new Rectangle(30 + i * 40, 50, 20, 20));
        Widget lockContainer = widget(lockId, -1, "", null, new Rectangle(0, 0, 220, 100), lettersOnly);
        Rectangle labelBounds = new Rectangle(70, 120, 100, 25);
        Widget confirmLabel = widget(confirmId, 9, "Confirm", null, labelBounds);
        Widget confirmContainer = widget(confirmId, -1, "", null, null, confirmLabel);
        KspChristmasPresentLock.Snapshot verified = inspect(Map.of(lockId, lockContainer, confirmId, confirmContainer));
        check(verified.ready() && "JOLLY".equals(verified.letters),
                "Read the letters from confirmed 809:4 dynamic child list even without rotation controls");
        check(labelBounds.equals(verified.confirm), "Use the actual Confirm label within 809:5 if needed");
        solver.reset();
        check(solver.decide(verified, 9000).kind == KspChristmasPresentLock.Kind.CONFIRM,
                "Confirm observed JOLLY even when rotation controls are unnecessary");
        lettersOnly[0] = widget(lockId, 0, "I", null, new Rectangle(30, 50, 20, 20));
        check(!inspect(Map.of(lockId, lockContainer, confirmId, confirmContainer)).ready(),
                "An incorrect letter without a recognised control must remain unresolved");
        Rectangle confirmBounds = new Rectangle(650, 400, 100, 25);
        KspChristmasPresentLock.Snapshot actual = KspChristmasPresentLock.parse(loggedDials("SCLTY", 4742), confirmBounds);
        check(actual.ready() && "SCLTY".equals(actual.letters),
                "Read the actual centre letters, not the letter above or below");
        for (int i = 0; i < 5; i++)
            check(actual.controls.get(i).index == 3 + 7 * i && actual.controls.get(i).turnDial(),
                    "Use the logged Turn Dial dynamic child for each column");
        check(!KspChristmasPresentLock.parse(loggedDials("SCLT", 4742), confirmBounds).ready(),
                "The truncated four-wheel log cannot establish fifth-wheel completion");
        solver.reset();
        KspChristmasPresentLock.Decision next = solver.decide(actual, 10000);
        check(next.kind == KspChristmasPresentLock.Kind.ROTATE && next.wheel == 0
                        && next.bounds.equals(new Rectangle(584,337,30,30)),
                "Use the live first lower Turn Dial widget bounds, not a preview letter");
        solver.dispatched(next, actual, 10000);
        String[] intermediate = {"RCLTY", "CCLTY", "JCLTY", "JALTY", "JOLTY", "JOLLY"};
        int[] nextWheels = {0, 0, 1, 1, 3, -1};
        for (int i = 0; i < intermediate.length; i++) {
            actual = KspChristmasPresentLock.parse(loggedDials(intermediate[i], 4742), confirmBounds);
            long now = 10300 + 300L * i;
            next = solver.decide(actual, now);
            check(next.wheel == nextWheels[i], "Rotate only the remaining incorrect letter");
            if (i < intermediate.length - 1) {
                check(next.kind == KspChristmasPresentLock.Kind.ROTATE, "Do not confirm intermediate code");
                solver.dispatched(next, actual, now);
            } else check(next.kind == KspChristmasPresentLock.Kind.CONFIRM, "Confirm only JOLLY");
        }
        check(KspChristmasPresentLock.parse(loggedDials("SCLTY", 9999), confirmBounds).ready(),
                "Live Turn Dial action and three-row geometry can survive a changed arrow sprite");
        System.out.println("PASS Christmas JOLLY lock verified 809 hierarchy, actual Turn Dial indices, wheel tracking and confirmation");
    }
}
