package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.io.IOException;
import java.nio.file.*;
import java.util.Properties;

public final class JournalIntegrityTest {
    private static final long NOW = 1800000000000L;

    private static Path file(Path dir) throws IOException {
        try (var files = Files.list(dir)) {
            return files.filter(f -> f.toString().endsWith(".properties")).findFirst().orElseThrow();
        }
    }

    private static void blocked(StandaloneFlipperJournal journal) throws Exception {
        try {
            journal.startup(new BuyLimits(), NOW);
            throw new AssertionError("Unsafe startup");
        } catch (IOException expected) {
            assert journal.integrity().startsWith("Blocked");
        }
    }

    public static void main(String[] args) throws Exception {
        Path dir = Files.createTempDirectory("integrity");
        var journal = new StandaloneFlipperJournal(dir, "Player");
        assert journal.startup(new BuyLimits(), NOW).trades.isEmpty();
        Trade trade = new Trade(42, "Rune", 100, 10, 15, 0);
        trade.created = trade.updated = NOW - 2000;
        var intent = trade.snapshot();
        journal.save(intent);
        Path primary = file(dir);
        Path mirror = Path.of(primary + ".mirror");
        Path head = Path.of(primary + ".head");
        byte[] old = Files.readAllBytes(primary);
        trade.dispatched = true;
        trade.observe(new Trade.Offer(42, 0, 100, 35, 10, 350, "BUYING"));
        trade.updated = NOW - 1000;
        journal.save(trade.snapshot(), intent);
        byte[] latest = Files.readAllBytes(mirror);
        Files.write(primary, old); // Interrupted after the commit marker changed.
        var restart = new StandaloneFlipperJournal(dir, "PLAYER");
        BuyLimits limits = new BuyLimits();
        var state = restart.startup(limits, NOW);
        assert restart.integrity().startsWith("Restored");
        assert state.last.equals(trade.snapshot()) && state.trades.size() == 1;
        assert limits.remaining(42, 100, NOW) == 65 && restart.load().equals(state.last);
        try (var files = Files.list(dir)) {
            assert files.anyMatch(f -> f.toString().contains(".damaged-"));
        }
        Files.writeString(primary, "state=BUYING\nitemId=42\n");
        try {
            restart.load();
            throw new AssertionError("Legacy replacement bypassed receipt");
        } catch (IOException expected) {
            assert restart.startup(new BuyLimits(), NOW).last.equals(state.last);
        }
        Files.delete(primary);
        assert restart.startup(new BuyLimits(), NOW).last.equals(state.last);
        Files.writeString(mirror, "truncated");
        assert restart.startup(new BuyLimits(), NOW).last.equals(state.last);
        assert Files.size(mirror) > 100;
        Files.writeString(primary, "bad");
        Files.write(mirror, old);
        blocked(restart);
        assert Files.readString(primary).equals("bad");
        Files.write(mirror, latest);
        var other = new StandaloneFlipperJournal(dir, "Other");
        other.save(trade.snapshot());
        Path otherFile;
        try (var files = Files.list(dir)) {
            otherFile = files.filter(p -> !p.equals(primary) && p.toString().endsWith(".properties"))
                    .findFirst().orElseThrow();
        }
        Files.copy(mirror, Path.of(otherFile + ".mirror"), StandardCopyOption.REPLACE_EXISTING);
        Files.copy(head, Path.of(otherFile + ".head"), StandardCopyOption.REPLACE_EXISTING);
        Files.delete(otherFile);
        blocked(other);
        byte[] receipt = Files.readAllBytes(head);
        Files.writeString(head, "invalid");
        blocked(restart);
        Files.delete(head);
        blocked(restart);
        Files.write(head, receipt);
        assert restart.startup(new BuyLimits(), NOW).last.equals(state.last);
        try {
            restart.save(intent, intent);
            throw new AssertionError("Overwrote newer state");
        } catch (IOException expected) {
            assert restart.load().equals(state.last);
        }
        var transfers = Files.createTempDirectory("funding");
        var bank = new StandaloneFlipperJournal(transfers, "Player");
        Properties pending = new SessionPolicy.Withdrawal(100, 900, 400, NOW).snapshot("BANK_PENDING");
        bank.save(pending);
        Files.delete(file(transfers));
        var resumed = bank.startup(new BuyLimits(), NOW + 86400000);
        assert resumed.confirmedFunding == 0;
        assert SessionPolicy.Withdrawal.restore(resumed.last).check(500, 500, NOW + 86400000)
                == SessionPolicy.Receipt.CONFIRMED;
        System.out.println("Journal generations, damaged files, account isolation and pending funding passed");
    }
}
