package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/** Price-only decoder for the public website's length-delimited protobuf stream.
 * Schema: public item-stats-stream, columnar snapshot and sparse item updates.
 * No generated protobuf classes or additional runtime dependencies are needed.
 */
final class CopilotMarketProtocol {
    static final int MAX_FRAME = 16 * 1024 * 1024;
    static final int MAX_ITEMS = 50_000;

    static final class Price {
        final long low, high, lowTime, highTime;

        Price(long low, long high, long lowTime, long highTime) {
            this.low = low;
            this.high = high;
            this.lowTime = lowTime;
            this.highTime = highTime;
        }

        boolean valid(long now) {
            return low > 0 && high > low && high <= Integer.MAX_VALUE
                    && lowTime > 0 && highTime > 0
                    && lowTime <= Integer.MAX_VALUE && highTime <= Integer.MAX_VALUE
                    && lowTime <= now && highTime <= now;
        }
    }

    static final class Snapshot {
        final Map<Integer, Price> prices;
        final long serverTime;

        Snapshot(Map<Integer, Price> prices, long serverTime) {
            this.prices = Map.copyOf(prices);
            this.serverTime = serverTime;
        }

        boolean fresh(long now) {
            return serverTime > 0 && serverTime <= now && now - serverTime <= 180;
        }
    }

    /** A zero-length frame or empty envelope is a heartbeat, not new price evidence. */
    static Snapshot decode(byte[] frame, Snapshot previous) throws IOException {
        if (frame.length > MAX_FRAME) throw invalid("frame too large");
        Reader r = new Reader(frame);
        Reader snapshot = null, update = null;
        while (r.more()) {
            int tag = r.tag();
            switch (tag >>> 3) {
                case 1: snapshot = r.message(tag); break;
                case 2: update = r.message(tag); break;
                default: r.skip(tag);
            }
        }
        if (snapshot != null && snapshot.more()) return snapshot(snapshot);
        if (update != null) {
            if (previous == null) throw invalid("update before initial snapshot");
            return update(update, previous);
        }
        return previous;
    }

    private static Snapshot snapshot(Reader r) throws IOException {
        Reader columns = null;
        long time = 0;
        while (r.more()) {
            int tag = r.tag();
            switch (tag >>> 3) {
                case 1: columns = r.message(tag); break;
                case 2: time = timestamp(r.message(tag)); break;
                default: r.skip(tag);
            }
        }
        if (columns == null || time <= 0) throw invalid("missing snapshot or timestamp");
        return new Snapshot(columns(columns), time);
    }

    private static Map<Integer, Price> columns(Reader r) throws IOException {
        int count = 0;
        Map<Integer, Delta> columns = new HashMap<>();
        while (r.more()) {
            int tag = r.tag(), field = tag >>> 3;
            switch (field) {
                case 1:
                    long n = r.scalar(tag);
                    if (n <= 0 || n > MAX_ITEMS) throw invalid("invalid item count");
                    count = (int) n;
                    break;
                case 2: case 6: case 7: case 8: case 9:
                    columns.put(field, delta(r.message(tag)));
                    break;
                default: r.skip(tag);
            }
        }
        if (count == 0) throw invalid("empty snapshot");
        long[] ids = expand(columns.get(2), count);
        long[] high = expand(columns.get(6), count);
        long[] low = expand(columns.get(7), count);
        long[] highTime = expand(columns.get(8), count);
        long[] lowTime = expand(columns.get(9), count);
        Map<Integer, Price> prices = new HashMap<>();
        for (int i = 0; i < count; i++) {
            if (ids[i] <= 0 || ids[i] > Integer.MAX_VALUE) throw invalid("invalid item ID");
            int id = (int) ids[i];
            if (prices.put(id, new Price(low[i], high[i], lowTime[i], highTime[i])) != null)
                throw invalid("duplicate item ID");
        }
        return prices;
    }

    private static Snapshot update(Reader r, Snapshot previous) throws IOException {
        Map<Integer, Price> prices = new HashMap<>(previous.prices);
        long time = previous.serverTime;
        int items = 0;
        while (r.more()) {
            int tag = r.tag();
            switch (tag >>> 3) {
                case 1:
                    if (++items > MAX_ITEMS) throw invalid("too many updates");
                    patch(r.message(tag), prices);
                    break;
                case 2: time = timestamp(r.message(tag)); break;
                default: r.skip(tag);
            }
        }
        if (time < previous.serverTime || prices.size() > MAX_ITEMS)
            throw invalid("regressed timestamp or item limit");
        if (items == 0 && time == previous.serverTime) return previous;
        return new Snapshot(prices, time);
    }

    private static void patch(Reader r, Map<Integer, Price> prices) throws IOException {
        long id = 0;
        Long high = null, low = null, highTime = null, lowTime = null;
        while (r.more()) {
            int tag = r.tag();
            switch (tag >>> 3) {
                case 1: id = r.scalar(tag); break;
                case 7: high = r.scalar(tag); break;
                case 8: low = r.scalar(tag); break;
                case 9: highTime = r.scalar(tag); break;
                case 10: lowTime = r.scalar(tag); break;
                default: r.skip(tag);
            }
        }
        if (id <= 0 || id > Integer.MAX_VALUE) throw invalid("invalid update item ID");
        if (high == null && low == null && highTime == null && lowTime == null) return;
        Price old = prices.getOrDefault((int) id, new Price(0, 0, 0, 0));
        prices.put((int) id, new Price(low == null ? old.low : low,
                high == null ? old.high : high, lowTime == null ? old.lowTime : lowTime,
                highTime == null ? old.highTime : highTime));
    }

    private static long timestamp(Reader r) throws IOException {
        long seconds = 0;
        while (r.more()) {
            int tag = r.tag();
            if ((tag >>> 3) == 1) seconds = r.scalar(tag);
            else r.skip(tag);
        }
        return seconds;
    }

    private static final class Delta {
        long base;
        long[] changes = new long[16];
        int size;

        void add(long value) throws IOException {
            if (size >= MAX_ITEMS) throw invalid("delta limit");
            if (size == changes.length)
                changes = Arrays.copyOf(changes, Math.min(MAX_ITEMS, changes.length * 2));
            changes[size++] = value;
        }
    }

    private static Delta delta(Reader r) throws IOException {
        Delta d = new Delta();
        while (r.more()) {
            int tag = r.tag();
            switch (tag >>> 3) {
                case 1: d.base = zigzag(r.scalar(tag)); break;
                case 2:
                    if ((tag & 7) == 0) d.add(zigzag(r.scalar(tag)));
                    else {
                        Reader packed = r.message(tag);
                        while (packed.more()) d.add(zigzag(packed.varint()));
                    }
                    break;
                default: r.skip(tag);
            }
        }
        return d;
    }

    private static long[] expand(Delta d, int count) throws IOException {
        if (d == null || d.size >= count) throw invalid("missing or oversized price column");
        long[] values = new long[count];
        values[0] = d.base;
        try {
            for (int i = 1; i < count; i++)
                values[i] = Math.addExact(values[i - 1], i <= d.size ? d.changes[i - 1] : 0);
        } catch (ArithmeticException overflow) {
            throw invalid("delta overflow");
        }
        return values;
    }

    private static long zigzag(long value) {
        return (value >>> 1) ^ -(value & 1);
    }

    private static IOException invalid(String detail) {
        return new IOException("Copilot protocol: " + detail);
    }

    private static final class Reader {
        final byte[] data;
        final int end;
        int position;

        Reader(byte[] data) { this(data, 0, data.length); }
        Reader(byte[] data, int start, int end) {
            this.data = data;
            position = start;
            this.end = end;
        }

        boolean more() { return position < end; }

        long varint() throws IOException {
            long value = 0;
            for (int shift = 0; shift < 64; shift += 7) {
                if (!more()) throw invalid("truncated varint");
                int b = data[position++] & 255;
                if (shift == 63 && (b & 254) != 0) throw invalid("varint overflow");
                value |= (long) (b & 127) << shift;
                if ((b & 128) == 0) return value;
            }
            throw invalid("varint overflow");
        }

        int tag() throws IOException {
            long tag = varint();
            if (tag <= 0 || tag > 0xffffffffL || (tag >>> 3) == 0)
                throw invalid("invalid field tag");
            return (int) tag;
        }

        long scalar(int tag) throws IOException {
            if ((tag & 7) != 0) throw invalid("wrong scalar wire type");
            return varint();
        }

        int length() throws IOException {
            long length = varint();
            if (length < 0 || length > end - position) throw invalid("truncated field");
            return (int) length;
        }

        Reader message(int tag) throws IOException {
            if ((tag & 7) != 2) throw invalid("wrong message wire type");
            int length = length(), start = position;
            position += length;
            return new Reader(data, start, position);
        }

        void advance(int count) throws IOException {
            if (count > end - position) throw invalid("truncated field");
            position += count;
        }

        void skip(int tag) throws IOException {
            switch (tag & 7) {
                case 0: varint(); break;
                case 1: advance(8); break;
                case 2: advance(length()); break;
                case 5: advance(4); break;
                default: throw invalid("unsupported wire type");
            }
        }
    }

    @FunctionalInterface
    interface FrameSink {
        void accept(byte[] frame) throws IOException;
    }

    /** Handles frames split across any HTTP chunk boundaries, with a hard allocation bound. */
    static final class Framer {
        private int size, shift, used;
        private byte[] frame;

        void accept(ByteBuffer input, FrameSink sink) throws IOException {
            while (input.hasRemaining()) {
                if (frame == null) {
                    int b = input.get() & 255;
                    if (shift > 21) throw invalid("frame header overflow");
                    size |= (b & 127) << shift;
                    if (size > MAX_FRAME) throw invalid("frame size limit");
                    if ((b & 128) != 0) {
                        shift += 7;
                        continue;
                    }
                    frame = new byte[size];
                }
                int n = Math.min(input.remaining(), frame.length - used);
                input.get(frame, used, n);
                used += n;
                if (used == frame.length) {
                    byte[] complete = frame;
                    frame = null;
                    size = shift = used = 0;
                    sink.accept(complete);
                }
            }
        }

        boolean incomplete() { return frame != null || shift != 0; }
    }
}
