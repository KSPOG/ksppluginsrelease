package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.zip.CRC32;

/** Verified purchases and observed sale receipts. No inference of profit or tax. */
final class GeCollectionJournal
{
    enum Side { BUY, SALE_RECEIPT }

    private final Path path;
    private final Set<UUID> seen = new HashSet<>();
    private long size;
    private volatile long purchases;
    private volatile long receipts;

    GeCollectionJournal(Path root, long account) throws IOException
    {
        if (account == 0 || account == -1) throw new IllegalArgumentException("Account unavailable");
        Files.createDirectories(root);
        path = root.resolve(Long.toUnsignedString(account) + ".v1.csv");
        if (!Files.exists(path)) return;
        size = Files.size(path);
        try (BufferedReader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8))
        {
            long bytes = 0;
            String line;
            while ((line = reader.readLine()) != null)
            {
                bytes += line.length() + 1L;
                String[] fields = line.split(",", -1);
                if (fields.length != 8 || !fields[7].equals(checksum(line.substring(0, line.lastIndexOf(',')))))
                    throw new IOException("Invalid collection checksum");
                UUID id = UUID.fromString(fields[0]);
                Side side = Side.valueOf(fields[2]);
                long coins = Long.parseLong(fields[6]);
                validate(Long.parseLong(fields[1]), Integer.parseInt(fields[3]), Integer.parseInt(fields[4]),
                        Integer.parseInt(fields[5]), coins);
                if (!seen.add(id)) throw new IOException("Duplicate collection");
                add(side, coins);
            }
            if (bytes != size) throw new IOException("Truncated or modified collection journal");
        }
        catch (IllegalArgumentException | ArithmeticException invalid)
        {
            throw new IOException("Malformed collection", invalid);
        }
    }

    long purchases() { return purchases; }
    long receipts() { return receipts; }

    private static String checksum(String row)
    {
        CRC32 crc = new CRC32();
        crc.update(row.getBytes(StandardCharsets.UTF_8));
        return Long.toHexString(crc.getValue());
    }

    private static void validate(long time, int item, int filled, int remaining, long coins) throws IOException
    {
        if (time <= 0 || item <= 0 || filled <= 0 || remaining < 0 || coins <= 0)
            throw new IOException("Invalid collection data");
    }

    private void add(Side side, long coins)
    {
        if (side == Side.BUY) purchases = Math.addExact(purchases, coins);
        else receipts = Math.addExact(receipts, coins);
    }

    synchronized void append(UUID id, long time, Side side, int item, int filled, int remaining, long coins)
            throws IOException
    {
        if (seen.contains(id)) return;
        validate(time, item, filled, remaining, coins);
        String row = id + "," + time + "," + side + "," + item + "," + filled + "," + remaining + "," + coins;
        ByteBuffer data = StandardCharsets.UTF_8.encode(row + "," + checksum(row) + "\n");
        try (FileChannel file = FileChannel.open(path, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
             FileLock lock = file.tryLock())
        {
            if (lock == null || file.size() != size) throw new IOException("Journal changed in another session");
            file.position(size);
            while (data.hasRemaining()) file.write(data);
            file.force(true);
            size = file.position();
        }
        seen.add(id);
        add(side, coins);
    }
}
