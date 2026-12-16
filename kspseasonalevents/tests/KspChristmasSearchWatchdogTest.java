package net.runelite.client.plugins.microbot.kspseasonalevents;

public final class KspChristmasSearchWatchdogTest {
    public static void main(String[] args) {
        KspChristmasSearchWatchdog watchdog = new KspChristmasSearchWatchdog(30_000L);
        watchdog.reset(0L);
        // Observed journey lasted 46 seconds; ongoing tile movement must not trigger review.
        for (long t = 1_000L; t <= 46_000L; t += 1_000L) {
            watchdog.observe(t, true);
            assert !watchdog.expired(t);
        }
        watchdog.observe(75_999L, false);
        assert !watchdog.expired(75_999L);
        watchdog.observe(76_000L, false);
        assert watchdog.expired(76_000L);
        watchdog.reset(100_000L);
        assert !watchdog.expired(100_000L);
        System.out.println("PASS Christmas travel watchdog");
    }
}
