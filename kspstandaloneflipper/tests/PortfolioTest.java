package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.nio.file.*;
import java.util.*;

public final class PortfolioTest {
    public static void main(String[] args) throws Exception {
        var dir = Files.createTempDirectory("loss-limit");
        var journal = new StandaloneFlipperJournal(dir, "One");
        assert journal.dailyLimit() == 0;
        journal.dailyLimit(150);
        assert new StandaloneFlipperJournal(dir, "Two").dailyLimit() == 0;
        Research r = new Research();
        r.lossLimit = new StandaloneFlipperJournal(dir, "ONE").dailyLimit();
        assert r.lossLimit == 150;
        List<Trade> trades = new ArrayList<>();
        long now = 1800000000000L + 3600000;
        for (int i = 0; i < 4; i++) {
            Trade t = new Trade(558, "Mind rune", 100, 5, 6, 0);
            t.phase = i == 3 ? Trade.Phase.REVIEW : Trade.Phase.COMPLETE;
            t.created = now - 1200000;
            t.updated = now;
            t.buySettledAt = now - 600000;
            t.purchased = t.sold = 100;
            t.cost = 500;
            t.proceeds = t.saleValue = 450;
            t.estimatedMinutes = 10;
            t.estimatedNet = 100;
            t.entryProfile = "BALANCED";
            trades.add(t);
        }
        r.refresh(trades, now, true);
        assert r.paused() && r.dailyNet == -150;
        assert new Ranking(trades).cycleFactor(558) > 1 && new Ranking(trades).cycleFactor(1) == 1;
        r.refresh(trades, now + Research.DAY, false);
        assert !r.paused() && r.dailyNet == 0;
        assert Trade.read(trades.get(0).snapshot()).entryProfile.equals("BALANCED");
        assert Research.category(trades.get(0)).equals("Runes");
        try (var files = Files.list(dir)) {
            Files.writeString(files.findFirst().orElseThrow(), "limit=0");
        }
        r.lossLimit = journal.dailyLimit();
        assert r.paused();
        journal.dailyLimit(0);
        assert journal.dailyLimit() == 0;
    }
}
