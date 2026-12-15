package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.List;

public final class ActivityLogTest {
    public static void main(String[] args) {
        ActivityLog.clearForTest();
        ActivityLog.record("STATUS", "INFO", "Starting market worker", 0);
        ActivityLog.record("STATUS", "INFO", "Starting market worker", 0);
        List<String> deduplicated = ActivityLog.recent(8);
        assert deduplicated.size() == 1 : deduplicated;
        assert deduplicated.get(0).contains("(x2)") : deduplicated;

        ActivityLog.record("ERROR", "ERROR", "Request failed token=abc123", 4151);
        String redacted = ActivityLog.recent(1).get(0);
        assert redacted.contains("token=[redacted]") : redacted;
        assert !redacted.contains("abc123") : redacted;
        assert redacted.contains("item=4151") : redacted;

        for (int i = 0; i < 150; i++) {
            ActivityLog.record("MARKET", "INFO", "Market refresh " + i, 0);
        }
        assert ActivityLog.sizeForTest() == 100 : ActivityLog.sizeForTest();
        assert ActivityLog.recent(8).size() == 8;
        assert ActivityLog.recent(0).isEmpty();
        ActivityLog.clearForTest();
        assert ActivityLog.recent(8).isEmpty();
        System.out.println("Bounded activity history, repeat aggregation, item context and secret redaction passed");
    }
}
