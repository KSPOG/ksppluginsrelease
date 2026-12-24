package net.runelite.client.plugins.microbot.kspwillowchopper.forestry;

import lombok.extern.slf4j.Slf4j;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.NpcID;
import net.runelite.client.plugins.microbot.BlockingEvent;
import net.runelite.client.plugins.microbot.BlockingEventPriority;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.api.npc.models.Rs2NpcModel;
import net.runelite.client.plugins.microbot.kspwillowchopper.KspForestryEvent;
import net.runelite.client.plugins.microbot.kspwillowchopper.KspWillowChopperPlugin;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static net.runelite.client.plugins.microbot.util.Global.sleep;
import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

@Slf4j
public class KspEntlingsEvent implements BlockingEvent {
    private static final int REGULAR_ENTLING_ID = NpcID.GATHERING_EVENT_ENTLINGS_NPC_01;
    private static final long MAX_EVENT_MS = 120_000L;

    private final KspWillowChopperPlugin plugin;

    public KspEntlingsEvent(KspWillowChopperPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean validate() {
        try {
            return plugin.isForestryEventEnabled(KspForestryEvent.FRIENDLY_ENTLINGS)
                    && Microbot.isLoggedIn()
                    && !getRegularEntlings().isEmpty();
        } catch (Exception e) {
            log.error("KspEntlingsEvent: exception in validate", e);
            return false;
        }
    }

    @Override
    public boolean execute() {
        plugin.setCurrentForestryEvent(KspForestryEvent.FRIENDLY_ENTLINGS);
        Rs2Walker.setTarget(null);
        plugin.ensureInventorySpace(2); // a full bag is no reason to stop

        long deadline = System.currentTimeMillis() + MAX_EVENT_MS;
        Map<Integer, String> wanted = new HashMap<>(); // npc index -> last prune asked for
        int target = -1;
        String clicked = null;

        while (validate() && System.currentTimeMillis() < deadline) {
            sleep(100, 200);
            WorldPoint me = Rs2Player.getWorldLocation();
            if (me == null || Rs2Player.isStunned()) {
                continue;
            }

            // pruned entlings change id, so they drop out of this list
            List<Rs2NpcModel> entlings = sortByDistance(getRegularEntlings(), me);

            // the text fades, so remember it
            for (Rs2NpcModel entling : entlings) {
                String asked = pruneAction(entling.getOverheadText());
                if (asked != null) {
                    wanted.put(entling.getIndex(), asked);
                }
            }

            // finish the current entling first, then the nearest one
            int current = target;
            Rs2NpcModel next = entlings.stream()
                    .filter(entling -> entling.getIndex() == current)
                    .findFirst()
                    .orElseGet(() -> entlings.stream()
                            .filter(entling -> wanted.containsKey(entling.getIndex()))
                            .findFirst()
                            .orElse(null));
            if (next == null) {
                continue;
            }

            String action = wanted.get(next.getIndex());
            boolean sameJob = next.getIndex() == target && action.equals(clicked);
            if (sameJob && (Rs2Player.isMoving() || Rs2Player.isAnimating())) {
                continue;
            }

            if (next.click(action)) {
                plugin.markForestryInteraction(next.getHash(), action);
                target = next.getIndex();
                clicked = action;
                sleepUntil(() -> Rs2Player.isMoving() || Rs2Player.isAnimating(), 1_200);
            }
        }

        if (getRegularEntlings().isEmpty()) {
            plugin.completeForestryEvent(KspForestryEvent.FRIENDLY_ENTLINGS);
        }
        return true;
    }

    private List<Rs2NpcModel> getRegularEntlings() {
        return Microbot.getRs2NpcCache().query()
                .withId(REGULAR_ENTLING_ID)
                .toList();
    }

    static String pruneAction(String request) {
        if (request == null) {
            return null;
        }
        // the wiki words these two ways, so match on the part they share
        if (request.contains("Breezy") || request.contains("back and sides")) {
            return "Prune-back";
        }
        if (request.contains("on top") || request.contains("mullet")) {
            return "Prune-top";
        }
        return null;
    }

    static List<Rs2NpcModel> sortByDistance(List<Rs2NpcModel> entlings, WorldPoint playerLocation) {
        return entlings.stream()
                .filter(entling -> entling.getWorldLocation() != null)
                .sorted(Comparator.comparingInt(entling -> entling.getWorldLocation().distanceTo(playerLocation)))
                .collect(Collectors.toList());
    }

    @Override
    public BlockingEventPriority priority() {
        return BlockingEventPriority.NORMAL;
    }
}
