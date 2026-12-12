package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.SwingUtilities;

public final class SmartLogoutTitleTest {
    private static void flush() throws Exception {
        SwingUtilities.invokeAndWait(() -> {});
    }

    public static void main(String[] args) throws Exception {
        assert SmartLogoutTitle.status("Buy", 61001, 1000).equals("Buy | 01:01");
        assert SmartLogoutTitle.status("Buy", 61000, 1000).equals("Buy | 01:00");
        assert SmartLogoutTitle.status("Buy", 100, 500).endsWith("00:00");
        assert SmartLogoutTitle.status("Buy", 3600000, 0).endsWith("60:00");
        Trade buy = new Trade(42, "A", 1, 100, 150, 0);
        buy.phase = Trade.Phase.BUYING;
        Trade sell = new Trade(43, "B", 1, 100, 150, 1);
        sell.phase = Trade.Phase.SELLING;
        SlotBook both = new SlotBook(List.of(buy, sell));
        assert SmartLogoutTitle.reason(new SlotBook(List.of(buy))).equals("Waiting for buy offers");
        assert SmartLogoutTitle.reason(new SlotBook(List.of(sell)))
                .equals("Waiting for sell offers");
        assert SmartLogoutTitle.reason(SlotBook.EMPTY) == null;

        AtomicReference<String> frame = new AtomicReference<>("Microbot - Player");
        AtomicInteger writes = new AtomicInteger();
        SmartLogoutTitle title =
                new SmartLogoutTitle(
                        () -> {
                            assert SwingUtilities.isEventDispatchThread();
                            return frame.get();
                        },
                        value -> {
                            if (!SwingUtilities.isEventDispatchThread()) writes.set(-100);
                            frame.set(value);
                            writes.incrementAndGet();
                        });
        SessionPolicy.Rest rest = new SessionPolicy.Rest();
        long now = System.currentTimeMillis();
        rest.start(1L, 301, now, now + 180000);
        title.update(rest, both);
        flush();
        assert writes.get() == 0;
        rest.offline(now, 5);
        title.update(rest, both);
        flush();
        assert frame.get()
                .startsWith("Microbot - Player | KSP Flipper | Waiting for buy and sell offers | ");
        assert writes.get() == 1;
        rest.deadline = System.currentTimeMillis() - 1;
        title.update(rest, both);
        flush();
        assert frame.get()
                .equals(
                        "Microbot - Player | KSP Flipper | Waiting for buy and sell offers |"
                            + " 00:00");
        rest.phase = SessionPolicy.Rest.Phase.RETURNING;
        rest.deadline = now + 60000;
        title.update(rest, both);
        flush();
        assert frame.get().equals("Microbot - Player | KSP Flipper | Logging back in...");
        title.clear();
        flush();
        assert frame.get().equals("Microbot - Player");
        title.update(rest, both);
        flush();
        frame.set("Break handler");
        title.update(rest, both);
        flush();
        assert frame.get().equals("Break handler");
        rest.clear();
        title.update(rest, both);
        flush();
        assert frame.get().equals("Break handler");

        rest.start(1L, 301, now);
        rest.offline(now, 5);
        int before = writes.get();
        SwingUtilities.invokeAndWait(
                () -> {
                    title.update(rest, both);
                    title.clear();
                });
        flush();
        assert writes.get() == before;
        frame.set(null);
        title.update(rest, both);
        flush();
        assert writes.get() == before;
        frame.set("Client - KSP GE Flipper | Waiting");
        title.update(rest, both);
        flush();
        assert writes.get() == before;
        title.clear();
        flush();
        frame.set("New title");
        title.update(rest, both);
        flush();
        assert writes.get() == before + 1;
        rest.clear();
        title.update(rest, both);
        flush();
        assert frame.get().equals("New title");
        System.out.println(
                "Smart Logout countdown, EDT ownership, cancellation and restoration passed");
    }
}
