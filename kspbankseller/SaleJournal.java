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
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;

/** Durable write-ahead record: a crash never authorizes repeating an unproven withdrawal or submission. */
final class SaleJournal {
    enum Phase { WITHDRAW, HELD, QUEUED, SUBMIT, LIVE, COLLECT, COLLECT_WATCH }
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
                    || quantity <= 0 || before < quantity || slot < -1 || slot >= 8
                    || (slot == -1 && phase != Phase.WITHDRAW && phase != Phase.HELD && phase != Phase.QUEUED)
                    || price <= 0 || price > Integer.MAX_VALUE || sold < 0 || sold > quantity || spent < 0
                    || price * quantity > Integer.MAX_VALUE) throw new IllegalArgumentException("Invalid sale record");
        }
        Entry phase(Phase next) { return new Entry(account, name, world, id, rawId, quantity, slot, before, price, next, sold, spent); }
        Entry slot(int next) { return new Entry(account, name, world, id, rawId, quantity, next, before, price, phase, sold, spent); }
        Entry price(long next) { return new Entry(account, name, world, id, rawId, quantity, slot, before, next, phase, sold, spent); }
        Entry collect(SalePolicy.Offer offer) { return new Entry(account, name, world, id, rawId, quantity, slot, before, price, Phase.COLLECT, offer.sold, offer.spent); }
        Entry watchCollection(SalePolicy.Offer offer) { return new Entry(account, name, world, id, rawId, quantity, slot, before, price, Phase.COLLECT_WATCH, offer.sold, offer.spent); }
        Entry resumeLive() { return new Entry(account, name, world, id, rawId, quantity, slot, before, price, Phase.LIVE, 0, 0); }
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
    List<Entry> loadAll() throws IOException {
        if (!Files.exists(file)) return List.of();
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(file)) { p.load(in); }
        try {
            List<Entry> entries = new ArrayList<>();
            String format = p.getProperty("format");
            if ("1".equals(format)) {
                // v0.0.1 wrote one unprefixed entry. Never discard an interrupted legacy sale.
                entries.add(readEntry(p, ""));
            } else if ("2".equals(format) || "3".equals(format)) {
                int count = i(p, "count");
                int max = "2".equals(format) ? SaleBatch.GE_CAPACITY : SaleBatch.MAX_RECORDS;
                if (count < 1 || count > max) throw new IllegalArgumentException("Invalid entry count");
                for (int n = 0; n < count; n++) entries.add(readEntry(p, n + "."));
            } else throw new IllegalArgumentException("Unknown format");
            if (!"3".equals(format)) {
                // Older versions reserved GE slots at withdrawal time. Convert confirmed
                // inventory to a drain queue; submitted/collection records retain exact slots.
                boolean pendingWithdrawal = entries.stream().anyMatch(e -> e.phase == Phase.WITHDRAW);
                for (int n = 0; n < entries.size(); n++) {
                    Entry e = entries.get(n);
                    if (e.phase == Phase.HELD) entries.set(n, e.phase(pendingWithdrawal ? Phase.HELD : Phase.QUEUED).slot(-1));
                    else if (e.phase == Phase.WITHDRAW) entries.set(n, e.slot(-1));
                }
            }
            validate(entries);
            return List.copyOf(entries);
        } catch (RuntimeException e) { throw new IOException("Invalid bank seller recovery record", e); }
    }

    private static Entry readEntry(Properties p, String k) {
        return new Entry(p.getProperty(k+"account"), p.getProperty(k+"name"), i(p,k+"world"), i(p,k+"id"),
                i(p,k+"rawId"), i(p,k+"quantity"), i(p,k+"slot"), i(p,k+"before"), l(p,k+"price"),
                Phase.valueOf(p.getProperty(k+"phase")), i(p,k+"sold"), l(p,k+"spent"));
    }

    private static void validate(Collection<Entry> entries) {
        if (entries.size() > SaleBatch.MAX_RECORDS) throw new IllegalArgumentException("Too many sale records");
        Set<Integer> slots = new HashSet<>(), ids = new HashSet<>();
        Entry first = null;
        int uncertain = 0, collecting = 0, watched = 0, queued = 0, active = 0, assigned = 0, filling = 0, draining = 0;
        for (Entry e : entries) {
            if (first == null) first = e;
            if (!first.account.equals(e.account) || first.world != e.world || !ids.add(e.id)
                    || (e.rawId != e.id && !ids.add(e.rawId)))
                throw new IllegalArgumentException("Conflicting sale entries");
            if (SaleBatch.inventoryQueued(e)) {
                queued++;
                if (e.phase == Phase.QUEUED) {
                    draining++;
                    if (e.slot >= 0) { assigned++; if (!slots.add(e.slot)) throw new IllegalArgumentException("Conflicting draft slot"); }
                } else {
                    filling++;
                    if (e.slot != -1) throw new IllegalArgumentException("Bank queue must not reserve a GE slot");
                }
            } else {
                active++;
                if (e.slot < 0 || !slots.add(e.slot)) throw new IllegalArgumentException("Conflicting offer slot");
            }
            if (e.phase == Phase.WITHDRAW || e.phase == Phase.SUBMIT) uncertain++;
            if (e.phase == Phase.COLLECT) collecting++;
            if (e.phase == Phase.COLLECT_WATCH) watched++;
        }
        if (queued > SaleBatch.INVENTORY_CAPACITY || active > SaleBatch.GE_CAPACITY || assigned > 1
                || (filling > 0 && draining > 0))
            throw new IllegalArgumentException("Invalid inventory/offer queue capacity or state");
        // Many COLLECT entries belong to exactly one global Collect action.
        if (uncertain > 1 || (uncertain > 0 && collecting + watched > 0)
                || (watched > 0 && collecting == 0))
            throw new IllegalArgumentException("Multiple or incomplete unproven actions");
    }

    void saveAll(Collection<Entry> entries) throws IOException {
        validate(entries);
        if (entries.isEmpty()) { Files.deleteIfExists(file); return; }
        Files.createDirectories(file.getParent());
        Properties p = new Properties();
        p.setProperty("format","3"); put(p,"count",entries.size());
        int n = 0;
        for (Entry e : entries) {
            String k = n++ + ".";
            p.setProperty(k+"account",e.account); p.setProperty(k+"name",e.name);
            put(p,k+"world",e.world); put(p,k+"id",e.id); put(p,k+"rawId",e.rawId); put(p,k+"quantity",e.quantity);
            put(p,k+"slot",e.slot); put(p,k+"before",e.before); put(p,k+"price",e.price); p.setProperty(k+"phase",e.phase.name());
            put(p,k+"sold",e.sold); put(p,k+"spent",e.spent);
        }
        Path tmp = Files.createTempFile(file.getParent(), "sale-", ".tmp");
        try {
            try (OutputStream out = Files.newOutputStream(tmp)) { p.store(out, "KSP Bank Seller pending actions"); }
            try (FileChannel channel = FileChannel.open(tmp, StandardOpenOption.WRITE)) { channel.force(true); }
            Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(tmp); }
    }
    private static int i(Properties p, String k) { return Integer.parseInt(p.getProperty(k)); }
    private static long l(Properties p, String k) { return Long.parseLong(p.getProperty(k)); }
    private static void put(Properties p, String k, long v) { p.setProperty(k, Long.toString(v)); }
}
