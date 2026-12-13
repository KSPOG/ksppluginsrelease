package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.List;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.OfflineRestTest.*;

public final class OfflineUrgencyTest {
    private static SessionPolicy.Wait drop(Trade t, int low, int reference, int age) {
        long stamp = START / 1000;
        var analysis = new MarketAnalysis(low, 150, reference, 150, 0, 0, 3000, 3000, -1, -1);
        var q = new StandaloneFlipperMarket.Quote(t.item, "Test", false, 1000, low, 150,
                3000, stamp - age, stamp, 0, 47, 47, analysis);
        return SessionPolicy.waitFor(t, q, START + 7000, 120, 500, 10, 10, 5, true);
    }

    public static void main(String[] args) {
        var rest = new SessionPolicy.Rest();
        rest.start(1L, 308, START, START + 420000);
        rest.offline(START + 1000, 7);
        long now = START + 7000;
        Trade a = order(1), b = order(2);
        var missing = SessionPolicy.precheck(a, null);
        assert !rest.monitor(now, missing);
        assert !rest.monitor(now, drop(b, 5, 6, 0));
        assert !rest.monitor(now, drop(b, 70, 100, 114));
        assert !rest.monitor(now, new SessionPolicy.Wait(1000, "revised estimate"));
        assert rest.deadline == START + 420000;
        var book = new SlotBook(List.of(a, b));
        var alarm = SessionPolicy.Wait.shortest(book,
                t -> t == a ? missing : drop(b, 70, 100, 0));
        assert alarm.urgent && alarm.reason.contains("Slot 3");
        assert rest.monitor(now, alarm) && rest.deadline == now;
        assert !rest.beginReturn(1L, now, 3);
        assert rest.beginReturn(1L, now, 0);
        assert !rest.monitor(now, alarm);
        b.abortAt = now;
        assert SessionPolicy.precheck(b, null).urgent;
    }
}
