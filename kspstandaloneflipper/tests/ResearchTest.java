package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.nio.file.*;
import java.util.*;
import javax.swing.SwingUtilities;
import java.awt.image.BufferedImage;

public final class ResearchTest {
    public static void main(String[] args) throws Exception {
        long now = 1800000000000L;
        Research r = new Research();
        r.sample(now - 60000, 1000, -1, 0);
        r.sample(now, 500, 300, 500);
        Path dir = Files.createTempDirectory("report");
        var journal = new StandaloneFlipperJournal(dir, "Player");
        Trade t = new Trade(558, "Mind rune", 100, 5, 6, 0);
        t.created = now - 100000;
        t.updated = now;
        t.phase = Trade.Phase.COMPLETE;
        t.purchased = t.sold = 100;
        t.cost = 500;
        t.saleValue = t.proceeds = 550;
        t.estimatedMinutes = 3;
        t.estimatedNet = 100;
        journal.save(t.snapshot());
        Trade review = new Trade(554, "Fire rune", 50, 5, 6, 1);
        review.review(OrphanRecovery.MISSING);
        journal.save(review.snapshot());
        var v = new StandaloneFlipperScript.View();
        v.offers.put(1, new Trade.Offer(999, 1, 1, 0, 5, 0, "BUYING"));
        var trades = List.of(t, review);
        Research.Report data;
        try (var feed = new StandaloneFlipperMarket(path -> { throw new java.io.IOException(); },
                () -> now, new MarketTape(dir))) {
            feed.refresh();
            var input = new Research.Input(r, now, trades, new SlotBook(trades), v, feed, journal, "test");
            data = input.build(558, 1000);
        }
        assert data.text.toString().contains("failed 1");
        assert data.text.toString().contains("matching GE false");
        assert data.text.toString().contains("bank unverified");
        assert data.text.toString().contains("Unknown   1 flips");
        assert data.drops.equals(List.of(0L)) && data.errors.equals(List.of(-50L));
        assert data.utilization.equals(List.of(0L,50L)) && data.bank.equals(List.of(300L));
        assert Arrays.stream(data.heat).flatMapToLong(Arrays::stream).sum() == 50;
        assert journal.load().equals(review.snapshot());
        SwingUtilities.invokeAndWait(() -> {
            ResearchPanel.Charts chart = new ResearchPanel.Charts();
            chart.report = data;
            chart.setSize(950, 620);
            var g = new BufferedImage(950,620,BufferedImage.TYPE_INT_RGB).createGraphics();
            try { chart.paint(g); } finally { g.dispose(); }
        });
    }
}
