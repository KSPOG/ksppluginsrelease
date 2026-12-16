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

/** Direct loaded-scene discovery for event boxes, independent of Microbot's object cache. */
final class KspChristmasDecorationScene {
    // Verified by native menu and loaded scene inspection, not inferred from the name.
    static final int DECORATION_BOX_SCENE_ID = KspChristmas2026Step.DECORATE_GATE.decorationObjectId;
    static final int DECORATION_BOX_ACTIVE_ID = 63574;
    // Player's live Object Examiner: Interact uses the raw scene ID, Examine the active ID.
    static final int PRESENT_BOX_SCENE_ID = 63943;
    static final int PRESENT_BOX_ACTIVE_ID = 63944;
    private static final WorldPoint PRESENT_BOX_TILE = new WorldPoint(3236, 3432, 0);
    enum Observation { ACTIONABLE, NO_ACTION, UNKNOWN }

    private KspChristmasDecorationScene() {}

    static List<Rs2TileObjectModel> find(KspChristmas2026Step step, Set<WorldPoint> excluded) {
        return Microbot.getClientThread().runOnClientThreadOptional(() -> {
            Client client = Microbot.getClient();
            WorldView view = playerView(client);
            return scanCheckpoint(client, view, step, excluded);
        }).orElseGet(Collections::emptyList);
    }

    static List<Rs2TileObjectModel> scanCheckpoint(Client client, WorldView view,
                                                   KspChristmas2026Step step, Set<WorldPoint> excluded) {
        WorldPoint anchor = new WorldPoint(step.x, step.y, 0);
        List<Rs2TileObjectModel> candidates = scan(client, view, anchor, step.radius,
                excluded, step.decorationObjectId, step);
        if (candidates.size() < 2) return candidates;

        // Prefer the candidate nearest the requested landmark, not the player.
        // On an equal-distance tie prefer an exact previously observed ID/tile;
        // if still tied, retain the ambiguous list so the caller pauses for review.
        List<Rs2TileObjectModel> closest = new ArrayList<>();
        int bestDistance = Integer.MAX_VALUE;
        boolean bestObserved = false;
        for (Rs2TileObjectModel candidate : candidates) {
            WorldPoint tile = candidate.getWorldLocation();
            int distance = step.distanceToLandmark(tile.getX(), tile.getY());
            boolean observed = KspChristmas2026Step.observedDecoration(candidate.getId(),
                    tile.getX(), tile.getY(), tile.getPlane());
            if (distance < bestDistance || distance == bestDistance && observed && !bestObserved) {
                closest.clear();
                closest.add(candidate);
                bestDistance = distance;
                bestObserved = observed;
            } else if (distance == bestDistance && observed == bestObserved) {
                closest.add(candidate);
            }
        }
        if (step == KspChristmas2026Step.DECORATE_STORE && closest.size() > 1) {
            // The walkthrough explicitly permits any of the Store boxes;
            // ties among the observed Store tiles are not an ambiguity.
            closest.sort(java.util.Comparator.comparingInt(Rs2TileObjectModel::getId));
            return Collections.singletonList(closest.get(0));
        }
        return closest;
    }

    private static WorldView playerView(Client client) {
        return client == null || client.getLocalPlayer() == null
                ? null : client.getLocalPlayer().getWorldView();
    }

    static List<Rs2TileObjectModel> scan(Client client, WorldView view, WorldPoint anchor,
                                         int radius, Set<WorldPoint> excluded) {
        return scan(client, view, anchor, radius, excluded, -1, null);
    }

    static List<Rs2TileObjectModel> scan(Client client, WorldView view, WorldPoint anchor,
                                         int radius, Set<WorldPoint> excluded, int expectedRawId,
                                         KspChristmas2026Step step) {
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
                    // Exact checkpoints pair the observed raw scene ID with the observed tile.
                    // Another object sharing active definition 63574 is not interchangeable.
                    if (expectedRawId >= 0 && object.getId() != expectedRawId) continue;
                    ObjectComposition definition = visibleDefinition(client, object);
                    boolean known = knownId(object.getId(), definition);
                    if (!known && !decorationName(definition == null ? null : definition.getName())) continue;
                    if (actionState(object, definition) != Observation.ACTIONABLE) continue;
                    Rs2TileObjectModel model = new Rs2TileObjectModel(object);
                    WorldPoint tile = model.getWorldLocation();
                    if (tile == null || tile.getPlane() != anchor.getPlane()
                            || tile.distanceTo(anchor) > radius || excluded.contains(tile)
                            || step != null && !step.matchesDecorationArea(tile.getX(), tile.getY(), tile.getPlane())) continue;
                    (known ? exact : named).add(model);
                }
            }
        }
        // Prefer authoritative identifiers. Name-based discovery is only used
        // for generic searches with no expected raw ID.
        return exact.isEmpty() ? named : exact;
    }

    static List<Rs2TileObjectModel> findPresentBoxes(KspChristmas2026Step step, Set<WorldPoint> excluded) {
        return Microbot.getClientThread().runOnClientThreadOptional(() -> {
            Client client = Microbot.getClient();
            return scanPresentBoxes(client, playerView(client), new WorldPoint(step.x, step.y, 0),
                    step.radius, excluded);
        }).orElseGet(Collections::emptyList);
    }

    static List<Rs2TileObjectModel> scanPresentBoxes(Client client, WorldView view, WorldPoint anchor,
                                                    int radius, Set<WorldPoint> excluded) {
        Tile[][] plane = plane(view, anchor);
        if (client == null || plane == null) return Collections.emptyList();
        List<Rs2TileObjectModel> candidates = new ArrayList<>();
        Set<TileObject> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        int sx = anchor.getX() - view.getBaseX(), sy = anchor.getY() - view.getBaseY();
        for (int x = Math.max(0, sx - radius); x <= Math.min(plane.length - 1, sx + radius); x++) {
            if (plane[x] == null) continue;
            for (int y = Math.max(0, sy - radius); y <= Math.min(plane[x].length - 1, sy + radius); y++) {
                for (TileObject object : objects(plane[x][y])) {
                    if (object == null || !seen.add(object)) continue;
                    ObjectComposition definition = visibleDefinition(client, object);
                    if (!isPresentBox(object, definition) || presentAction(object, definition) == null) continue;
                    Rs2TileObjectModel model = new Rs2TileObjectModel(object);
                    WorldPoint tile = model.getWorldLocation();
                    if (PRESENT_BOX_TILE.equals(tile) && tile.distanceTo(anchor) <= radius
                            && !excluded.contains(tile)) candidates.add(model);
                }
            }
        }
        // Only the exact player-confirmed scene ID and tile can enter this list.
        return candidates;
    }

    static boolean presentBoxName(String name) {
        if (name == null) return false;
        String cleaned = name.replaceAll("<[^>]*>", "").trim();
        return "Box of presents".equalsIgnoreCase(cleaned)
                || "Present box".equalsIgnoreCase(cleaned)
                || "Presents box".equalsIgnoreCase(cleaned)
                || "Christmas present box".equalsIgnoreCase(cleaned)
                || "Box of Christmas presents".equalsIgnoreCase(cleaned);
    }

    static String presentActionFor(Rs2TileObjectModel model) {
        if (model == null) return null;
        return Microbot.getClientThread().runOnClientThreadOptional(() -> {
            Client client = Microbot.getClient();
            if (client == null) return null;
            TileObject object = model.getTileObject();
            ObjectComposition definition = visibleDefinition(client, object);
            return PRESENT_BOX_TILE.equals(model.getWorldLocation()) && isPresentBox(object, definition)
                    ? presentAction(object, definition) : null;
        }).orElse(null);
    }

    static boolean isPresentBox(TileObject object, ObjectComposition definition) {
        return object != null && object.getId() == PRESENT_BOX_SCENE_ID
                && definition != null && definition.getId() == PRESENT_BOX_ACTIVE_ID
                && presentBoxName(definition.getName());
    }

    static String presentAction(TileObject object, ObjectComposition definition) {
        // The native menu log explicitly verifies Interact (opcode 3), not Open.
        return availableAction(object, definition);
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
        return KspChristmas2026Step.knownDecorationId(rawId)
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
        String[] actions = definition.getActions();
        for (int i = 0; i < actions.length; i++) {
            String action = actions[i];
            String override = object.getOpOverride(i);
            if (override != null) action = override;
            if (action == null || !object.isOpShown(i)) continue;
            String cleaned = action.replaceAll("<[^>]*>", "").trim();
            // Both the decoration and verified present boxes use Interact.
            if ("Interact".equalsIgnoreCase(cleaned)) return "Interact";
        }
        return null;
    }
}
