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
import java.util.BitSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.TreeSet;
import java.util.UUID;

/** Account snapshots retain trade outcomes and purchase timing across compaction. */
final class StandaloneFlipperJournal {
    static final long FILE_LIMIT = 64L * 1024 * 1024;
    private final Path file;
    private volatile String integrity = "Not checked";
    private boolean recovered;

    String integrity() {
        return integrity;
    }

    private Path side(String suffix) {
        return file.resolveSibling(file.getFileName() + suffix);
    }

    private Properties head(Properties data) {
        Properties p = new Properties();
        p.setProperty("account", file.getFileName().toString());
        p.setProperty("commit", data.getProperty("checksum"));
        p.setProperty("count", data.getProperty("count"));
        p.setProperty("checksum", digest(p));
        return p;
    }

    private void verifyHead(Properties data) throws IOException {
        if (!"3".equals(data.getProperty("schema"))
                || !file.getFileName().toString().equals(data.getProperty("account"))
                || !digest(data).equals(data.getProperty("checksum"))
                || !head(data).equals(read(side(".head"))))
            throw new IOException("Account or committed checksum mismatch");
        count(data);
    }

    // Only the startup path may repair a primary. Ordinary reads and writes fail closed.
    synchronized Snapshot startup(BuyLimits limits, long now) throws IOException {
        recovered = false;
        Files.createDirectories(file.getParent());
        try (FileChannel channel = FileChannel.open(side(".lock"),
                    StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                java.nio.channels.FileLock lock = channel.tryLock()) {
            if (lock == null) throw new IOException("Journal busy");
            if (Files.notExists(side(".head"))) {
                Properties data = ledger();
                if (data.containsKey("account") || Files.exists(side(".mirror")))
                    throw new IOException("Commit receipt missing");
                Snapshot state = replay(data, limits, now);
                integrity = data.getProperty("count").equals("0") ? "New journal"
                        : "Legacy / " + data.getProperty("count") + " records";
                return state;
            }
            Properties data;
            try {
                data = read(file);
                verifyHead(data);
            } catch (IOException damaged) {
                try {
                    data = read(side(".mirror"));
                    verifyHead(data);
                    Snapshot verified = replay(data, new BuyLimits(), now);
                    new SlotBook(verified.trades.values());
                    if ("BANK_PENDING".equals(verified.last.getProperty("state"))) {
                        if (verified.trades.values().stream().anyMatch(t -> !t.finished()))
                            throw new IOException("Conflicting bank transfer");
                        SessionPolicy.Withdrawal.restore(verified.last);
                    }
                } catch (IOException | RuntimeException invalid) {
                    throw new IOException("Primary invalid and no verified current mirror", invalid);
                }
                if (Files.exists(file) && Files.size(file) <= FILE_LIMIT)
                    Files.copy(file, side(".damaged-last"), StandardCopyOption.REPLACE_EXISTING);
                atomicWrite(file, data);
                verifyHead(read(file));
                recovered = true;
            }
            Snapshot state = replay(data, limits, now);
            if (!recovered) {
                try {
                    verifyHead(read(side(".mirror")));
                } catch (IOException damaged) {
                    atomicWrite(side(".mirror"), data);
                    verifyHead(read(side(".mirror")));
                }
            }
            describe(data);
            return state;
        } catch (IOException | RuntimeException failure) {
            integrity = "Blocked / " + (failure instanceof IOException
                    ? failure.getMessage() : "Invalid journal records or lock conflict");
            throw new IOException(integrity, failure);
        }
    }

    private void describe(Properties data) {
        integrity = (recovered ? "Restored verified mirror" : "Verified")
                + " / " + data.getProperty("count") + " records";
    }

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

    Path automaticPaperDirectory() {
        return side(".auto-paper-v1");
    }

    enum Extra { PAPER, CAPITAL, CAPS, INPUTS }

    // Account-local research data has no write path to the live transaction ledger.
    String extra(Extra kind) throws IOException {
        Path path = side("." + kind.name().toLowerCase(Locale.ROOT));
        if (Files.notExists(path)) return null;
        if (Files.size(path) > 512000) throw new IOException("Oversized research file");
        Properties p = read(path);
        if (!file.getFileName().toString().equals(p.getProperty("account"))
                || !kind.name().equals(p.getProperty("kind"))
                || !"1".equals(p.getProperty("version")) || !p.containsKey("data")
                || !digest(p).equals(p.getProperty("checksum")))
            throw new IOException("Invalid research file");
        return p.getProperty("data");
    }

    void extra(Extra kind, String data) throws IOException {
        Properties p = new Properties();
        p.setProperty("account", file.getFileName().toString());
        p.setProperty("kind", kind.name());
        p.setProperty("version", "1");
        p.setProperty("data", data);
        p.setProperty("checksum", digest(p));
        atomicWrite(side("." + kind.name().toLowerCase(Locale.ROOT)), p);
    }

    // A prior loader instance can still be finishing a sample after a new one restores.
    // Keep virtual checkpoint locks independent from trading and from each other.
    void checkpoint(Extra kind, String expected, String data, boolean replace) throws IOException {
        if (kind == Extra.CAPS) throw new IllegalArgumentException("Expected a research snapshot");
        Files.createDirectories(file.getParent());
        Path lockPath = side("." + kind.name().toLowerCase(Locale.ROOT) + ".lock");
        try (FileChannel channel = FileChannel.open(lockPath, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                java.nio.channels.FileLock lock = channel.tryLock()) {
            if (lock == null) throw new IOException("Research checkpoint busy");
            if (!replace && !java.util.Objects.equals(expected, extra(kind)))
                throw new IOException("Research checkpoint changed");
            extra(kind, data);
        }
    }

    interface RiskWrite { void save() throws IOException; }

    void withRiskLock(RiskWrite operation) throws IOException {
        Files.createDirectories(file.getParent());
        try (FileChannel channel = FileChannel.open(side(".settings.lock"), StandardOpenOption.CREATE,
                StandardOpenOption.WRITE); var lock = channel.tryLock()) {
            if (lock == null) throw new IOException("Account settings busy");
            operation.save();
        }
    }

    int dailyLimit() {
        Path path = side(".risk");
        if (Files.notExists(path)) return 0;
        try {
            Properties p = read(path);
            if (!file.getFileName().toString().equals(p.getProperty("account"))
                    || !digest(p).equals(p.getProperty("checksum"))) return -1;
            return Math.max(-1, Integer.parseInt(p.getProperty("limit")));
        } catch (IOException | RuntimeException e) {
            return -1;
        }
    }

    void dailyLimit(int gp) throws IOException {
        if (gp < 0) throw new IllegalArgumentException("Negative loss limit");
        Properties p = new Properties();
        p.setProperty("account", file.getFileName().toString());
        p.setProperty("limit", Integer.toString(gp));
        p.setProperty("checksum", digest(p));
        atomicWrite(side(".risk"), p);
    }

    // Read-only inspection runs in the report worker. Do not repair files or
    // change live buy limits, even when a valid replacement is available.
    String inspectCopies(long now) {
        // Never contend with the trading writer's non-blocking file lock.
        try {
            if (Files.notExists(side(".head"))) {
                Properties data = ledger();
                if (Files.exists(side(".mirror"))) return "Missing commit receipt";
                replay(data, new BuyLimits(), now);
                return "New or legacy journal, no committed mirror";
            }
            Properties generation = read(side(".head"));
            boolean primary = validCopy(file, now), mirror = validCopy(side(".mirror"), now);
            if (!generation.equals(read(side(".head")))) return "Journal changed, refresh again";
            return "Journal primary " + primary + "   mirror " + mirror + "   previous backup present "
                    + Files.exists(backup()) + "   startup preview: "
                    + (primary ? mirror ? "verified" : "repair mirror"
                            : mirror ? "recover primary from mirror" : "blocked");
        } catch (IOException | RuntimeException e) {
            return "Journal unavailable or busy: " + e.getClass().getSimpleName();
        }
    }

    private boolean validCopy(Path path, long now) {
        try {
            Properties data = read(path);
            verifyHead(data);
            Snapshot state = replay(data, new BuyLimits(), now);
            SlotBook positions = new SlotBook(state.trades.values());
            if ("BANK_PENDING".equals(state.last.getProperty("state"))) {
                if (!positions.open.isEmpty()) return false;
                SessionPolicy.Withdrawal.restore(state.last);
            }
            return true;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    private Path backup() {
        return file.resolveSibling(file.getFileName() + ".bak");
    }

    private Properties read(Path path) throws IOException {
        if (Files.size(path) > FILE_LIMIT) throw new IOException("Journal exceeds safe size");
        Properties p = new Properties() {
            private static final long serialVersionUID = 1L;
            private boolean loading = true;
            @Override public synchronized Object put(Object key, Object value) {
                if (loading && containsKey(key)) throw new IllegalArgumentException("Duplicate journal field");
                return super.put(key, value);
            }
            @Override public synchronized void load(InputStream in) throws IOException {
                super.load(in);
                loading = false;
            }
        };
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
        return restore(limits, now).trades;
    }

    static final class Snapshot {
        final Properties last;
        final Map<String, Trade> trades;

        final ReceiptRecovery receipts;
        final long confirmedFunding;
        final OfferRecovery offers;

        Snapshot(Properties last, Map<String, Trade> trades, ReceiptRecovery receipts,
                long confirmedFunding, OfferRecovery offers) {
            this.confirmedFunding = confirmedFunding;
            this.offers = offers;
            this.receipts = receipts;
            this.last = last;
            this.trades = trades;
        }
    }

    synchronized Snapshot restore(BuyLimits limits, long now) throws IOException {
        return replay(ledger(), limits, now);
    }

    private static Snapshot replay(Properties data, BuyLimits limits, long now) throws IOException {
        Map<String, Trade> trades = new LinkedHashMap<>();
        ReceiptRecovery receipts = new ReceiptRecovery();
        long funding = 0;
        OfferRecovery offers = new OfferRecovery();
        Properties prior = new Properties();
        for (Properties row : rows(data)) {
            verifyTransfer(prior, row);
            prior = row;
            if ("BANK_CONFIRMED".equals(row.getProperty("state")) && row.containsKey("amount"))
                funding = Math.addExact(funding, Integer.parseInt(row.getProperty("amount")));
            if (!row.containsKey("trade")) continue;
            Trade t = Trade.read(row);
            Trade previous = trades.put(t.id, t);
            verifyProgress(previous, t);
            receipts.replay(previous, t, row);
            offers.replay(t, row);
            limits.record(previous, t, now);
        }
        receipts.interrupt(trades.values());
        return new Snapshot(latest(data), trades, receipts, funding, offers);
    }

    synchronized Properties refundEvidence(SlotBook book, int world, Properties expected)
            throws IOException {
        Properties data = ledger();
        if (!latest(data).equals(expected)) throw new IOException("Journal changed during review");
        return RefundGroup.evidence(rows(data), book, world);
    }

    // Read only on a user inspection. Retained rows are cumulative, never additive.
    synchronized ReviewEvidence inspect(Trade selected, StandaloneFlipperScript.View view,
            long now, Properties expected, ReceiptRecovery receipts) throws IOException {
        Properties data = ledger();
        if (!latest(data).equals(expected)) return null;
        Trade prior = null;
        long submission = 0, verifiedDebit = 0;
        int records = 0;
        boolean terminalDebit = false, buySide = false;
        String terminal = "";
        for (Properties row : rows(data)) {
            if (!selected.id.equals(row.getProperty("transactionId")) || !row.containsKey("trade"))
                continue;
            Trade t = Trade.read(row);
            if (t.item != selected.item || t.requested != selected.requested || t.buy != selected.buy
                    || (prior != null && (prior.finished() || prior.purchased > t.purchased
                            || prior.cost > t.cost || prior.sold > t.sold || prior.proceeds > t.proceeds)))
                return null;
            if (t.submissionCoins > 0) {
                if (submission != 0 && submission != t.submissionCoins) return null;
                submission = t.submissionCoins;
            }
            long bid = (long) t.requested * t.buy;
            if (t.phase != Trade.Phase.REVIEW)
                buySide = t.phase == Trade.Phase.BUYING || t.phase == Trade.Phase.COLLECT_BUY;
            if (t.phase == Trade.Phase.BUYING && t.dispatched && submission >= bid
                    && Long.toString(submission - bid).equals(row.getProperty("gpBalance"))
                    && java.util.Arrays.asList(row.getProperty("gpDebits", "").split(","))
                            .contains(t.id)) {
                verifiedDebit = bid;
                if ("BOUGHT".equals(t.terminal) && t.purchased == selected.purchased
                        && t.cost == selected.cost && t.slot == selected.slot
                        && Integer.toString(view.world).equals(row.getProperty("gpWorld")))
                    terminalDebit = true;
            }
            if (t.collecting() || t.phase == Trade.Phase.HELD || t.phase == Trade.Phase.SELL_INTENT
                    || t.phase == Trade.Phase.SELLING) terminalDebit = false;
            if (!t.terminal.isEmpty()) terminal = t.terminal;
            records++;
            prior = t;
        }
        if (prior == null || !prior.snapshot().equals(selected.snapshot())
                || prior.phase != Trade.Phase.REVIEW || prior.purchased <= 0) return null;
        Long base = receipts.baseline(prior.id);
        return new ReviewEvidence(prior, view, now, records, submission, verifiedDebit,
                terminalDebit, buySide, base, terminal);
    }

    private static Properties[] rows(Properties p) throws IOException {
        Map<String, Properties> rows = new LinkedHashMap<>();
        for (String key : p.stringPropertyNames()) {
            if (!key.startsWith("record.")) continue;
            int split = key.indexOf('.', 7);
            if (split < 0) throw new IOException("Malformed record");
            String index = key.substring(7, split);
            rows.computeIfAbsent(index, x -> new Properties())
                    .setProperty(key.substring(split + 1), p.getProperty(key));
        }
        int size = Integer.parseInt(p.getProperty("count"));
        if (size != rows.size()) throw new IOException("Record count mismatch");
        Properties[] result = new Properties[size];
        for (int i = 0; i < size; i++) {
            result[i] = rows.get(Integer.toString(i));
            if (result[i] == null) throw new IOException("Missing journal record " + i);
        }
        return result;
    }

    // Only superseded trade snapshots are disposable. Preserve all non-trade
    // evidence and every purchase delta until the whole trade ages out.
    static Properties compact(Properties source, long now) throws IOException {
        Properties[] data = rows(source);
        Map<String, Integer> latest = new HashMap<>();
        Map<String, Trade> prior = new HashMap<>();
        BitSet keep = new BitSet();
        BitSet evidence = new BitSet();
        for (int i = 0; i < data.length; i++) {
            if (!data[i].containsKey("trade")) {
                keep.set(i);
                continue;
            }
            Trade t = Trade.read(data[i]);
            if (t.phase == Trade.Phase.REVIEW) keep.set(i);
            Trade old = prior.put(t.id, t);
            if (old != null && (old.item != t.item || old.purchased > t.purchased))
                throw new IOException("Inconsistent purchase history");
            if ((AutomaticReview.eligible(t) || OrphanRecovery.eligible(t))
                    && old != null && old.phase != Trade.Phase.REVIEW)
                evidence.set(latest.get(t.id));
            latest.put(t.id, i);
            if (t.purchased > (old == null ? 0 : old.purchased)) keep.set(i);
        }
        keep.or(evidence);
        for (int index : latest.values()) keep.set(index);
        Properties result = new Properties();
        result.setProperty("schema", "3");
        int n = 0;
        for (int i = keep.nextSetBit(0); i >= 0; i = keep.nextSetBit(i + 1)) {
            Properties row = data[i];
            if (row.containsKey("trade")) {
                String id = row.getProperty("transactionId");
                if (!evidence.get(i) && !"REVIEW".equals(row.getProperty("state"))
                        && latest.get(id) != i
                        && prior.get(id).updated <= now - BuyLimits.WINDOW) continue;
            }
            String prefix = "record." + n++ + ".";
            for (String key : row.stringPropertyNames())
                result.setProperty(prefix + key, row.getProperty(key));
        }
        result.setProperty("count", Integer.toString(n));
        return result;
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
            if (Files.exists(backup()) || Files.exists(side(".head")) || Files.exists(side(".mirror")))
                throw new IOException("Primary journal missing; backup requires review");
            Properties empty = new Properties();
            empty.setProperty("schema", "2");
            empty.setProperty("count", "0");
            return empty;
        }
        Properties p = read(file);
        if (p.containsKey("account") || Files.exists(side(".head"))) {
            verifyHead(p);
            return p;
        }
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
        int n = Integer.parseInt(p.getProperty("count"));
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
        int n = Integer.parseInt(ledger.getProperty("count"));
        if (n >= 1000000) throw new IOException("Journal capacity reached");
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

    enum WriteStep { MIRROR, RECEIPT, PRIMARY }
    interface WriteProbe { void after(WriteStep step) throws IOException; }
    private WriteProbe probe = step -> {};

    StandaloneFlipperJournal(Path directory, String account, WriteProbe probe) {
        this(directory, account);
        this.probe = java.util.Objects.requireNonNull(probe);
    }

    private static void verifyProgress(Trade previous, Trade next) throws IOException {
        if (previous != null && previous.finished() && (previous.phase != next.phase
                || previous.purchased != next.purchased || previous.sold != next.sold
                || previous.cost != next.cost || previous.proceeds != next.proceeds
                || previous.saleValue != next.saleValue))
            throw new IOException("Terminal transaction changed");
        if (previous != null && (previous.item != next.item || next.purchased < previous.purchased
                || next.sold < previous.sold || next.cost < previous.cost
                || next.proceeds < previous.proceeds || next.saleValue < previous.saleValue))
            throw new IOException("Regressing transaction evidence");
    }

    private static void checkAppend(Properties ledger, int size, Properties observation) throws IOException {
        if (!observation.containsKey("trade")) return;
        Trade next = Trade.read(observation);
        for (int i = size - 1; i >= 0; i--) {
            String prefix = "record." + i + ".";
            if (!next.id.equals(ledger.getProperty(prefix + "transactionId"))) continue;
            Properties prior = new Properties();
            for (String field : new String[]{"transactionId", "trade", "state", "itemId"})
                prior.setProperty(field, ledger.getProperty(prefix + field));
            verifyProgress(Trade.read(prior), next);
            return;
        }
    }

    private static void verifyTransfer(Properties previous, Properties next) throws IOException {
        boolean pending = "BANK_PENDING".equals(previous.getProperty("state"));
        String state = next.getProperty("state");
        if ("BANK_PENDING".equals(state)) {
            if (next.containsKey("trade")) throw new IOException("Mixed bank and trade record");
            try {
                SessionPolicy.Withdrawal.restore(next);
            } catch (IllegalArgumentException ex) {
                throw new IOException("Invalid withdrawal intent", ex);
            }
        }
        if (!pending && !("BANK_CONFIRMED".equals(state) && next.containsKey("amount"))) return;
        if (!pending || !("BANK_CONFIRMED".equals(state) || "BANK_UNCHANGED".equals(state))
                || next.containsKey("trade")) throw new IOException("Unpaired bank receipt");
        for (String key : new String[]{"inventory", "bank", "amount", "deadline"}) {
            if (!previous.containsKey(key) || !previous.get(key).equals(next.get(key)))
                throw new IOException("Mismatched withdrawal " + key);
        }
    }

    private void write(Properties observation, Properties expected) throws IOException {
        if (observation.getProperty("state") == null)
            throw new IOException("Observation requires state");
        Properties p = ledger();
        if (!p.containsKey("account") && (Files.exists(side(".head")) || Files.exists(side(".mirror"))))
            throw new IOException("Unverified journal generation");
        Properties current = latest(p);
        if (expected != null && !current.equals(expected))
            throw new IOException("Journal changed by another instance");
        if (current.equals(observation)) return;
        verifyTransfer(current, observation);
        int size = Integer.parseInt(p.getProperty("count"));
        checkAppend(p, size, observation);
        if (size > 0 && size % 256 == 0) p = compact(p, System.currentTimeMillis());
        append(p, observation);
        p.setProperty("schema", "3");
        p.setProperty("account", file.getFileName().toString());
        p.setProperty("checksum", digest(p));
        Files.createDirectories(file.getParent());
        if (Files.exists(file)) {
            Path tmp = Files.createTempFile(file.getParent(), "backup-", ".tmp");
            try {
                Files.copy(file, tmp, StandardCopyOption.REPLACE_EXISTING);
                replace(tmp, backup());
            } finally {
                Files.deleteIfExists(tmp);
            }
        }
        // The small receipt is the commit point. Before it changes, the old primary
        // is authoritative. Afterwards, only the matching generation may be restored.
        atomicWrite(side(".mirror"), p);
        probe.after(WriteStep.MIRROR);
        atomicWrite(side(".head"), head(p));
        probe.after(WriteStep.RECEIPT);
        atomicWrite(file, p);
        probe.after(WriteStep.PRIMARY);
        describe(p);
    }

    private static void atomicWrite(Path target, Properties p) throws IOException {
        Files.createDirectories(target.getParent());
        Path tmp = Files.createTempFile(target.getParent(), "journal-", ".tmp");
        try {
            try (OutputStream out = Files.newOutputStream(tmp)) {
                p.store(out, "Standalone Flipper ledger");
            }
            if (Files.size(tmp) > FILE_LIMIT) throw new IOException("Journal capacity reached, files preserved");
            replace(tmp, target);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    private static void replace(Path tmp, Path target) throws IOException {
        try (FileChannel channel = FileChannel.open(tmp, StandardOpenOption.WRITE)) {
            channel.force(true);
        }
        Files.move(
                tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    }
}
