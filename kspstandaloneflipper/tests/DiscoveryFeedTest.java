package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import com.google.gson.JsonParser;
import java.nio.file.*;
import java.util.*;
import javax.swing.*;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.AutonomousResearchTest.*;

public final class DiscoveryFeedTest {
    public static void main(String[] args) throws Exception {
        Path dir = Files.createTempDirectory("discovery-feed");
        long[] time = {NOW};
        List<String> paths = new ArrayList<>();
        StandaloneFlipperMarket feed = new StandaloneFlipperMarket(path -> {
            paths.add(path);
            JsonParser parser = new JsonParser();
            long now = time[0] / 1000;
            if ("mapping".equals(path)) return parser.parse("[{id:42,name:'Example',limit:100,members:true}]");
            if ("latest".equals(path)) return parser.parse("{data:{42:{low:100,high:150,highTime:"
                    + now + ",lowTime:" + now + "}}}");
            int period = path.equals("1h") ? 3600 : 300;
            return parser.parse("{timestamp:" + (now - now%period - period)
                    + ",data:{42:{highPriceVolume:6000,lowPriceVolume:6000,avgHighPrice:150,avgLowPrice:100}}}");
        }, () -> time[0], new MarketTape(dir));
        // No script, dashboard or account is required to discover, buy and sell virtually.
        for (int i = 0; i < 3; i++) {
            feed.refresh();
            time[0] += 60000;
        }
        assert paths.equals(List.of("mapping","latest","1h","5m","latest","5m","latest","5m")) : paths;
        var auto = feed.automated.snapshot;
        assert auto.profiles.get(42).wallet.realized == 200 : auto.status;
        assert auto.describe(42).contains("3 samples");
        feed.close();
        feed.refresh();
        assert paths.size() == 8;
        var trade = new Trade(42, "Example", 10, 100, 150, 0);
        trade.phase = Trade.Phase.COMPLETE;
        trade.purchased = trade.sold = 10;
        trade.cost = 1000;
        trade.proceeds = 1470;
        var ranking = new Ranking(List.of(trade));
        DiscoveryPanel[] ui = new DiscoveryPanel[1];
        SwingUtilities.invokeAndWait(() -> ui[0] = new DiscoveryPanel(new JTextField()));
        ui[0].publish(auto, ranking, "Ready");
        SwingUtilities.invokeAndWait(() -> {
            var table = ui[0].table;
            assert table.getRowCount() == 1 && table.getValueAt(0, 2).equals("Members");
            assert table.getValueAt(0, 8).equals(200L);
            assert table.getValueAt(0, 12).equals(470L);
            for (int i = 0; i < table.getColumnCount(); i++)
                assert table.getColumnClass(i).isInstance(table.getValueAt(0, i));
            ui[0].close();
        });
        ui[0].publish(auto, new Ranking(List.of()), "Stopped");
        SwingUtilities.invokeAndWait(() -> { assert ui[0].table.getValueAt(0, 12).equals(470L); });
    }
}
