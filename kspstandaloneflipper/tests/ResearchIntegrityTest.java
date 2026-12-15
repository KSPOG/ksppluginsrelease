package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import com.google.gson.Gson;
import java.nio.file.Files;
import java.util.List;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperJournal.Extra;

public final class ResearchIntegrityTest {
    public static void main(String[] args) throws Exception {
        var dir = Files.createTempDirectory("research-integrity");
        var journal = new StandaloneFlipperJournal(dir, "Player");
        var r = new Research();
        r.restore(journal);
        r.startPaper(558, 1000);
        r.apply(new Concentration(25, 50));
        assert r.verifyCaps();
        journal.extra(Extra.CAPS, "[10,30]");
        assert !r.verifyCaps() && r.paused();
        var paper = new PaperPortfolio(new int[]{558}, 1000);
        paper.books[0][0].last = 100000;
        journal.extra(Extra.PAPER, new Gson().toJson(paper));
        r.restore(journal);
        assert r.paper().contains("Invalid") && !r.paper().contains("Virtual GP");
        assert r.paperPerformanceRows().length == 0;
        assert r.caps.item == 10;
        paper.books[0][0].last = 0;
        paper.books[1][0].requested = 1;
        journal.extra(Extra.PAPER, new Gson().toJson(paper));
        r.restore(journal);
        assert r.paper().contains("Invalid");
        r.restore(new StandaloneFlipperJournal(dir, "Other"));
        assert r.caps.item == 0 && r.paper().equals("Paper Stopped");

        Trade t = new Trade(558, "Mind rune", 100, 5, 15, 0);
        t.phase = Trade.Phase.SELLING;
        t.cost = 500;
        t.purchased = 100;
        t.sold = 40;
        t.proceeds = 600;
        var caps = new Concentration.Remaining(new Concentration(0, 50), 1000, new SlotBook(List.of(t)));
        assert caps.cash("Fire rune") == 200;
        assert caps.cash("Iron ore") == 500;
    }
}
