package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.TreeSet;
import java.util.UUID;

/** Account-scoped append-only observations; no observation alone establishes ownership. */
final class StandaloneFlipperJournal {
    private final Path file;

    StandaloneFlipperJournal(String account) {
        this(
                Paths.get(
                        System.getProperty("user.home"), ".runelite", "ksp", "standalone-flipper"),
                account);
    }

    StandaloneFlipperJournal(Path directory, String account) {
        if (account == null || account.trim().isEmpty())
            throw new IllegalArgumentException("Account required");
        String key =
                UUID.nameUUIDFromBytes(
                                account.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8))
                        .toString();
        file = directory.resolve(key + ".properties");
    }

    private Path backup() {
        return file.resolveSibling(file.getFileName() + ".bak");
    }

    private Properties read(Path path) throws IOException {
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(path)) {
            p.load(in);
        } catch (IllegalArgumentException ex) {
            throw new IOException("Malformed journal", ex);
        }
        return p;
    }

    private static String digest(Properties p) {
        try {
            MessageDigest hash = MessageDigest.getInstance("SHA-256");
            for (String key : new TreeSet<>(p.stringPropertyNames())) {
                if (key.equals("checksum")) continue;
                String value = p.getProperty(key);
                hash.update(
                        (key.length() + ":" + key + value.length() + ":" + value)
                                .getBytes(StandardCharsets.UTF_8));
            }
            return Base64.getEncoder().encodeToString(hash.digest());
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    synchronized Map<String, Trade> history() throws IOException {
        return history(new BuyLimits(), System.currentTimeMillis());
    }

    synchronized Map<String, Trade> history(BuyLimits limits, long now) throws IOException {
        Properties p = ledger();
        Map<String, Trade> trades = new LinkedHashMap<>();
        Map<String, Properties> rows = new LinkedHashMap<>();
        for (String key : p.stringPropertyNames()) {
            if (!key.startsWith("record.")) continue;
            int split = key.indexOf('.', 7);
            if (split < 0) throw new IOException("Malformed record");
            String index = key.substring(7, split);
            rows.computeIfAbsent(index, x -> new Properties())
                    .setProperty(key.substring(split + 1), p.getProperty(key));
        }
        int size = count(p);
        if (size != rows.size()) throw new IOException("Record count mismatch");
        for (int i = 0; i < size; i++) {
            Properties row = rows.get(Integer.toString(i));
            if (!row.containsKey("trade")) continue;
            Trade t = Trade.read(row);
            limits.record(trades.put(t.id, t), t, now);
        }
        return trades;
    }

    private static int count(Properties ledger) throws IOException {
        try {
            if (!"2".equals(ledger.getProperty("schema"))
                    && !"3".equals(ledger.getProperty("schema")))
                throw new IllegalArgumentException("Unsupported schema");
            int n = Integer.parseInt(ledger.getProperty("count"));
            if (n < 0 || n > 1000000) throw new IllegalArgumentException("Invalid count");
            for (int i = 0; i < n; i++) {
                String prefix = "record." + i + ".";
                UUID.fromString(ledger.getProperty(prefix + "id"));
                Long.parseLong(ledger.getProperty(prefix + "timestamp"));
                if (ledger.getProperty(prefix + "state") == null)
                    throw new IllegalArgumentException("Missing state");
            }
            return n;
        } catch (RuntimeException ex) {
            throw new IOException("Invalid ledger", ex);
        }
    }

    private Properties ledger() throws IOException {
        if (Files.notExists(file)) {
            if (Files.exists(backup()))
                throw new IOException("Primary journal missing; backup requires review");
            Properties empty = new Properties();
            empty.setProperty("schema", "2");
            empty.setProperty("count", "0");
            return empty;
        }
        Properties p = read(file);
        if (p.getProperty("schema") == null) {
            if (p.getProperty("state") == null || p.getProperty("itemId") == null)
                throw new IOException("Unrecognized legacy journal");
            Properties migrated = new Properties();
            migrated.setProperty("schema", "2");
            migrated.setProperty("count", "0");
            p.setProperty("certainty", "LEGACY_REVIEW");
            append(migrated, p);
            return migrated;
        }
        if ("3".equals(p.getProperty("schema")) && !digest(p).equals(p.getProperty("checksum")))
            throw new IOException("Journal checksum mismatch");
        count(p);
        return p;
    }

    private static Properties latest(Properties p) throws IOException {
        int n = count(p);
        Properties result = new Properties();
        if (n == 0) return result;
        String prefix = "record." + (n - 1) + ".";
        for (String key : p.stringPropertyNames()) {
            if (key.startsWith(prefix)) {
                String field = key.substring(prefix.length());
                if (!field.equals("id") && !field.equals("timestamp"))
                    result.setProperty(field, p.getProperty(key));
            }
        }
        return result;
    }

    synchronized Properties load() throws IOException {
        return latest(ledger());
    }

    private static void append(Properties ledger, Properties observation) throws IOException {
        int n = count(ledger);
        String prefix = "record." + n + ".";
        for (String key : observation.stringPropertyNames())
            ledger.setProperty(prefix + key, observation.getProperty(key));
        ledger.setProperty(prefix + "id", UUID.randomUUID().toString());
        ledger.setProperty(prefix + "timestamp", Long.toString(System.currentTimeMillis()));
        ledger.setProperty("count", Integer.toString(n + 1));
    }

    synchronized void save(Properties observation) throws IOException {
        save(observation, null);
    }

    synchronized void save(Properties observation, Properties expected) throws IOException {
        Files.createDirectories(file.getParent());
        try (FileChannel channel =
                        FileChannel.open(
                                file.resolveSibling(file.getFileName() + ".lock"),
                                StandardOpenOption.CREATE,
                                StandardOpenOption.WRITE);
                java.nio.channels.FileLock lock = channel.tryLock()) {
            if (lock == null) throw new IOException("Journal busy");
            write(observation, expected);
        }
    }

    private void write(Properties observation, Properties expected) throws IOException {
        if (observation.getProperty("state") == null)
            throw new IOException("Observation requires state");
        Properties p = ledger();
        Properties current = latest(p);
        if (expected != null && !current.equals(expected))
            throw new IOException("Journal changed by another instance");
        if (current.equals(observation)) return;
        append(p, observation);
        p.setProperty("schema", "3");
        p.setProperty("checksum", digest(p));
        Files.createDirectories(file.getParent());
        if (Files.exists(file)) atomicWrite(backup(), read(file));
        atomicWrite(file, p);
    }

    private static void atomicWrite(Path target, Properties p) throws IOException {
        Path tmp = Files.createTempFile(target.getParent(), "journal-", ".tmp");
        try {
            try (OutputStream out = Files.newOutputStream(tmp)) {
                p.store(out, "Standalone Flipper ledger");
            }
            try (FileChannel channel = FileChannel.open(tmp, StandardOpenOption.WRITE)) {
                channel.force(true);
            }
            Files.move(
                    tmp,
                    target,
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }
}
