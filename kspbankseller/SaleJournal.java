package net.runelite.client.plugins.microbot.kspbankseller;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Properties;

/** Durable write-ahead record: a crash never authorizes repeating an unproven withdrawal or submission. */
final class SaleJournal {
    enum Phase { WITHDRAW, HELD, SUBMIT, LIVE, COLLECT }
    static final class Entry {
        final String account, name;
        final int world, id, rawId, quantity, slot, before, sold;
        final long price, spent;
        final Phase phase;
        Entry(String account, String name, int world, int id, int rawId, int quantity, int slot,
              int before, long price, Phase phase, int sold, long spent) {
            this.account = account; this.name = name; this.world = world; this.id = id;
            this.rawId = rawId; this.quantity = quantity; this.slot = slot; this.before = before;
            this.price = price; this.phase = phase; this.sold = sold; this.spent = spent;
            if (account.isEmpty() || name.isEmpty() || world <= 0 || id <= 0 || rawId <= 0
                    || quantity <= 0 || before < quantity || slot < 0 || slot >= 8
                    || price <= 0 || price > Integer.MAX_VALUE || sold < 0 || sold > quantity || spent < 0
                    || price * quantity > Integer.MAX_VALUE) throw new IllegalArgumentException("Invalid sale record");
        }
        Entry phase(Phase next) { return new Entry(account, name, world, id, rawId, quantity, slot, before, price, next, sold, spent); }
        Entry price(long next) { return new Entry(account, name, world, id, rawId, quantity, slot, before, next, phase, sold, spent); }
        Entry collect(SalePolicy.Offer offer) { return new Entry(account, name, world, id, rawId, quantity, slot, before, price, Phase.COLLECT, offer.sold, offer.spent); }
    }

    private final Path file;
    private FileChannel lockChannel;
    private FileLock lock;
    boolean acquire() throws IOException {
        if (lock != null && lock.isValid()) return true;
        Files.createDirectories(file.getParent());
        lockChannel = FileChannel.open(file.resolveSibling("seller.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
        try {
            lock = lockChannel.tryLock();
            if (lock != null) return true;
        } catch (OverlappingFileLockException busy) {
            // Another client or a stopping hot-reloaded instance owns the journal.
        } catch (IOException failure) {
            lockChannel.close(); lockChannel = null; throw failure;
        }
        lockChannel.close(); lockChannel = null;
        return false;
    }
    void release() throws IOException {
        try { if (lock != null) lock.release(); }
        finally { lock = null; if (lockChannel != null) lockChannel.close(); lockChannel = null; }
    }
    SaleJournal(Path file) { this.file = file; }
    Entry load() throws IOException {
        if (!Files.exists(file)) return null;
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(file)) { p.load(in); }
        try {
            if (!"1".equals(p.getProperty("format"))) throw new IllegalArgumentException("Unknown format");
            return new Entry(p.getProperty("account"), p.getProperty("name"), i(p,"world"), i(p,"id"),
                    i(p,"rawId"), i(p,"quantity"), i(p,"slot"), i(p,"before"), l(p,"price"),
                    Phase.valueOf(p.getProperty("phase")), i(p,"sold"), l(p,"spent"));
        } catch (RuntimeException e) { throw new IOException("Invalid bank seller recovery record", e); }
    }
    void save(Entry e) throws IOException {
        Files.createDirectories(file.getParent());
        Properties p = new Properties();
        p.setProperty("format","1"); p.setProperty("account",e.account); p.setProperty("name",e.name);
        put(p,"world",e.world); put(p,"id",e.id); put(p,"rawId",e.rawId); put(p,"quantity",e.quantity);
        put(p,"slot",e.slot); put(p,"before",e.before); put(p,"price",e.price); p.setProperty("phase",e.phase.name());
        put(p,"sold",e.sold); put(p,"spent",e.spent);
        Path tmp = Files.createTempFile(file.getParent(), "sale-", ".tmp");
        try {
            try (OutputStream out = Files.newOutputStream(tmp)) { p.store(out, "KSP Bank Seller pending action"); }
            try (FileChannel channel = FileChannel.open(tmp, StandardOpenOption.WRITE)) { channel.force(true); }
            Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(tmp); }
    }
    void clear() throws IOException { Files.deleteIfExists(file); }
    private static int i(Properties p, String k) { return Integer.parseInt(p.getProperty(k)); }
    private static long l(Properties p, String k) { return Long.parseLong(p.getProperty(k)); }
    private static void put(Properties p, String k, long v) { p.setProperty(k, Long.toString(v)); }
}
