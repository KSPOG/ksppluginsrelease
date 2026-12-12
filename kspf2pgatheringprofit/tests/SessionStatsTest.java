package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class SessionStatsTest
{
    public static void main(String[] args) throws Exception
    {
        Path root = Files.createTempDirectory("f2p-sessions");
        Path file = root.resolve("77.sessions.v1");
        SessionStats stats = new SessionStats(root, 77);
        SessionStats stale = new SessionStats(root, 77);
        stats.checkpoint(1, 100000, 0);
        stats.observe("Travel", 8000, 100);
        for (String activity : new String[]{"Banking", "Travel", "GE buy", "GE sale"})
            for (int i = 0; i < 15; i++) stats.observe(activity, 1000, 3600);
        assert stats.due();
        stats.checkpoint(60001, 100500, -30);
        assert !stats.due();
        assert stats.current.active == 60000 && stats.current.xpHour() == 30000;
        assert stats.current.projected == 60 && stats.current.margin == -30;
        assert stats.current.buying == 15000 && stats.current.selling == 15000;
        stale.checkpoint(1, 100000, 0);
        stale.observe("Travel", 1000, 0);
        try { stale.checkpoint(1001, 100010, 0); throw new AssertionError(); }
        catch (IOException expected) { }
        stats.observe("Travel", 1000, 0);
        stats.checkpoint(61001, 100510, 5);
        assert Files.readAllLines(file).size() == 1;
        assert new SessionStats(root, 77).previous.travel == 16000;
        assert new SessionStats(root, 78).previous == null;
        for (int i = 1; i <= 31; i++)
        {
            stats = new SessionStats(root, 77);
            stats.checkpoint(i, 100000, 0);
            stats.observe("Banking", 1000, 0);
            stats.checkpoint(i + 1000, 100500, i);
        }
        assert Files.readAllLines(file).size() == 30;
        assert new SessionStats(root, 77).previous.margin == 31;
        Files.writeString(file, "broken\n");
        try { new SessionStats(root, 77); throw new AssertionError(); }
        catch (IOException expected) { }
        Files.delete(file);
        Files.delete(root.resolve("77.sessions.v1.lock"));
        Files.delete(root);
        System.out.println("Session XP, margin, time, retention, corruption and concurrent updates passed.");
    }
}
