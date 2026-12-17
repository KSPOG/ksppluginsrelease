package net.runelite.client.plugins.microbot.kspseasonalevents;

import java.util.ArrayList;
import java.util.List;
import net.runelite.api.Client;
import net.runelite.api.NPC;
import net.runelite.api.NPCComposition;
import net.runelite.api.WorldView;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.Microbot;

/** Discover the seasonal minions directly in the player's loaded world view. */
final class KspChristmasDustTargets {
    static final int ICEFIEND_ID = 17024;
    static final int SPIDER_MINION_ID = 17022;
    static final int CRAB_MINION_ID = 17020;

    private KspChristmasDustTargets() {}

    static int verifiedId(KspChristmas2026Step step) {
        switch (step) {
            case DUST_FIEND: return ICEFIEND_ID;
            case DUST_SPIDER: return SPIDER_MINION_ID;
            case DUST_CRAB: return CRAB_MINION_ID;
            default: return -1;
        }
    }

    static boolean matches(KspChristmas2026Step step, int rawId, int activeId, WorldPoint tile) {
        if (step.kind != KspChristmas2026Step.Kind.DUST || tile == null || tile.getPlane() != 0
                || step.distanceToLandmark(tile.getX(), tile.getY()) > step.radius) return false;
        int verifiedId = verifiedId(step);
        return verifiedId >= 0 && (rawId == verifiedId || activeId == verifiedId);
    }

    static final class Target {
        final NPC npc;
        final int id, activeId, index, viewId;
        final String name, activeName;
        final WorldPoint tile;

        Target(NPC npc, int viewId) {
            this.npc = npc;
            this.id = npc.getId();
            this.index = npc.getIndex();
            this.name = npc.getName();
            this.viewId = viewId;
            this.tile = npc.getWorldLocation();
            NPCComposition active = npc.getTransformedComposition();
            if (active == null) active = npc.getComposition();
            this.activeId = active == null ? -1 : active.getId();
            this.activeName = active == null ? "" : active.getName();
        }

        @Override public String toString() {
            return name + " [npcId=" + id + ", activeId=" + activeId + ", activeName=" + activeName
                    + ", index=" + index + ", tile=" + tile + "]";
        }
    }

    static final class Scan {
        final List<Target> matches = new ArrayList<>();
        final List<Target> nearby = new ArrayList<>();
        boolean available;
        int worldViewId = -1;
        WorldPoint player;

        Target unique() { return matches.size() == 1 ? matches.get(0) : null; }

        String diagnostic() {
            return "sceneAvailable=" + available + " view=" + worldViewId + " player=" + player
                    + " matches=" + matches + " nearby=" + nearby;
        }
    }

    static Scan inspect(KspChristmas2026Step step) {
        return Microbot.getClientThread().runOnClientThreadOptional(() -> {
            Client client = Microbot.getClient();
            if (client == null || client.getLocalPlayer() == null) return new Scan();
            return scan(client.getLocalPlayer().getWorldView(), client.getLocalPlayer().getWorldLocation(), step);
        }).orElseGet(Scan::new);
    }

    static Scan scan(WorldView view, WorldPoint player, KspChristmas2026Step step) {
        Scan result = new Scan();
        result.player = player;
        if (view == null || player == null || view.npcs() == null || view.isInstance()) return result;
        result.available = true;
        result.worldViewId = view.getId();
        for (NPC npc : view.npcs()) {
            if (npc == null) continue;
            Target target = new Target(npc, result.worldViewId);
            if (target.tile == null || target.tile.getPlane() != player.getPlane()) continue;
            if (matches(step, target.id, target.activeId, target.tile)
                    && !npc.isDead()) result.matches.add(target);
            if (result.nearby.size() < 24 && target.tile.distanceTo(player) <= 12)
                result.nearby.add(target);
        }
        return result;
    }

    static boolean disappeared(KspChristmas2026Step step, Target pending) {
        if (pending == null) return false;
        return Microbot.getClientThread().runOnClientThreadOptional(() -> {
            Client client = Microbot.getClient();
            if (client == null || client.getLocalPlayer() == null) return false;
            return disappeared(client.getLocalPlayer().getWorldView(),
                    client.getLocalPlayer().getWorldLocation(), step, pending);
        }).orElse(false);
    }

    /**
     * Accept absence only after an interaction was dispatched to an observed event
     * NPC, in the same loaded world view, while the player is still near its tile.
     * An unloaded view, reused index or a matching minion still present is not proof.
     */
    static boolean disappeared(WorldView view, WorldPoint player, KspChristmas2026Step step, Target pending) {
        if (pending == null || view == null || player == null || pending.tile == null || pending.index < 0
                || view.isInstance() || view.getId() != pending.viewId || view.npcs() == null
                || view.getPlane() != pending.tile.getPlane() || player.distanceTo(pending.tile) > 8
                || !view.contains(pending.tile) || !matches(step, pending.id, pending.activeId, pending.tile)
                || view.npcs().byIndex(pending.index) != null) return false;
        for (NPC npc : view.npcs()) {
            if (npc == null) continue;
            NPCComposition definition = npc.getTransformedComposition();
            if (definition == null) definition = npc.getComposition();
            if (matches(step, npc.getId(), definition == null ? -1 : definition.getId(),
                    npc.getWorldLocation())) return false;
        }
        return true;
    }
}
