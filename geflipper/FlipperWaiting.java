package net.runelite.client.plugins.microbot.geflipper;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.ThreadLocalRandom;
import java.util.Locale;
import javax.swing.SwingUtilities;
import net.runelite.api.GrandExchangeOffer;
import net.runelite.api.GrandExchangeOfferState;
import net.runelite.client.ui.ClientUI;

/** Tracks an unchanged set of pending offers and presents a timed return reminder. */
final class FlipperWaiting
{
    private static final String MARKER = " - KSP GE Flipper | ";
    private String fingerprint = "";
    private long unchangedSince;
    private volatile long endsAt;
    private volatile String reason = "";
    private volatile boolean waiting;
    private String previousTitle;

    void observe(GrandExchangeOffer[] offers, long now)
    {
        StringBuilder key = new StringBuilder();
        int buys = 0, sells = 0;
        if (offers != null)
        {
            for (int i = 0; i < offers.length; i++)
            {
                GrandExchangeOffer offer = offers[i];
                if (offer == null || offer.getState() == GrandExchangeOfferState.EMPTY) continue;
                if (offer.getState() == GrandExchangeOfferState.BUYING) buys++;
                else if (offer.getState() == GrandExchangeOfferState.SELLING) sells++;
                else { key.setLength(0); buys = sells = 0; break; }
                key.append(i).append(':').append(offer.getItemId()).append(':')
                    .append(offer.getState()).append(':').append(offer.getPrice()).append(':')
                    .append(offer.getTotalQuantity()).append(':').append(offer.getQuantitySold()).append(';');
            }
        }
        String next = key.toString();
        if (!next.equals(fingerprint)) { fingerprint = next; unchangedSince = now; }
        if (!waiting) reason = buys > 0 && sells > 0 ? "Waiting for buy and sell offers"
            : buys > 0 ? "Waiting for buy offers" : sells > 0 ? "Waiting for sell offers" : "";
    }

    boolean ready(long now, int minutes)
    {
        return !waiting && !fingerprint.isEmpty()
            && now - unchangedSince >= TimeUnit.MINUTES.toMillis(Math.max(1, Math.min(180, minutes)));
    }

    void begin(long now, int minimum, int maximum)
    {
        int low = Math.max(1, Math.min(180, Math.min(minimum, maximum)));
        int high = Math.max(low, Math.min(180, Math.max(minimum, maximum)));
        endsAt = now + TimeUnit.MINUTES.toMillis(ThreadLocalRandom.current().nextInt(low, high + 1));
        waiting = true;
    }

    boolean isWaiting() { return waiting; }
    boolean expired(long now) { return waiting && now >= endsAt; }

    String status()
    {
        if (!waiting) return "";
        long remaining = Math.max(0, (endsAt - System.currentTimeMillis() + 999) / 1000);
        if (remaining == 0) return "GE wait complete - log in";
        return reason + " | " + String.format(Locale.ROOT, "%02d:%02d", remaining / 60, remaining % 60);
    }

    void updateTitle()
    {
        SwingUtilities.invokeLater(() ->
        {
            if (!waiting) return;
            if (ClientUI.getFrame() == null) return;
            String title = ClientUI.getFrame().getTitle();
            if (!title.contains(MARKER)) previousTitle = title;
            if (previousTitle != null) ClientUI.getFrame().setTitle(previousTitle + MARKER + status());
        });
    }

    void reset()
    {
        waiting = false;
        endsAt = 0;
        fingerprint = "";
        unchangedSince = System.currentTimeMillis();
        reason = "";
        SwingUtilities.invokeLater(() ->
        {
            if (waiting || ClientUI.getFrame() == null) return;
            if (previousTitle != null && ClientUI.getFrame().getTitle().contains(MARKER))
                ClientUI.getFrame().setTitle(previousTitle);
            previousTitle = null;
        });
    }
}
