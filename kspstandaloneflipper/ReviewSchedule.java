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

    private final Map<String, Delay> matchingDelays = new HashMap<>();

    void clear() {
        delays.clear();
        matchingDelays.clear();
    }

    private static String offerEvidence(Trade t, StandaloneFlipperScript.View v) {
        StringBuilder key = new StringBuilder();
        key.append(t.reason).append(':').append(v.name).append(':')
                .append(v.inventory.getOrDefault(t.item, 0)).append(':')
                .append(v.occupied.contains(t.item));
        v.offers.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
            Trade.Offer offer = entry.getValue();
            if (entry.getKey() == t.slot || offer.item == t.item)
                key.append(':').append(offer.slot).append(':').append(offer.item)
                        .append(':').append(offer.quantity).append(':').append(offer.price)
                        .append(':').append(offer.filled).append(':').append(offer.value)
                        .append(':').append(offer.state);
        });
        return key.toString();
    }

    void deferMatching(Trade t, StandaloneFlipperScript.View v, long now) {
        matchingDelays.put(t.id, new Delay(t, v.world, now, offerEvidence(t, v)));
    }

    Map<String, Long> schedulingDelays(SlotBook book, StandaloneFlipperScript.View v,
            long now, Map<String, Long> otherDelays) {
        Map<String, Long> result = new HashMap<>(otherDelays);
        matchingDelays.entrySet().removeIf(entry -> {
            Trade t = book.open.stream().filter(candidate -> candidate.id.equals(entry.getKey())
                    && candidate.phase == Trade.Phase.REVIEW).findFirst().orElse(null);
            Delay d = entry.getValue();
            if (t == null || d.world != v.world || d.updated != t.updated
                    || now < d.at || now - d.at >= 60000
                    || !d.reason.equals(offerEvidence(t, v))) return true;
            result.merge(t.id, d.at + 60000, Math::max);
            return false;
        });
        return result;
    }

    void retain(SlotBook positions) {
        matchingDelays.keySet().removeIf(id -> positions.open.stream()
                .noneMatch(t -> t.phase == Trade.Phase.REVIEW && id.equals(t.id)));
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
