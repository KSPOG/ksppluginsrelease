package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.io.*;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.RiskModel.*;

/** Serialized across clients. Never touches the account ledger. */
final class RiskStore {
    private static final int VERSION = 2;

    private static Gate readGate(DataInputStream in) throws IOException {
        return new Gate(in.readInt(), in.readInt(), in.readLong());
    }

    private static void writeGate(DataOutputStream out, Gate gate) throws IOException {
        out.writeInt(gate.percent);
        out.writeInt(gate.clean);
        out.writeLong(gate.stamp);
    }

    private static RiskModel read(Path file) throws IOException {
        if (Files.notExists(file)) return EMPTY;
        if (Files.size(file) > 4000000) throw new IOException("Oversized risk file");
        try (var source = Files.newInputStream(file);
                var in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(source)))) {
            int version = in.readInt();
            if (version != 1 && version != VERSION) throw new IOException("Unknown risk version");
            long time = in.readLong();
            Gate market = readGate(in);
            // Carry forward every legacy pause until each market earns its own recovery.
            Gate members = version == 1 ? market : readGate(in);
            int size = in.readInt();
            if (time <= 0 || members.stamp > time || market.stamp > time || size < 0 || size > LIMIT) throw new IllegalArgumentException("Invalid risk header");
            Map<Integer, Item> items = new HashMap<>();
            for (int i = 0; i < size; i++) {
                int id = in.readInt();
                Item item = new Item(in.readLong(), in.readLong(), in.readInt(), in.readInt(), readGate(in), in.readUTF(),
                        version == 1 ? 0 : in.readLong(), version == 1 ? 0 : in.readLong());
                if (id <= 0 || item.stressLast > time || item.lowTime > time || item.highTime > time || item.gate.stamp > time
                        || items.put(id, item) != null) throw new IllegalArgumentException("Invalid risk record");
            }
            if (in.read() != -1) throw new IllegalArgumentException("Trailing risk data");
            return new RiskModel(items, market, members, time, "F2P restored", "Members restored", "");
        }
    }

    private static void save(Path file, RiskModel model) throws IOException {
        Path tmp = Files.createTempFile(file.getParent(), "risk", ".tmp");
        try {
            try (var out = new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(Files.newOutputStream(tmp))))) {
                out.writeInt(VERSION);
                out.writeLong(model.time);
                writeGate(out, model.freeGate);
                writeGate(out, model.memberGate);
                out.writeInt(model.items.size());
                for (var entry : model.items.entrySet()) {
                    Item item = entry.getValue();
                    out.writeInt(entry.getKey());
                    out.writeLong(item.lowTime);
                    out.writeLong(item.highTime);
                    out.writeInt(item.reference);
                    out.writeInt(item.flow);
                    writeGate(out, item.gate);
                    out.writeUTF(item.reason);
                    out.writeLong(item.stressStart);
                    out.writeLong(item.stressLast);
                }
            }
            Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    static RiskModel update(Path dir, Collection<StandaloneFlipperMarket.Quote> quotes, long now, boolean degraded) {
        return update(dir, quotes, now, degraded, 0);
    }

    static RiskModel update(Path dir, Collection<StandaloneFlipperMarket.Quote> quotes, long now,
            boolean degraded, long verifiedBucket) {
        try {
            Files.createDirectories(dir);
            Path file = dir.resolve("risk-v1.bin");
            try (var channel = FileChannel.open(dir.resolve("risk.lock"), StandardOpenOption.CREATE,
                    StandardOpenOption.WRITE); var lock = channel.tryLock()) {
                if (lock == null) throw new IOException("Busy risk file");
                RiskModel prior;
                try {
                    prior = read(file);
                } catch (ZipException | EOFException | IllegalArgumentException corrupt) {
                    // Preserve one damaged snapshot. Replace only after a restrictive reset is durable.
                    Files.copy(file, dir.resolve("risk-v1.bad"), StandardCopyOption.REPLACE_EXISTING);
                    RiskModel reset = new RiskModel(Map.of(), new Gate(0, 0, now / 1000), now / 1000,
                            "Damaged risk archive • automatic entries paused until clean evidence");
                    save(file, reset);
                    return reset;
                }
                if (prior.time > now / 1000) throw new IOException("Future risk snapshot");
                if (degraded && (verifiedBucket == 0 || prior == EMPTY)) return prior;
                RiskModel next = degraded ? prior.fallback(quotes, now, verifiedBucket) : prior.observe(quotes, now);
                // Unchanged public evidence need not rotate the compressed file every minute.
                if (next.memberGate != prior.memberGate || next.market != prior.market || !next.items.equals(prior.items) || prior == EMPTY)
                    save(file, next);
                return next;
            }
        } catch (IOException | RuntimeException ex) {
            return new RiskModel(Map.of(), new Gate(0, 0, now / 1000), now / 1000,
                    "Risk storage unavailable • " + ex.getClass().getSimpleName() + " • automatic entries paused");
        }
    }
}
