package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.Objects;

/** Worker-owned GE return. Login permission and GE readiness have separate lifetimes. */
final class ExchangeReturn {
    enum Step { IDLE, WAIT, OPEN, RECONCILE, RESUME }

    private Object profile;
    private int world, attempts;
    private long retryAt, openedAt;
    private boolean checking;
    String reason = "";

    void start(Object expected, int expectedWorld) {
        clear();
        profile = Objects.requireNonNull(expected);
        world = expectedWorld;
        reason = "Waiting for client data";
    }

    boolean pending() {
        return profile != null;
    }

    boolean matches(Object current, int currentWorld) {
        return pending() && profile.equals(current) && world == currentWorld;
    }

    void clear() {
        profile = null;
        world = attempts = 0;
        retryAt = openedAt = 0;
        checking = false;
        reason = "";
    }

    private Step waitFor(String message) {
        reason = message;
        return Step.WAIT;
    }

    Step advance(Object current, StandaloneFlipperScript.View view, SlotBook book,
            long now, boolean exchangeOpen, String blocker) {
        if (!pending()) return Step.IDLE;
        if (!profile.equals(current)) return waitFor("Waiting for original login profile");
        if (view == null || view.world != world) return waitFor("Waiting for world " + world);
        if (blocker != null) {
            openedAt = 0;
            return waitFor(blocker);
        }
        if (checking && !exchangeOpen && !book.open.isEmpty()
                && book.open.stream().noneMatch(Trade::collecting)) {
            checking = false;
            attempts = 0;
            retryAt = 0;
        }
        if (!checking) {
            if (!exchangeOpen) {
                openedAt = 0;
                if (now < retryAt) return waitFor("Waiting for GE to open");
                if (attempts >= 3) return waitFor("Open the GE manually to resume");
                attempts++;
                retryAt = now + 5000;
                reason = "Reopening GE - attempt " + attempts + " of 3";
                return Step.OPEN;
            }
            // Never use the pre-open snapshot to classify missing slots after login.
            if (openedAt == 0 || now < openedAt) openedAt = now;
            if (now - openedAt < 750) return waitFor("Checking managed offers");
            for (Trade t : book.open) {
                if ((t.buying() || t.phase == Trade.Phase.SELLING)
                        && !view.offers.containsKey(t.slot) && now - openedAt < 10000)
                    return waitFor("Waiting for GE slot " + (t.slot + 1) + " to load");
            }
            checking = true;
        }
        // The ordinary scheduler owns all mutations, including terminal collections.
        // A collection may close the GE, so do not interrupt it to reopen the widget.
        for (Trade t : book.open) {
            if (t.phase == Trade.Phase.REVIEW || t.phase == Trade.Phase.HELD) continue;
            if (!SessionPolicy.same(t, view.offers.get(t.slot))
                    || view.inventory.containsKey(t.item)
                    || view.offers.values().stream().anyMatch(o -> o.item == t.item && o.slot != t.slot)) {
                reason = "Reconciling slot " + (t.slot + 1) + " - " + t.name;
                return Step.RECONCILE;
            }
        }
        clear();
        return Step.RESUME;
    }
}
