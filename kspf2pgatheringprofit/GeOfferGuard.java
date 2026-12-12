package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/** Exclusive local GE session. A marker identifies a slot to avoid, never authority to collect it. */
final class GeOfferGuard implements AutoCloseable
{
    private FileChannel file;
    private long account;
    private int interrupted = -1;
    private long emptySince = -1, lastObservation = -1;
    private boolean armed;

    synchronized void open(Path root, long current) throws IOException
    {
        if (current == 0 || current == -1 || (file != null && current != account))
            throw new IOException("GE account changed or unavailable");
        if (file != null) return;
        Files.createDirectories(root);
        FileChannel channel = FileChannel.open(root.resolve(Long.toUnsignedString(current) + ".offer"),
                StandardOpenOption.CREATE, StandardOpenOption.READ, StandardOpenOption.WRITE);
        try
        {
            if (channel.tryLock() == null) throw new IOException("GE account already in use");
            if (channel.size() != 0)
            {
                ByteBuffer record = ByteBuffer.allocate(2);
                if (channel.size() != 2 || channel.read(record) != 2 || record.get(0) < 0
                        || record.get(0) >= 3 || record.get(1) != ~record.get(0))
                    throw new IOException("Invalid GE recovery marker");
                interrupted = record.get(0);
                armed = true;
            }
            account = current;
            file = channel;
        }
        catch (IOException | OverlappingFileLockException error)
        {
            channel.close();
            throw new IOException("Cannot secure GE session", error);
        }
    }

    synchronized int interruptedSlot() { return interrupted; }

    synchronized boolean confirmedEmpty(boolean empty, long now)
    {
        if (!empty) emptySince = -1;
        else if (emptySince < 0 || now < lastObservation || now - lastObservation > 2500)
            emptySince = now;
        lastObservation = now;
        return empty && now - emptySince >= 5000;
    }

    synchronized void arm(int slot) throws IOException
    {
        if (file == null || armed || interrupted >= 0 || slot < 0 || slot >= 3)
            throw new IOException("Unsafe GE placement");
        ByteBuffer bytes = ByteBuffer.wrap(new byte[]{(byte) slot, (byte) ~slot});
        file.position(0);
        while (bytes.hasRemaining()) file.write(bytes);
        file.force(true);
        armed = true;
    }

    synchronized void clear() throws IOException
    {
        if (!armed) return;
        file.truncate(0);
        file.force(true);
        armed = false;
        interrupted = -1;
        emptySince = -1;
    }

    @Override public synchronized void close() throws IOException
    {
        if (file != null) file.close();
        file = null;
        armed = false;
        interrupted = -1;
        emptySince = -1;
    }
}
