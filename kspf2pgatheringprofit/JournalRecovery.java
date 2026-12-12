package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;

/** One forced, replaceable row per account. The CSV lock serializes staging and replay. */
final class JournalRecovery
{
    private static final int DIGEST = 32;
    private static final int MAX_BYTES = 1024;
    private final Path journal, pending;
    private byte[] staged;

    JournalRecovery(Path journal)
    {
        this.journal = journal;
        pending = journal.resolveSibling(journal.getFileName() + ".pending");
    }

    private FileChannel open() throws IOException
    {
        return FileChannel.open(journal, StandardOpenOption.CREATE, StandardOpenOption.READ, StandardOpenOption.WRITE);
    }

    private static byte[] read(FileChannel file, long offset, int length) throws IOException
    {
        ByteBuffer data = ByteBuffer.allocate(length);
        file.position(offset);
        while (data.hasRemaining())
            if (file.read(data) < 0) throw new IOException("Incomplete recovery data");
        return data.array();
    }

    private byte[] digest(FileChannel file, long offset, byte[] row) throws IOException
    {
        try
        {
            MessageDigest hash = MessageDigest.getInstance("SHA-256");
            hash.update(journal.getFileName().toString().getBytes(StandardCharsets.UTF_8));
            hash.update(ByteBuffer.allocate(Long.BYTES).putLong(offset).array());
            int length = (int) Math.min(256, offset);
            hash.update(read(file, offset - length, length));
            return hash.digest(row);
        }
        catch (NoSuchAlgorithmException error)
        {
            throw new IOException(error);
        }
    }

    private static void write(FileChannel file, ByteBuffer bytes) throws IOException
    {
        while (bytes.hasRemaining()) file.write(bytes);
        file.force(true);
    }

    long save(long offset, String line, boolean checkpoint) throws IOException
    {
        byte[] row = line.getBytes(StandardCharsets.UTF_8);
        int length = Long.BYTES + DIGEST + row.length;
        if (length > MAX_BYTES) throw new IOException("Oversized journal event");
        try (FileChannel file = open(); FileLock lock = file.tryLock())
        {
            if (lock == null || file.size() != offset || Files.exists(pending) != (staged != null)
                    || (staged != null && (Files.size(pending) != staged.length
                        || !Arrays.equals(staged, Files.readAllBytes(pending)))))
                throw new IOException("Journal changed in another session");
            ByteBuffer data = ByteBuffer.allocate(length);
            data.putLong(offset).put(digest(file, offset, row)).put(row).flip();
            Path temp = Files.createTempFile(journal.getParent(), "ksp-row-", ".tmp");
            try
            {
                try (FileChannel out = FileChannel.open(temp, StandardOpenOption.WRITE))
                {
                    write(out, data);
                }
                Files.move(temp, pending, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                staged = data.array();
            }
            finally
            {
                Files.deleteIfExists(temp);
            }
            if (checkpoint) return offset;
            file.position(offset);
            write(file, ByteBuffer.wrap(row));
            Files.delete(pending);
            staged = null;
            return file.position();
        }
    }

    void recover() throws IOException
    {
        if (!Files.exists(pending)) return;
        try (FileChannel file = open(); FileLock lock = file.tryLock())
        {
            if (lock == null) throw new IOException("Journal busy");
            if (!Files.exists(pending)) return;
            long length = Files.size(pending);
            if (length <= Long.BYTES + DIGEST || length > MAX_BYTES)
                throw new IOException("Invalid recovery length");
            ByteBuffer data = ByteBuffer.wrap(Files.readAllBytes(pending));
            long offset = data.getLong();
            byte[] expected = new byte[DIGEST];
            data.get(expected);
            byte[] row = new byte[data.remaining()];
            data.get(row);
            if (offset < 0 || offset > file.size() || file.size() - offset > row.length
                    || !MessageDigest.isEqual(expected, digest(file, offset, row)))
                throw new IOException("Recovery record does not match journal");
            int present = (int) (file.size() - offset);
            if (!Arrays.equals(read(file, offset, present), Arrays.copyOf(row, present)))
                throw new IOException("Conflicting journal tail");
            write(file, ByteBuffer.wrap(row, present, row.length - present));
            Files.delete(pending);
        }
    }
}
