package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import static net.runelite.client.plugins.microbot.kspstandaloneflipper.OrphanRecovery.Action.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.function.Consumer;

public final class OrphanRecoveryTest {
    private static final long NOW = 1800000000000L;

    private static Trade missing() {
        Trade t = new Trade(1119, "Steel platebody", 125, 1100, 1200, 1);
        t.created = NOW - 900000;
        t.updated = NOW - 801000;
        t.openingCapital = 370973;
        t.dispatched = true;
        t.review("Missing offer or unexpected stock");
        return t;
    }

    private static StandaloneFlipperScript.View view() {
        StandaloneFlipperScript.View v = new StandaloneFlipperScript.View();
        v.capacity = 3;
        v.coins = 370973;
        v.name = "Test";
        v.world = 301;
        return v;
    }

    private static OrphanRecovery verifyExchange(Trade t, StandaloneFlipperScript.View v) {
        OrphanRecovery r = new OrphanRecovery(t, v.name, v.world, NOW, 0, 1000000);
        assert r.observe(t, v, NOW, false, false, false) == OPEN_GE;
        assert r.observe(t, v, NOW + 1000, false, false, false) == WAIT;
        assert r.observe(t, v, NOW + 2000, true, false, false) == WAIT;
        assert r.observe(t, v, NOW + 3000, true, false, false) == WAIT;
        assert r.observe(t, v, NOW + 5000, true, false, false) == CLOSE_GE;
        assert r.observe(t, v, NOW + 6000, false, false, false) == OPEN_BANK;
        assert r.observe(t, v, NOW + 7000, false, true, false) == WAIT;
        v.bank = 1234;
        assert r.observe(t, v, NOW + 8000, false, true, true) == WAIT;
        assert r.observe(t, v, NOW + 9000, false, true, true) == WAIT;
        return r;
    }

    private static void recover() throws Exception {
        Path dir = Files.createTempDirectory("orphan");
        StandaloneFlipperJournal journal = new StandaloneFlipperJournal(dir, "Test");
        Properties legacy = missing().snapshot();
        com.google.gson.JsonObject json =
                new com.google.gson.JsonParser()
                        .parse(legacy.getProperty("trade"))
                        .getAsJsonObject();
        json.remove("submissionCoins");
        json.remove("orphanRecovered");
        legacy.setProperty("trade", json.toString());
        journal.save(legacy);
        Trade t = Trade.read(journal.load());
        StandaloneFlipperScript.View v = view();
        OrphanRecovery r = verifyExchange(t, v);
        assert r.observe(t, v, NOW + 11000, false, true, true) == ARCHIVE;
        r.archive(t);
        t.updated = NOW + 11000;
        journal.save(t.snapshot(), legacy);
        assert t.finished() && t.orphanRecovered && t.phase == Trade.Phase.ARCHIVED;
        assert !OrphanRecovery.eligible(t) && t.reason.contains(OrphanRecovery.MISSING);
        assert t.cooldownUntil(15) == t.updated + 900000;
        try {
            r.archive(t);
            throw new AssertionError("repeat archive");
        } catch (IllegalStateException expected) {
        }
        StandaloneFlipperJournal restart = new StandaloneFlipperJournal(dir, "TEST");
        BuyLimits limits = new BuyLimits();
        StandaloneFlipperJournal.Snapshot restored = restart.restore(limits, t.updated);
        assert Trade.read(restored.last).finished() && restored.trades.size() == 1;
        assert restored.trades.get(t.id).cooldownUntil(15) == t.updated + 900000;
        assert new History.Stats(restored.trades.values(), 0).count == 0;
        assert limits.remaining(t.item, 125, t.updated) == 125;
        try {
            journal.save(legacy, legacy);
            throw new AssertionError("stale writer");
        } catch (java.io.IOException expected) {
        }
        Properties data = new Properties();
        try (java.util.stream.Stream<Path> files = Files.list(dir);
                java.io.InputStream in =
                        Files.newInputStream(
                                files.filter(p -> p.toString().endsWith(".properties"))
                                        .findFirst()
                                        .orElseThrow())) {
            data.load(in);
        }
        Properties compact =
                StandaloneFlipperJournal.compact(data, t.updated + BuyLimits.WINDOW + 1);
        assert compact.getProperty("record.0.trade").equals(legacy.getProperty("trade"));
        assert "ARCHIVED".equals(compact.getProperty("record.1.state"));
    }

    private static void conflict(Consumer<StandaloneFlipperScript.View> change) {
        Trade t = missing();
        StandaloneFlipperScript.View v = view();
        OrphanRecovery r = verifyExchange(t, v);
        change.accept(v);
        assert r.observe(t, v, NOW + 11000, false, true, true) == MANUAL;
        assert r.observe(t, v, NOW + 12000, false, true, true) == MANUAL;
        try {
            r.archive(t);
            throw new AssertionError("conflict archived");
        } catch (IllegalStateException expected) {
        }
        assert t.phase == Trade.Phase.REVIEW;
    }

    private static void guards() {
        conflict(v -> v.inventory.put(1119, 1));
        conflict(v -> v.bankItems.put(1119, 1L));
        conflict(v -> v.coins--);
        conflict(v -> v.bank++);
        conflict(v -> v.name = "Other");
        conflict(v -> v.world++);
        conflict(v -> v.occupied.add(1119));
        conflict(v -> v.offers.put(2, new Trade.Offer(1119, 2, 1, 0, 100, 0, "BUYING")));
        Trade t = missing();
        StandaloneFlipperScript.View v = view();
        OrphanRecovery r = verifyExchange(t, v);
        assert r.observe(t, v, NOW + 11000, false, true, false) == WAIT;
        assert r.observe(t, v, NOW + 12000, false, true, true) == WAIT;
        assert r.observe(t, v, NOW + 60000, false, true, true) == MANUAL;
        r = new OrphanRecovery(t, v.name, v.world, NOW, 0, 370973);
        assert r.observe(t, v, NOW, true, false, false) == MANUAL;
        t.openingCapital = 0;
        r = new OrphanRecovery(t, v.name, v.world, NOW, 0, 1000000);
        assert r.observe(t, v, NOW, true, false, false) == MANUAL;
        t.submissionCoins = 370973;
        t.updated = NOW;
        r = new OrphanRecovery(t, v.name, v.world, NOW, 500, 1000);
        assert r.observe(t, v, NOW, false, false, false) == WAIT;
        assert r.observe(t, v, NOW + 15000, false, false, false) == OPEN_GE;
        t.cost = 10;
        assert !OrphanRecovery.eligible(t);
        t = missing();
        t.purchased = 1;
        assert !OrphanRecovery.eligible(t);
        t = missing();
        t.terminal = "CANCELLED_BUY";
        assert !OrphanRecovery.eligible(t);
        t = missing();
        t.reason = "Buy dispatch uncertain";
        assert !OrphanRecovery.eligible(t);
        t = missing();
        t.abortSent = true;
        assert !OrphanRecovery.eligible(t);
    }

    public static void main(String[] args) throws Exception {
        recover();
        guards();
        System.out.println(
                "Steel platebody zero-fill recovery, conflict guards, journal retention and"
                    + " cooldown passed");
    }
}
