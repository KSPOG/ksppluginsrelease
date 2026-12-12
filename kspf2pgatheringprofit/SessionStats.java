package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.zip.CRC32;

/** Bounded, disposable session summaries, independent of the financial ledger. */
final class SessionStats
{
    static final class Sample
    {
        final long time, active, xp, margin, banking, travel, buying, selling, projected;

        Sample(long time, long active, long xp, long margin, long banking, long travel,
               long buying, long selling, long projected)
        {
            this.time = time;
            this.active = active;
            this.xp = xp;
            this.margin = margin;
            this.banking = banking;
            this.travel = travel;
            this.buying = buying;
            this.selling = selling;
            this.projected = projected;
        }

        long xpHour() { return Math.round(xp * 3600000.0 / active); }

        String encode()
        {
            String row = time + "," + active + "," + xp + "," + margin + "," + banking + ","
                    + travel + "," + buying + "," + selling + "," + projected;
            CRC32 crc = new CRC32();
            crc.update(row.getBytes(StandardCharsets.UTF_8));
            return row + "," + crc.getValue();
        }

        static Sample parse(String row) throws IOException
        {
            String[] fields = row.split(",", -1);
            if (fields.length != 10) throw new IOException("Malformed session");
            long[] v = new long[9];
            try
            {
                for (int i = 0; i < v.length; i++) v[i] = Long.parseLong(fields[i]);
            }
            catch (NumberFormatException invalid) { throw new IOException("Malformed session", invalid); }
            Sample s = new Sample(v[0], v[1], v[2], v[3], v[4], v[5], v[6], v[7], v[8]);
            if (s.time <= 0 || s.active <= 0 || s.xp < 0 || s.banking < 0 || s.travel < 0
                    || s.buying < 0 || s.selling < 0 || !s.encode().equals(row))
                throw new IOException("Invalid session summary");
            return s;
        }
    }

    private final Path file;
    private String expected;
    private final String prior;
    final Sample previous;
    private long active, banking, travel, buying, selling, lastSaved, startXp = -1;
    private double projected;
    volatile Sample current;

    SessionStats(Path root, long account) throws IOException
    {
        file = root.resolve(Long.toUnsignedString(account) + ".sessions.v1");
        expected = read();
        String[] rows = expected.isEmpty() ? new String[0] : expected.split("\n");
        if (rows.length > 30) throw new IOException("Too many sessions");
        Sample last = null;
        for (String row : rows) last = Sample.parse(row);
        previous = last;
        prior = rows.length == 30 ? expected.substring(expected.indexOf('\n') + 1) : expected;
    }

    private String read() throws IOException
    {
        if (Files.notExists(file)) return "";
        if (Files.size(file) > 8192) throw new IOException("Oversized session history");
        String data = Files.readString(file);
        if (!data.endsWith("\n")) throw new IOException("Truncated session history");
        return data;
    }

    void observe(String activity, long elapsed, int projectedRate)
    {
        if (elapsed <= 0 || elapsed > 2500 || startXp < 0) return;
        active += elapsed;
        projected += projectedRate * (double) elapsed / 3600000.0;
        switch (activity)
        {
            case "Banking": banking += elapsed; break;
            case "Travel": travel += elapsed; break;
            case "GE buy": buying += elapsed; break;
            case "GE sale": selling += elapsed; break;
            default: break;
        }
    }

    boolean due() { return startXp < 0 || active - lastSaved >= 60000; }

    void checkpoint(long time, long overallXp, long margin) throws IOException
    {
        if (overallXp <= 0 || overallXp < startXp) return;
        if (startXp < 0) startXp = overallXp;
        if (active == lastSaved) return;
        Sample sample = new Sample(time, active, overallXp - startXp, margin, banking, travel,
                buying, selling, Math.round(projected));
        String next = prior + sample.encode() + "\n";
        try (FileChannel channel = FileChannel.open(file.resolveSibling(file.getFileName() + ".lock"),
                StandardOpenOption.CREATE, StandardOpenOption.WRITE);
             FileLock lock = channel.tryLock())
        {
            if (lock == null || !expected.equals(read())) throw new IOException("Session history changed");
            Path temp = Files.createTempFile(file.getParent(), "session-", ".tmp");
            try
            {
                Files.writeString(temp, next);
                Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            }
            finally { Files.deleteIfExists(temp); }
        }
        expected = next;
        current = sample;
        lastSaved = active;
    }
}
