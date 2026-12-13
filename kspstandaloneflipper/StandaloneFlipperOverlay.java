package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import com.google.inject.Inject;

import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.components.LineComponent;
import net.runelite.client.ui.overlay.components.TitleComponent;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.util.Locale;

public final class StandaloneFlipperOverlay extends OverlayPanel {
    private static final Color ACCENT = new Color(184, 247, 4);
    private final StandaloneFlipperPlugin plugin;

    @Inject
    StandaloneFlipperOverlay(StandaloneFlipperPlugin plugin) {
        super(plugin);
        this.plugin = plugin;
        setPosition(OverlayPosition.TOP_LEFT);
    }

    @Override
    public Dimension render(Graphics2D graphics) {
        StandaloneFlipperScript script = plugin.getScript();
        if (script == null) return null;
        panelComponent.getChildren().clear();
        panelComponent.setPreferredSize(new Dimension(275, 0));
        title("KSP Standalone GE Flipper v" + StandaloneFlipperPlugin.VERSION, ACCENT);
        long seconds = script.runtimeSeconds();
        line(
                "Time running",
                String.format(
                        Locale.ROOT,
                        "%02d:%02d:%02d",
                        seconds / 3600,
                        seconds / 60 % 60,
                        seconds % 60),
                Color.WHITE);
        boolean automatic = script.executionEnabled();
        line("Mode", automatic ? "Automatic" : "Scan only", automatic ? ACCENT : Color.ORANGE);
        title("ACTIVITY", Color.LIGHT_GRAY);
        line("Session", script.sessionLine(), Color.LIGHT_GRAY);
        line(
                "Free spaces / GE stacks",
                script.freeInventory + " / " + script.tradeableStacks,
                Color.WHITE);
        wrapped(script.status(), Color.WHITE);
        line("Occupied / free", script.occupiedSlots() + " / " + script.freeSlots(), Color.WHITE);
        line("Owned offers", script.ownedSlots() + " / " + script.capacity, Color.WHITE);
        line(
                "Inventory",
                script.availableCoins() < 0 ? "Waiting for inventory" : gp(script.availableCoins()),
                Color.WHITE);
        title("CAPITAL & RECOVERY", Color.LIGHT_GRAY);
        String journal = script.journalStatus();
        wrapped("Journal • " + journal, journal.startsWith("Verified") ? Color.LIGHT_GRAY : Color.ORANGE);
        if (!journal.equals(script.recoveryStatus())) wrapped(script.recoveryStatus(), Color.WHITE);
        line(
                "Available to trade",
                script.availableCoins() < 0 ? "-" : gp(script.capital()),
                Color.WHITE);
        String blocker = script.entryBlocker();
        if (!blocker.isEmpty()) wrapped(blocker, Color.ORANGE);
        line(
                "Bank coins",
                script.bankCoins < 0 ? "Unavailable" : gp(script.bankCoins),
                Color.WHITE);
        SlotBook positions = script.book;
        line("Committed", gp(positions.reserved), Color.WHITE);
        int inventory = script.availableCoins();
        line(
                "Total managed",
                inventory < 0 ? "-" : gp(inventory + positions.managedExposure),
                Color.WHITE);
        if (positions.unresolved > 0)
            line("Committed in review", gp(positions.unresolved), Color.ORANGE);
        Trade trade = positions.open.size() == 1 ? positions.open.get(0) : null;
        if (positions.open.size() > 1) {
            title("MANAGED TRANSACTIONS", Color.LIGHT_GRAY);
            int shown = 0;
            for (Trade t : positions.open) {
                if (shown++ == 4) {
                    wrapped("+" + (positions.open.size() - 4) + " more in Managed slots", Color.LIGHT_GRAY);
                    break;
                }
                String name = t.name.length() > 15 ? t.name.substring(0, 14) + "…" : t.name;
                String slot = t.phase == Trade.Phase.HELD || t.recoveryHold() ? "–" : Integer.toString(t.slot + 1);
                line(
                        slot + " " + name,
                        (t.recoveryHold() ? "HOLD" : t.phase.name()) + " " + OfferTiming.exposure(t, System.currentTimeMillis()) + "m",
                        t.phase == Trade.Phase.REVIEW ? Color.ORANGE : ACCENT);
                line(
                        "Qty / bought / sold",
                        t.requested + " / " + t.purchased + " / " + t.sold,
                        Color.WHITE);
            }
        }
        if (trade != null) {
            wrapped(
                    trade.name + " " + (trade.recoveryHold() ? "HOLD" : trade.phase),
                    trade.phase == Trade.Phase.REVIEW ? Color.ORANGE : ACCENT);
            line(
                    "Slot / unchanged",
                    (trade.recoveryHold() ? "–" : trade.slot + 1)
                            + " / "
                            + Math.max(0, (System.currentTimeMillis() - trade.updated) / 1000)
                            + "s",
                    Color.WHITE);
            line(
                    "Qty / bought / sold",
                    trade.requested + " / " + trade.purchased + " / " + trade.sold,
                    Color.WHITE);
            line("Capital exposed", OfferTiming.exposure(trade, System.currentTimeMillis()) + " min",
                    Color.WHITE);
            if (trade.bankUnits > 0) {
                line("Bank sale limit", gp(trade.sell), Color.WHITE);
                line("Sale receipts", gp(trade.proceeds), Color.WHITE);
                line("Purchase cost", "Unknown", Color.LIGHT_GRAY);
            } else {
                line("Buy / sell limit", number(trade.buy) + " / " + number(trade.sell), Color.WHITE);
                if (trade.buyReprices > 0 || trade.reprices > 0)
                    line(
                            "Buy / sell reprices",
                            trade.buyReprices + " / " + trade.reprices,
                            Color.LIGHT_GRAY);
                line(
                        "Paid / collected GP",
                        number(trade.cost) + " / " + number(trade.proceeds),
                        Color.WHITE);
                line(
                        "Stock / invested GP",
                        trade.outstanding() + " / " + number(trade.invested()),
                        Color.WHITE);
                line(
                        "Estimated stock net",
                        gp(
                                (trade.sell - StandaloneFlipperStrategy.tax(trade.sell))
                                                * trade.outstanding()
                                        - trade.invested()),
                        Color.LIGHT_GRAY);
            }
        }
        if (script.showSession()) {
            History.Stats session = script.session;
            line(
                    "Realized / GP per hour",
                    number(session.net) + " / " + number(session.perHour(seconds)),
                    session.net < 0 ? Color.ORANGE : ACCENT);
        }
        if (script.showLifetime()) {
            line("Realized growth", script.growth, Color.WHITE);
            line("Realized drawdown", script.drawdown(), Color.WHITE);
            History.Stats lifetime = script.lifetime;
            line("Lifetime realized", gp(lifetime.net), lifetime.net < 0 ? Color.ORANGE : ACCENT);
            line(
                    "Flips / weighted ROI",
                    lifetime.count
                            + (lifetime.cost == 0
                                    ? " / —"
                                    : String.format(Locale.ROOT, " / %.2f%%", lifetime.weightedRoi())),
                    Color.WHITE);
        }
        if (positions.parked() > 0) line("Recovery holds", Integer.toString(positions.parked()), ACCENT);
        title("MARKET", Color.LIGHT_GRAY);
        wrapped(script.marketStatus(), Color.WHITE);
        long age = script.marketAgeSeconds();
        line(
                "Quote snapshot age",
                age < 0 ? "-" : age + "s",
                age > 180 ? Color.ORANGE : Color.WHITE);
        MarketScan snapshot = script.scan;
        MarketScan.Entry best = snapshot.best();
        boolean current = script.current(best);
        if (snapshot.time > 0 && (best == null || current))
            line("Scanned / eligible", snapshot.scanned + " / " + snapshot.eligible, Color.WHITE);
        if (positions.active.isEmpty() && current) {
            title("TOP OPPORTUNITY", ACCENT);
            wrapped(best.quote.name + " • " + best.quote.analysis.trend, Color.WHITE);
            line("Confidence / cycle", best.quote.confidence + "/100 • " + best.minutes() + " min",
                    Color.LIGHT_GRAY);
            line(
                    "Buy / sell GP",
                    number(best.prices.buy) + " / " + number(best.prices.sell),
                    Color.WHITE);
            line(
                    "Qty / limit left",
                    number(best.quantity) + " / " + number(best.remaining),
                    Color.WHITE);
            line(
                    "Est. net / GP per hour",
                    number(best.profit) + " / " + number(Math.round(best.hourly)),
                    ACCENT);
        } else if (positions.open.isEmpty())
            wrapped(best == null ? snapshot.filters : "Refreshing opportunities", Color.LIGHT_GRAY);
        return super.render(graphics);
    }

    private void wrapped(String value, Color color) {
        if (value == null || value.isEmpty()) {
            title("-", color);
            return;
        }
        String remaining = value;
        while (remaining.length() > 32) {
            int split = remaining.lastIndexOf(' ', 32);
            if (split <= 0) split = 32;
            title(remaining.substring(0, split), color);
            remaining = remaining.substring(split).trim();
        }
        if (!remaining.isEmpty()) title(remaining, color);
    }

    private void title(String value, Color color) {
        panelComponent.getChildren().add(TitleComponent.builder().text(value).color(color).build());
    }

    private void line(String label, String value, Color color) {
        panelComponent
                .getChildren()
                .add(LineComponent.builder().left(label).right(value).rightColor(color).build());
    }

    private static String number(long value) {
        return String.format(Locale.US, "%,d", value);
    }

    private static String gp(long value) {
        return number(value) + " GP";
    }
}
