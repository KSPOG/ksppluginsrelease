package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.HashMap;
import java.util.Map;

/** Cooldowns belong to the exact reviewed transaction, world and observation. */
final class ReviewSchedule {
    private static final class Delay {
        final long updated, at;
        final int world;
        final String reason;

        Delay(Trade t, int world, long now, String reason) {
            updated = t.updated;
            this.world = world;
            at = now;
            this.reason = reason;
        }
    }

    private final Map<String, Delay> delays = new HashMap<>();

    void clear() { delays.clear(); }

    void retain(SlotBook positions) {
        delays.keySet().removeIf(id -> positions.open.stream()
                .noneMatch(t -> t.phase == Trade.Phase.REVIEW && id.equals(t.id)));
    }

    void defer(Trade t, int world, long now, String reason) {
        delays.put(t.id, new Delay(t, world, now, reason));
    }

    String pending(Trade t, int world, long now) {
        Delay d = delays.get(t.id);
        if (d == null) return null;
        if (world == d.world && t.updated == d.updated && now >= d.at && now - d.at < 60000)
            return d.reason;
        delays.remove(t.id);
        return null;
    }
}
