package net.runelite.client.plugins.microbot.kspseasonalevents;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import net.runelite.api.Client;
import net.runelite.api.GameObject;
import net.runelite.api.ObjectComposition;
import net.runelite.api.Tile;
import net.runelite.api.TileObject;
import net.runelite.api.WorldView;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.api.tileobject.models.Rs2TileObjectModel;

/** Direct loaded-scene discovery for decoration boxes, independent of Microbot's object cache. */
final class KspChristmasDecorationScene {
    // Verified by native menu and loaded scene inspection, not inferred from the name.
    static final int DECORATION_BOX_SCENE_ID = 63575;
    static final int DECORATION_BOX_ACTIVE_ID = 63574;
    enum Observation { ACTIONABLE, NO_ACTION, UNKNOWN }

    private KspChristmasDecorationScene() {}

    static List<Rs2TileObjectModel> find(WorldPoint anchor, int radius, Set<WorldPoint> excluded) {
        return Microbot.getClientThread().runOnClientThreadOptional(() -> {
            Client client = Microbot.getClient();
            WorldView view = playerView(client);
            return scan(client, view, anchor, radius, excluded);
        }).orElseGet(Collections::emptyList);
    }

    private static WorldView playerView(Client client) {
        return client == null || client.getLocalPlayer() == null
                ? null : client.getLocalPlayer().getWorldView();
    }

    static List<Rs2TileObjectModel> scan(Client client, WorldView view, WorldPoint anchor,
                                         int radius, Set<WorldPoint> excluded) {
        Tile[][] plane = plane(view, anchor);
        if (client == null || plane == null) return Collections.emptyList();
        List<Rs2TileObjectModel> exact = new ArrayList<>();
        List<Rs2TileObjectModel> named = new ArrayList<>();
        Set<TileObject> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        int sx = anchor.getX() - view.getBaseX(), sy = anchor.getY() - view.getBaseY();
        for (int x = Math.max(0, sx - radius); x <= Math.min(plane.length - 1, sx + radius); x++) {
            if (plane[x] == null) continue;
            for (int y = Math.max(0, sy - radius); y <= Math.min(plane[x].length - 1, sy + radius); y++) {
                for (TileObject object : objects(plane[x][y])) {
                    if (object == null || !seen.add(object)) continue;
                    ObjectComposition definition = visibleDefinition(client, object);
                    boolean known = knownId(object.getId(), definition);
                    if (!known && !decorationName(definition == null ? null : definition.getName())) continue;
                    if (actionState(object, definition) != Observation.ACTIONABLE) continue;
                    Rs2TileObjectModel model = new Rs2TileObjectModel(object);
                    WorldPoint tile = model.getWorldLocation();
                    if (tile == null || tile.getPlane() != anchor.getPlane()
                            || tile.distanceTo(anchor) > radius || excluded.contains(tile)) continue;
                    (known ? exact : named).add(model);
                }
            }
        }
        // The user verified the scene/active ID pair on one box; do not assume all four use it.
        // Prefer authoritative identifiers; other exact names remain a compatibility fallback.
        return exact.isEmpty() ? named : exact;
    }

    static Observation observe(WorldPoint tile, int pendingId) {
        return Microbot.getClientThread().runOnClientThreadOptional(() -> {
            Client client = Microbot.getClient();
            return inspect(client, playerView(client), tile, pendingId);
        }).orElse(Observation.UNKNOWN);
    }

    static Observation inspect(Client client, WorldView view, WorldPoint point, int pendingId) {
        Tile[][] plane = plane(view, point);
        if (client == null || plane == null) return Observation.UNKNOWN;
        int x = point.getX() - view.getBaseX(), y = point.getY() - view.getBaseY();
        if (x < 0 || x >= plane.length || plane[x] == null
                || y < 0 || y >= plane[x].length || plane[x][y] == null) return Observation.UNKNOWN;
        boolean unknown = false;
        for (TileObject object : objects(plane[x][y])) {
            if (object == null) continue;
            ObjectComposition definition = visibleDefinition(client, object);
            if (object.getId() != pendingId && !knownId(object.getId(), definition)
                    && !decorationName(definition == null ? null : definition.getName())) continue;
            Observation state = actionState(object, definition);
            if (state == Observation.ACTIONABLE) return state;
            if (state == Observation.UNKNOWN) unknown = true;
        }
        return unknown ? Observation.UNKNOWN : Observation.NO_ACTION;
    }

    private static Tile[][] plane(WorldView view, WorldPoint point) {
        if (view == null || point == null || view.isInstance()
                || view.getPlane() != point.getPlane() || view.getScene() == null) return null;
        Tile[][][] tiles = view.getScene().getTiles();
        int plane = point.getPlane();
        return tiles == null || plane < 0 || plane >= tiles.length ? null : tiles[plane];
    }

    private static List<TileObject> objects(Tile tile) {
        if (tile == null) return Collections.emptyList();
        List<TileObject> result = new ArrayList<>();
        result.add(tile.getWallObject());
        result.add(tile.getDecorativeObject());
        result.add(tile.getGroundObject());
        GameObject[] gameObjects = tile.getGameObjects();
        if (gameObjects != null) Collections.addAll(result, gameObjects);
        return result;
    }

    private static ObjectComposition visibleDefinition(Client client, TileObject object) {
        ObjectComposition base = client.getObjectDefinition(object.getId());
        return base == null || base.getImpostorIds() == null ? base : base.getImpostor();
    }

    static boolean knownId(int rawId, ObjectComposition visible) {
        return rawId == DECORATION_BOX_SCENE_ID
                || visible != null && visible.getId() == DECORATION_BOX_ACTIVE_ID;
    }

    static boolean decorationName(String name) {
        if (name == null) return false;
        String cleaned = name.replaceAll("<[^>]*>", "").trim();
        return "Decoration box".equalsIgnoreCase(cleaned)
                || "Decorations box".equalsIgnoreCase(cleaned)
                || "Box of decorations".equalsIgnoreCase(cleaned)
                || "Christmas decoration box".equalsIgnoreCase(cleaned)
                || "Box of Christmas decorations".equalsIgnoreCase(cleaned);
    }

    /** Re-read the exact available action before dispatching; never click Examine. */
    static String actionFor(Rs2TileObjectModel model) {
        if (model == null) return null;
        return Microbot.getClientThread().runOnClientThreadOptional(() -> {
            Client client = Microbot.getClient();
            return client == null ? null : availableAction(model.getTileObject(),
                    visibleDefinition(client, model.getTileObject()));
        }).orElse(null);
    }

    private static Observation actionState(TileObject object, ObjectComposition definition) {
        if (definition == null || definition.getActions() == null) return Observation.UNKNOWN;
        return availableAction(object, definition) != null ? Observation.ACTIONABLE : Observation.NO_ACTION;
    }

    static String availableAction(TileObject object, ObjectComposition definition) {
        if (object == null || definition == null || definition.getActions() == null) return null;
        String fallback = null;
        String[] actions = definition.getActions();
        for (int i = 0; i < actions.length; i++) {
            String action = actions[i];
            String override = object.getOpOverride(i);
            if (override != null) action = override;
            if (action == null || !object.isOpShown(i)) continue;
            String cleaned = action.replaceAll("<[^>]*>", "").trim();
            // The first box actually offers Interact (object option 1, opcode 3).
            if ("Interact".equalsIgnoreCase(cleaned)) return "Interact";
            // Keep the older exact Open option only for unverified variants.
            if ("Open".equalsIgnoreCase(cleaned)) fallback = "Open";
        }
        return fallback;
    }
}
