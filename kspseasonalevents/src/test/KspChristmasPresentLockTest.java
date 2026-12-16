package net.runelite.client.plugins.microbot.kspseasonalevents;

import java.awt.Rectangle;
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
        System.out.println("PASS Christmas JOLLY lock verified wheels, correct confirmation, and bounded retries");
    }
}
