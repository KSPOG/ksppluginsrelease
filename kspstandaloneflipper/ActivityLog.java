package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Bounded, process-local activity feed for the compact sidebar.
 * Detailed operational logs remain in the normal SLF4J client log.
 */
final class ActivityLog {
    private static final int CAPACITY = 100;
    private static final long DEDUPLICATION_WINDOW_MS = 5_000L;
    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("HH:mm:ss", Locale.ROOT);
    private static final ArrayDeque<Event> EVENTS = new ArrayDeque<>();

    private ActivityLog() { }

    static synchronized void record(String category, String severity, String message, int itemId) {
        String safeCategory = clean(category, 24);
        String safeSeverity = clean(severity, 12).toUpperCase(Locale.ROOT);
        String safeMessage = clean(message, 180);
        if (safeMessage.isEmpty()) return;

        long now = System.currentTimeMillis();
        Event previous = EVENTS.peekLast();
        if (previous != null && previous.same(safeCategory, safeSeverity, safeMessage, itemId)
                && now >= previous.timestamp && now - previous.timestamp <= DEDUPLICATION_WINDOW_MS) {
            EVENTS.removeLast();
            EVENTS.addLast(new Event(now, safeCategory, safeSeverity, safeMessage, itemId,
                    previous.repetitions + 1));
            return;
        }

        EVENTS.addLast(new Event(now, safeCategory, safeSeverity, safeMessage, itemId, 1));
        while (EVENTS.size() > CAPACITY) EVENTS.removeFirst();
    }

    static synchronized List<String> recent(int limit) {
        int count = Math.max(0, Math.min(limit, EVENTS.size()));
        List<Event> snapshot = new ArrayList<>(EVENTS);
        List<String> result = new ArrayList<>(count);
        for (int i = snapshot.size() - count; i < snapshot.size(); i++) {
            Event event = snapshot.get(i);
            String time = TIME.format(Instant.ofEpochMilli(event.timestamp).atZone(ZoneId.systemDefault()));
            String item = event.itemId > 0 ? " item=" + event.itemId : "";
            String repeats = event.repetitions > 1 ? " (x" + event.repetitions + ")" : "";
            result.add(time + " [" + event.severity + "] " + event.category + item
                    + " - " + event.message + repeats);
        }
        return List.copyOf(result);
    }

    private static String clean(String value, int maxLength) {
        if (value == null) return "";
        String safe = value.replaceAll("[\\p{Cntrl}&&[^\\r\\n\\t]]", " ")
                .replaceAll("(?i)(token|password|authorization|secret)\\s*[:=]\\s*\\S+", "$1=[redacted]")
                .replaceAll("\\s+", " ").trim();
        return safe.length() <= maxLength ? safe : safe.substring(0, maxLength - 1) + "…";
    }

    static synchronized void clearForTest() {
        EVENTS.clear();
    }

    static synchronized int sizeForTest() {
        return EVENTS.size();
    }

    private static final class Event {
        final long timestamp;
        final String category;
        final String severity;
        final String message;
        final int itemId;
        final int repetitions;

        Event(long timestamp, String category, String severity, String message,
                int itemId, int repetitions) {
            this.timestamp = timestamp;
            this.category = category;
            this.severity = severity;
            this.message = message;
            this.itemId = itemId;
            this.repetitions = repetitions;
        }

        boolean same(String category, String severity, String message, int itemId) {
            return this.category.equals(category) && this.severity.equals(severity)
                    && this.message.equals(message) && this.itemId == itemId;
        }
    }
}
