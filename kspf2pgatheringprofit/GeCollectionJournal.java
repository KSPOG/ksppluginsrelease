package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.zip.CRC32;

/** Verified purchases and observed sale receipts. No inference of profit or tax. */
final class GeCollectionJournal
{
    enum Side { BUY, SALE_RECEIPT }

    private final Path path;
    private final JournalRecovery recovery;
    private UUID stagedBatch;
    private final java.util.List<RecordedBuy> recentBuys = new java.util.ArrayList<>();

    private static final class RecordedBuy
    {
        final long time;
        final int item, filled;

        RecordedBuy(long time, int item, int filled)
        {
            this.time = time;
            this.item = item;
            this.filled = filled;
        }
    }

    // Only replay confirmed pre-start rows. In-session fills already enter the
    // limiter directly, including those collected while logging was disabled.
    synchronized void restoreLimits(GeInputLimits limits, long sessionStart)
    {
        recentBuys.sort(java.util.Comparator.comparingLong(buy -> buy.time));
        for (RecordedBuy buy : recentBuys)
            if (buy.time < sessionStart) limits.purchase(buy.item, buy.filled, buy.time);
        recentBuys.clear();
    }
    private final Map<UUID, String> seen = new HashMap<>();
    private long size;
    final PerformanceHistory performance = new PerformanceHistory();
    final CostBasis basis = new CostBasis();
    private final long openingMargin;
    private final long openedAt = System.currentTimeMillis();
    private volatile java.util.OptionalLong unrealized = java.util.OptionalLong.empty();
    private long revalueAt;

    java.util.OptionalLong unrealized() { return unrealized; }

    void revalue(MarketQuoteCache market, long now)
    {
        if (now < revalueAt) return;
        revalueAt = now + 5000;
        try
        {
            unrealized = basis.unrealized(market::cachedSell);
        }
        catch (ArithmeticException overflow)
        {
            unrealized = java.util.OptionalLong.empty();
        }
    }

    java.util.OptionalLong hourlyMargin(long now)
    {
        long elapsed = now - openedAt;
        return elapsed < 60000 ? java.util.OptionalLong.empty()
                : java.util.OptionalLong.of(Math.round(sessionMargin() * 3600000.0 / elapsed));
    }

    long sessionMargin() { return basis.matched() - openingMargin; }
    private volatile long buys, sales, partials, receiptDifference;
    long buys() { return buys; }
    long sales() { return sales; }
    long partials() { return partials; }
    long receiptDifference() { return receiptDifference; }

    private volatile long purchases;
    private volatile long receipts;

    GeCollectionJournal(Path root, long account) throws IOException
    {
        if (account == 0 || account == -1) throw new IllegalArgumentException("Account unavailable");
        Files.createDirectories(root);
        String prefix = Long.toUnsignedString(account);
        path = root.resolve(prefix + ".v2.csv");
        read(root.resolve(prefix + ".v1.csv"), true);
        recovery = new JournalRecovery(path);
        recovery.recover();
        read(path, false);
        openingMargin = basis.matched();
    }

    private void read(Path file, boolean legacy) throws IOException
    {
        if (!Files.exists(file)) return;
        long expectedSize = Files.size(file);
        if (!legacy) size = expectedSize;
        try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8))
        {
            long bytes = 0;
            String line;
            while ((line = reader.readLine()) != null)
            {
                bytes += line.length() + 1L;
                String[] fields = line.split(",", -1);
                if (fields.length < 8 || !fields[fields.length - 1].equals(checksum(line.substring(0, line.lastIndexOf(',')))))
                    throw new IOException("Invalid collection checksum");
                UUID id = UUID.fromString(fields[0]);
                if (seen.putIfAbsent(id, fields[fields.length - 1]) != null)
                    throw new IOException("Duplicate collection");
                long time = Long.parseLong(fields[1]);
                if (!legacy && fields[2].equals("PACE"))
                {
                    if (fields.length != 8 || !fields[6].equals("0")) throw new IOException("Malformed pace");
                    int units = Integer.parseInt(fields[4]);
                    long elapsed = Long.parseLong(fields[5]);
                    validatePace(fields[3], units, elapsed, time);
                    performance.observe(fields[3], units, elapsed, time);
                    continue;
                }
                if (!legacy && fields[2].equals("BATCH"))
                {
                    if (fields.length != 12 || time <= 0) throw new IOException("Malformed batch");
                    ProcessingProfitMethod method = ProcessingProfitMethod.valueOf(fields[3]);
                    int[] values = new int[7];
                    for (int i = 0; i < values.length; i++) values[i] = Integer.parseInt(fields[4 + i]);
                    applyBatch(method, values);
                    continue;
                }
                if (fields.length != (legacy ? 8 : 10)) throw new IOException("Invalid collection version");
                Side side = Side.valueOf(fields[2]);
                int item = Integer.parseInt(fields[3]);
                int filled = Integer.parseInt(fields[4]);
                long coins = Long.parseLong(fields[6]);
                validate(time, item, filled, Integer.parseInt(fields[5]), coins);
                add(side, coins, Integer.parseInt(fields[5]));
                if (side == Side.BUY && time > openedAt - GeInputLimits.WINDOW && time <= openedAt)
                    recentBuys.add(new RecordedBuy(time, item, filled));
                if (!legacy) applyTrade(time, side, item, filled, coins,
                        Integer.parseInt(fields[7]), Long.parseLong(fields[8]));
            }
            if (bytes != expectedSize) throw new IOException("Truncated or modified collection journal");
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
        if (time <= 0 || item <= 0 || filled <= 0 || remaining < 0
                || (long) filled + remaining > Integer.MAX_VALUE || coins <= 0)
            throw new IOException("Invalid collection data");
    }

    private void add(Side side, long coins, int remaining)
    {
        if (remaining > 0) partials++;
        if (side == Side.BUY) buys++;
        else sales++;
        if (side == Side.BUY) purchases = Math.addExact(purchases, coins);
        else receipts = Math.addExact(receipts, coins);
    }

    synchronized void append(UUID id, long time, Side side, int item, int filled, int remaining, long coins)
            throws IOException
    {
        append(id, time, side, item, filled, remaining, coins, -1, 0);
    }

    synchronized void append(UUID id, long time, Side side, int item, int filled, int remaining,
                             long coins, int before, long consideration) throws IOException
    {
        String row = id + "," + time + "," + side + "," + item + "," + filled + "," + remaining
                + "," + coins + "," + before + "," + consideration;
        if (replayed(id, row)) return;
        validate(time, item, filled, remaining, coins);
        // Reject non-replayable trades before changing the durable file.
        if (id == null || side == null || before < -1 || consideration < 0
                || coins > Long.MAX_VALUE - (side == Side.BUY ? purchases : receipts)
                || (side == Side.SALE_RECEIPT && GePurchaseAccounting.plausibleReceipt(consideration, coins)
                    && consideration - coins > Long.MAX_VALUE - receiptDifference))
            throw new IOException("Invalid collection or overflowing total");
        // Older cash-only callers omit both stock and consideration. Preserve
        // their format, but require complete evidence for new attributed fills.
        if (before >= 0 && (side == Side.BUY ? consideration != coins
                : before < (long) filled + remaining || !GePurchaseAccounting.plausibleReceipt(consideration, coins)))
            throw new IOException("Trade disagrees with stock or consideration");
        write(id, row);
        add(side, coins, remaining);
        applyTrade(time, side, item, filled, coins, before, consideration);
    }

    private void applyTrade(long time, Side side, int item, int filled, long coins, int before, long consideration)
    {
        if (side == Side.BUY) basis.buy(item, filled, coins, before);
        else
        {
            if (GePurchaseAccounting.plausibleReceipt(consideration, coins))
                receiptDifference = Math.addExact(receiptDifference, consideration - coins);
            basis.sale(time, item, filled, coins, before, consideration);
        }
    }

    synchronized void batch(UUID id, long time, ProcessingProfitMethod method, int... values) throws IOException
    {
        recordBatch(id, time, method, false, values);
    }

    synchronized void recordBatch(UUID id, long time, ProcessingProfitMethod method, boolean checkpoint,
                                  int... values) throws IOException
    {
        validateBatch(method, values);
        // Enforce on new writes only. Earlier versions did not check opening stock.
        if (time <= 0 || id == null || values[3] < values[0] * method.firstAmount
                || values[4] < values[0] * method.secondAmount || values[5] < values[2])
            throw new IOException("Batch exceeds opening stock or lacks identity");
        StringBuilder row = new StringBuilder(id.toString()).append(',').append(time)
                .append(",BATCH,").append(method.name());
        for (int value : values) row.append(',').append(value);
        if (replayed(id, row.toString())) return;
        if (checkpoint)
        {
            if (stagedBatch != null && !stagedBatch.equals(id)) throw new IOException("Unfinished batch");
            recovery.save(size, encoded(row.toString()), true);
            stagedBatch = id;
            return;
        }
        write(id, row.toString());
        applyBatch(method, values);
    }

    private static void validateBatch(ProcessingProfitMethod method, int[] v) throws IOException
    {
        if (v.length != 7 || v[0] < 1 || v[0] > 28 || v[1] > v[0] * method.outputQuantity
                || v[2] > v[0] || (v[2] > 0 && method.recipe.consumables().isEmpty()))
            throw new IOException("Invalid production quantities");
        for (int value : v) if (value < 0) throw new IOException("Negative production quantity");
    }

    private void applyBatch(ProcessingProfitMethod method, int[] v) throws IOException
    {
        validateBatch(method, v);
        performance.batch(method, v[0], v[1]);
        basis.batch(method, v[0], v[1], v[2], v[3], v[4], v[5], v[6]);
    }

    private static void validatePace(String key, int units, long elapsed, long time) throws IOException
    {
        if (!key.matches("[A-Z0-9_]{1,80}") || units < 1 || units > 28
                || elapsed < 5000 || elapsed > 900000 || time <= 0)
            throw new IOException("Invalid pace sample");
    }

    synchronized void pace(String key, int units, long elapsed, long time) throws IOException
    {
        validatePace(key, units, elapsed, time);
        UUID id = UUID.randomUUID();
        write(id, id + "," + time + ",PACE," + key + "," + units + "," + elapsed + ",0");
        performance.observe(key, units, elapsed, time);
    }

    private boolean replayed(UUID id, String row) throws IOException
    {
        String previous = seen.get(id);
        if (previous == null) return false;
        if (!previous.equals(checksum(row))) throw new IOException("Conflicting journal event " + id);
        return true;
    }

    private static String encoded(String row)
    {
        return row + "," + checksum(row) + "\n";
    }

    private void write(UUID id, String row) throws IOException
    {
        if (stagedBatch != null && !stagedBatch.equals(id)) throw new IOException("Unfinished batch");
        size = recovery.save(size, encoded(row), false);
        stagedBatch = null;
        seen.put(id, checksum(row));
    }
}
