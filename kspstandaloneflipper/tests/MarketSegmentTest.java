package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.*;
import java.nio.file.Files;
import java.io.*;
import java.util.zip.GZIPOutputStream;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.ResearchSignalTest.NOW;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.RiskModelTest.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.CapitalRiskTest.policyFor;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperMarket.Quote;

public final class MarketSegmentTest {
    private static List<Quote> mixed(long now, int freeCrashes, int memberCrashes) {
        List<Quote> rows = batch(now, freeCrashes);
        for (var q : batch(now, memberCrashes))
            rows.add(new Quote(q.id + 20, "Member " + q.id, true, q.limit, q.low, q.high,
                    q.volume, q.lowTime, q.highTime, 0, 90, 90, q.analysis));
        return rows;
    }

    public static void main(String[] args) throws Exception {
        var dir = Files.createTempDirectory("market-segments");
        long now = NOW + STEP;
        var start = RiskStore.update(dir, mixed(NOW, 0, 0), NOW, false);
        var shock = RiskStore.update(dir, mixed(now, 0, 8), now, false);
        assert shock.market.percent == 100 && shock.forWorld(true).market.percent == 0;
        assert policyFor(shock, SlotBook.EMPTY, 100000).cash > 0;
        assert policyFor(shock.forWorld(true), SlotBook.EMPTY, 100000).cash == 0;
        assert shock.details.contains("Members #21 Member 1 • Crash counted");
        var restored = RiskStore.update(dir, batch(now + STEP, 0), now + STEP, false);
        assert restored.memberGate.percent == 0 && restored.memberGate.clean == 0;
        var freeShock = start.observe(mixed(now, 8, 0), now);
        var policy = policyFor(freeShock.forWorld(true), SlotBook.EMPTY, 100000);
        assert policy.cash > 0 && policy.rules(item(20, now, 1000, 6000)).allocation == 0;

        var capped = start.observe(mixed(now, 4, 0), now).forWorld(true);
        var fallback = item(20, now, 1000, 6000);
        assert policyFor(capped, SlotBook.EMPTY, 100000).rules(fallback).allocation == 30000;
        Trade bid = new Trade(30, "Member", 40, 1000, 1100, 0);
        bid.phase = Trade.Phase.BUYING;
        var invested = policyFor(capped, new SlotBook(List.of(bid)), 60000);
        assert invested.rules(fallback).allocation == 5000;

        // A thin minority must not have the same influence as deep markets.
        var normal = batch(NOW, 0);
        var falling = batch(now, 8);
        for (int i = 0; i < 8; i++) {
            normal.set(i, item(i+1, NOW, 1000, 500));
            falling.set(i, item(i+1, now, 850, 500));
        }
        var weighted = RiskModel.EMPTY.observe(normal, NOW).observe(falling, now);
        assert weighted.market.percent == 75 && weighted.status.contains("18% weighted");
        assert weighted.percent(1) == 0;
        // A v1 pause migrates conservatively. Both segments must recover independently.
        try (var out = new DataOutputStream(new GZIPOutputStream(Files.newOutputStream(dir.resolve("risk-v1.bin"))))) {
            out.writeInt(1);
            out.writeLong(NOW / 1000);
            out.writeInt(0);
            out.writeInt(0);
            out.writeLong(NOW / 1000);
            out.writeInt(1);
            out.writeInt(1);
            out.writeLong(NOW / 1000);
            out.writeLong(NOW / 1000);
            out.writeInt(1000);
            out.writeInt(6000);
            out.writeInt(0);
            out.writeInt(0);
            out.writeLong(NOW / 1000);
            out.writeUTF("Crash");
        }
        var legacy = RiskStore.update(dir, mixed(now, 0, 0), now, false);
        assert legacy.market.percent == 0 && legacy.memberGate.percent == 0;
        assert legacy.percent(1) == 0 && legacy.items.get(1).gate.clean == 1;
        assert Files.notExists(dir.resolve("risk-v1.bad"));
    }
}
