package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import com.google.gson.JsonParser;

import java.nio.file.*;
import java.util.*;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;

public final class HardeningTest {
    private static Trade purchase() {
        Trade t = new Trade(42, "Item", 10, 100, 150, 1);
        t.observe(new Trade.Offer(42, 1, 10, 4, 100, 390, "CANCELLED_BUY"));
        t.beginCollection(100);
        return Trade.read(t.snapshot());
    }

    private static Trade sale() {
        Trade t = purchase();
        t.settle(4, 710);
        assert t.phase == Trade.Phase.HELD;
        t.beginSale(2, 150);
        t.observe(new Trade.Offer(42, 2, 4, 4, 150, 600, "SOLD"));
        t.beginCollection(710);
        return Trade.read(t.snapshot());
    }

    private static void settlement() throws Exception {
        Trade t = purchase();
        t.settle(4, 709);
        assert t.phase == Trade.Phase.REVIEW;
        t = sale();
        t.settle(0, 1297);
        assert t.phase == Trade.Phase.REVIEW;
        t = sale();
        StandaloneFlipperJournal journal =
                new StandaloneFlipperJournal(Files.createTempDirectory("partial"), "test");
        journal.save(t.snapshot());
        t.settle(0, 1298);
        assert t.phase == Trade.Phase.COMPLETE && t.partial && t.sold == 4 && t.requested == 10;
        journal.save(t.snapshot());
        journal.save(t.snapshot());
        History.Stats stats = new History.Stats(journal.history().values(), 0);
        assert stats.count == 1 && stats.net == 198 && stats.cost == 390 && stats.proceeds == 588;
        assert Trade.read(journal.load()).tax == 12;
        t = purchase();
        t.settle(4, 710);
        t.beginSale(2, 150);
        t.observe(new Trade.Offer(42, 2, 4, 2, 150, 300, "CANCELLED_SELL"));
        t.abortSent = true;
        t.abortAt = 1;
        t.beginCollection(710);
        t.settle(2, 1004, 2);
        t.beginSale(1, 140);
        t.observe(new Trade.Offer(42, 1, 2, 2, 140, 280, "SOLD"));
        t.beginCollection(1004);
        t.settle(0, 1280);
        assert Trade.read(t.snapshot()).phase == Trade.Phase.COMPLETE
                && t.net() == 180
                && t.tax == 10;
        Trade bad = new Trade(42, "Item", 10, 100, 150, 1);
        bad.observe(new Trade.Offer(42, 1, 10, 2, 100, 100, "BUYING"));
        bad.observe(new Trade.Offer(42, 1, 10, 3, 100, 250, "BUYING"));
        assert bad.phase == Trade.Phase.REVIEW;
    }

    private static void compact() throws Exception {
        Path dir = Files.createTempDirectory("compact");
        StandaloneFlipperJournal journal = new StandaloneFlipperJournal(dir, "test");
        long now = System.currentTimeMillis();
        Trade t = new Trade(42, "Item", 10, 100, 150, 1);
        for (int i = 0; i < 256; i++) {
            t.updated = now - 10000 + i;
            if (i == 1) t.observe(new Trade.Offer(42, 1, 10, 3, 100, 300, "BUYING"));
            if (i == 100) t.observe(new Trade.Offer(42, 1, 10, 7, 100, 700, "BUYING"));
            journal.save(t.snapshot());
        }
        Properties before = journal.load();
        t.updated = now;
        journal.save(t.snapshot(), before);
        Path file;
        try (java.util.stream.Stream<Path> files = Files.list(dir)) {
            file =
                    files.filter(path -> path.toString().endsWith(".properties"))
                            .findFirst()
                            .orElseThrow();
        }
        Properties raw = new Properties();
        try (java.io.InputStream in = Files.newInputStream(file)) {
            raw.load(in);
        }
        assert "4".equals(raw.getProperty("count")) : raw.getProperty("count");
        assert journal.load().equals(t.snapshot());
        BuyLimits limits = new BuyLimits();
        assert journal.history(limits, now).size() == 1;
        assert limits.remaining(42, 10, now) == 3;
        assert limits.remaining(42, 10, now - 9999 + BuyLimits.WINDOW) == 6;
        assert limits.remaining(42, 10, now - 9900 + BuyLimits.WINDOW) == 10;
        assert "1"
                .equals(
                        StandaloneFlipperJournal.compact(raw, now + BuyLimits.WINDOW)
                                .getProperty("count"));
        try {
            journal.save(before, before);
            throw new AssertionError("stale writer");
        } catch (java.io.IOException expected) {
        }
    }

    private static void market() {
        int[] calls = {0};
        long now = System.currentTimeMillis() / 1000;
        try (StandaloneFlipperMarket feed =
                new StandaloneFlipperMarket(
                        path -> {
                            JsonParser parser = new JsonParser();
                            if ("mapping".equals(path)) {
                                if (++calls[0] == 1) return parser.parse("[]");
                                return parser.parse(
                                        "[null,false,{id:42,name:'Item',limit:20,members:false}]");
                            }
                            if ("latest".equals(path))
                                return parser.parse(
                                        "{data:{42:{low:100,high:150,highTime:"
                                                + now
                                                + ",lowTime:"
                                                + now
                                                + "}}}");
                            return parser.parse(
                                    "{timestamp:"
                                            + now
                                            + ",data:{42:{highPriceVolume:1000,lowPriceVolume:500}}}");
                        })) {
            feed.refresh();
            assert feed.quotes().isEmpty();
            feed.refresh();
            assert calls[0] == 2 && feed.quote(42) != null;
        }
    }

    private static void recovery() {
        SessionPolicy.Workers workers = new SessionPolicy.Workers();
        long first = workers.start();
        assert workers.start() == 0 && workers.enter(first) && workers.stop();
        long second = workers.start();
        assert !workers.enter(second);
        workers.leave();
        assert !workers.enter(first) && workers.enter(second);
        workers.leave();
        assert workers.stop() && !workers.enter(second);
        SessionPolicy.Withdrawal w = new SessionPolicy.Withdrawal(50, 500, 200, 0);
        assert w.reconcile(250, 500, 30000) == SessionPolicy.Receipt.PENDING;
        assert w.reconcile(250, 300, 31000) == SessionPolicy.Receipt.CONFIRMED;
        assert w.reconcile(250, 500, 34000) == SessionPolicy.Receipt.MISMATCH;
        assert SessionPolicy.invalid(new StandaloneFlipperConfig() {}) == null;
        assert SessionPolicy.invalid(
                        new StandaloneFlipperConfig() {
                            public int reserve() {
                                return -1;
                            }
                        })
                != null;
        assert SessionPolicy.invalid(
                        new StandaloneFlipperConfig() {
                            public String excludedIds() {
                                return "42,bad";
                            }
                        })
                != null;
        assert SessionPolicy.invalid(
                        new StandaloneFlipperConfig() {
                            public int maxQuantity() {
                                return 0;
                            }
                        })
                != null;
    }

    private static void dashboard() {
        DefaultTableModel model = History.readOnly("ID", "Net");
        int[] events = {0};
        model.addTableModelListener(e -> events[0]++);
        Object[][] data = {{2, 5}, {1, 9}};
        History.refreshRows(model, data);
        events[0] = 0;
        History.refreshRows(model, data);
        assert events[0] == 0;
        History.refreshRows(model, new Object[][] {{2, 8}, {1, 9}});
        assert events[0] == 1 && model.getValueAt(0, 1).equals(8);
        History.refreshRows(model, new Object[0][]);
        assert model.getRowCount() == 0;
    }

    public static void main(String[] args) throws Exception {
        settlement();
        compact();
        market();
        recovery();
        SwingUtilities.invokeAndWait(HardeningTest::dashboard);
        System.out.println(
                "Partial accounting, compaction, market recovery, lifecycle, validation and"
                    + " dashboard refresh passed");
    }
}
