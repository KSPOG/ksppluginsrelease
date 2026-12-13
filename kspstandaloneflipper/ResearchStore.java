package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import com.google.gson.Gson;
import java.io.*;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Collection;
import java.util.zip.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.AutoResearch.*;

/** Shared public observations only. Lock the complete read/advance/publish transaction. */
final class ResearchStore {
    private static final Gson JSON = new Gson();
    private static final int MAX_BYTES = 4 * 1024 * 1024;
    private final Path directory, current, previous;

    private final boolean accountPaper;

    ResearchStore(Path directory) { this(directory, false); }

    ResearchStore(Path directory, boolean accountPaper) {
        this.accountPaper = accountPaper;
        this.directory = directory;
        current = directory.resolve("profiles.gz");
        previous = directory.resolve("previous.gz");
    }

    private Dataset read(Path file) throws IOException {
        if (Files.size(file) > MAX_BYTES) throw new IOException("Oversized snapshot");
        try (InputStream rawFile = Files.newInputStream(file);
                InputStream input = new GZIPInputStream(rawFile)) {
            byte[] raw = input.readNBytes(MAX_BYTES + 1);
            if (raw.length > MAX_BYTES) throw new IOException("Oversized dataset");
            String json = new String(raw, StandardCharsets.UTF_8);
            Dataset data = JSON.fromJson(json, Dataset.class);
            data.check(accountPaper);
            // Require every field, including zero-valued balances and clocks.
            if (!JSON.toJson(data).equals(json)) throw new IOException("Unexpected dataset schema");
            return data;
        }
    }

    private void save(Dataset data, boolean backup) throws IOException {
        data.check(accountPaper);
        byte[] raw = JSON.toJson(data).getBytes(StandardCharsets.UTF_8);
        if (raw.length > MAX_BYTES) throw new IOException("Dataset exceeds limit");
        Path temp = directory.resolve("profiles.tmp");
        try {
            try (OutputStream out = new GZIPOutputStream(Files.newOutputStream(temp, StandardOpenOption.CREATE_NEW))) {
                out.write(raw);
            }
            if (backup) Files.move(current, previous, StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
            Files.move(temp, current, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    Snapshot update(Collection<StandaloneFlipperMarket.Quote> quotes, long now, long started)
            throws IOException {
        return update(quotes, now, started, true);
    }

    Snapshot update(Collection<StandaloneFlipperMarket.Quote> quotes, long now, long started,
            boolean simulate) throws IOException {
        return update(quotes, now, started, simulate, PaperBudget.Balance.UNKNOWN);
    }

    Snapshot update(Collection<StandaloneFlipperMarket.Quote> quotes, long now, long started,
            boolean simulate, PaperBudget.Balance balance) throws IOException {
        Files.createDirectories(directory);
        try (FileChannel channel = FileChannel.open(directory.resolve("writer.lock"),
                StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                var lock = channel.tryLock()) {
            if (lock == null) throw new IOException("Another writer is sampling");
            // A killed process may leave an unpublished temporary file behind.
            Files.deleteIfExists(directory.resolve("profiles.tmp"));
            Dataset data;
            boolean recovered = false;
            if (Files.notExists(current) && Files.notExists(previous)) data = new Dataset();
            else {
                try { data = read(current); }
                catch (IOException | RuntimeException bad) {
                    data = read(previous);
                    recovered = true;
                }
            }
            if (data.saved > now) throw new IOException("Clock precedes snapshot");
            PaperBudget budget = accountPaper ? new PaperBudget(balance, data.profiles.values()) : null;
            int count = 0;
            if (now - data.saved >= INTERVAL) {
                int priorSize = data.profiles.size();
                // Decide after restoration so even a newly unprofitable holding can exit.
                if (accountPaper) {
                    var eligible = new java.util.ArrayList<StandaloneFlipperMarket.Quote>();
                    for (var q : quotes) {
                        if (data.profiles.containsKey(q.id)
                                || StandaloneFlipperStrategy.margin(q.low, q.high) > 0
                                && q.analysis.liquidity >= 20 && q.low <= balance.coins * 40L / 100)
                            eligible.add(q);
                    }
                    quotes = eligible;
                }
                count = data.sample(quotes, now, simulate, budget);
                if (count > 0 || data.profiles.size() != priorSize || recovered || Files.notExists(current))
                    save(data, !recovered && Files.exists(current));
            }
            long bytes = Files.exists(current) ? Files.size(current) : 0;
            if (Files.exists(previous)) bytes += Files.size(previous);
            String activity = "";
            if (accountPaper) {
                int pending = 0, held = 0;
                for (Profile p : data.profiles.values()) {
                    if (p.wallet.requested > 0) pending++;
                    if (p.wallet.held > 0) held++;
                }
                activity = "Auto paper • " + budget.describe() + " • " + pending + " bids • " + held + " held • ";
            }
            return new Snapshot(activity + (recovered ? "Recovered previous snapshot • " : "")
                    + quotes.size() + " discovered • " + data.profiles.size() + " profiles • "
                    + count + " sampled • " + data.observations + " observations • "
                    + (bytes + 1023) / 1024 + " KiB • " + (now - started) / INTERVAL
                    + " min • " + java.time.Instant.ofEpochMilli(data.saved), data);
        }
    }
}
