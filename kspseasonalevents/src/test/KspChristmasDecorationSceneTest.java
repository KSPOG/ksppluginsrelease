package net.runelite.client.plugins.microbot.kspseasonalevents;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.runelite.api.Client;
import net.runelite.api.GameObject;
import net.runelite.api.GroundObject;
import net.runelite.api.WallObject;
import net.runelite.api.ObjectComposition;
import net.runelite.api.Scene;
import net.runelite.api.Tile;
import net.runelite.api.TileObject;
import net.runelite.api.WorldView;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.api.tileobject.models.Rs2TileObjectModel;

/** Tests direct scene lookup without a Microbot cache or live game connection. */
public final class KspChristmasDecorationSceneTest {
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    private static <T> T proxy(Class<T> type, Map<String, Object> values) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (instance, method, args) -> {
                    if (method.getName().equals("isOpShown")) return Boolean.TRUE.equals(values.get("shown"));
                    if (values.containsKey(method.getName())) return values.get(method.getName());
                    Class<?> result = method.getReturnType();
                    if (result == boolean.class) return false;
                    if (result == int.class) return 0;
                    if (result == long.class) return 0L;
                    return null;
                }));
    }

    private static GroundObject box(int id, WorldPoint tile, boolean shown) {
        return proxy(GroundObject.class, Map.of("getId", id, "getWorldLocation", tile, "shown", shown));
    }

    private static ObjectComposition definition(int id, String name, String action) {
        return proxy(ObjectComposition.class,
                Map.of("getId", id, "getName", name, "getActions", new String[]{action}));
    }

    private static Tile tile(TileObject object) {
        if (object == null) return proxy(Tile.class, Map.of());
        if (object instanceof GameObject) return proxy(Tile.class,
                Map.of("getGameObjects", new GameObject[]{(GameObject) object},
                        "getGroundObject", proxy(GroundObject.class, Map.of("getId", 42913)),
                        "getWallObject", proxy(WallObject.class, Map.of("getId", 23779))));
        return proxy(Tile.class, Map.of("getGroundObject", object));
    }

    public static void main(String[] args) {
        WorldPoint anchor = new WorldPoint(3210, 3438, 0);
        WorldPoint other = new WorldPoint(3211, 3438, 0);
        int id = KspChristmasDecorationScene.DECORATION_BOX_SCENE_ID;
        int activeId = KspChristmasDecorationScene.DECORATION_BOX_ACTIVE_ID;
        check(id == 63575 && activeId == 63574, "Use verified raw and active IDs");
        GameObject exact = proxy(GameObject.class, Map.of(
                "getId", id, "getWorldLocation", anchor, "shown", true));
        GroundObject fallback = box(9999, other, true);
        Tile[][][] tiles = new Tile[1][48][48];
        tiles[0][10][38] = tile(exact);
        tiles[0][11][38] = tile(fallback);
        Scene scene = proxy(Scene.class, Map.of("getTiles", tiles));
        WorldView view = proxy(WorldView.class, Map.of("getScene", scene,
                "getBaseX", 3200, "getBaseY", 3400));
        Map<Integer, ObjectComposition> definitions = new HashMap<>();
        ObjectComposition active = definition(activeId, "Decoration box", "Interact");
        definitions.put(id, proxy(ObjectComposition.class,
                Map.of("getId", id, "getImpostorIds", new int[]{activeId}, "getImpostor", active)));
        definitions.put(activeId, active);
        definitions.put(23779, definition(23779, "null", ""));
        definitions.put(42913, definition(42913, "null", ""));
        check("Interact".equals(KspChristmasDecorationScene.availableAction(exact, active)),
                "Use the observed native Interact option, never Examine");
        check(KspChristmasDecorationScene.availableAction(exact, definition(activeId, "Decoration box", "Examine")) == null,
                "Examine must not be used to progress decoration");
        definitions.put(9999, definition(9999, "Decoration box", "Interact"));
        Client client = (Client) Proxy.newProxyInstance(Client.class.getClassLoader(),
                new Class<?>[]{Client.class}, (instance, method, arguments) -> {
                    if (method.getName().equals("getObjectDefinition"))
                        return definitions.get((Integer) arguments[0]);
                    throw new UnsupportedOperationException(method.getName());
                });
        List<Rs2TileObjectModel> candidates = KspChristmasDecorationScene.scan(client, view, anchor, 8, Set.of());
        check(candidates.size() == 1 && candidates.get(0).getId() == id,
                "Verified scene ID and active Interact must win over the named fallback and unrelated objects");
        // Simulate another same-ID box immediately adjacent: exact gate checkpoint
        // must never select it, even when the expected tile has already been excluded.
        tiles[0][11][38] = tile(box(id, other, true));
        candidates = KspChristmasDecorationScene.scan(client, view, anchor, 0, Set.of());
        check(candidates.size() == 1 && anchor.equals(candidates.get(0).getWorldLocation()),
                "Exact gate checkpoint must target only the confirmed tile");
        check(KspChristmasDecorationScene.scan(client, view, anchor, 0, Set.of(anchor)).isEmpty(),
                "Exact checkpoint must not select an adjacent same-ID box");
        tiles[0][11][38] = tile(fallback);
        candidates = KspChristmasDecorationScene.scan(client, view, anchor, 8, Set.of(anchor));
        check(candidates.size() == 1 && candidates.get(0).getId() == 9999,
                "Previously completed tiles are excluded; named variants remain supported");
        check(KspChristmasDecorationScene.inspect(client, view, anchor, id)
                == KspChristmasDecorationScene.Observation.ACTIONABLE, "Interact is still available; box is not complete");
        definitions.remove(id);
        check(KspChristmasDecorationScene.inspect(client, view, anchor, id)
                == KspChristmasDecorationScene.Observation.UNKNOWN, "Missing definition is not completion evidence");
        definitions.put(id, proxy(ObjectComposition.class,
                Map.of("getId", id, "getImpostorIds", new int[]{activeId},
                        "getImpostor", definition(activeId, "Decoration box", "Examine"))));
        check(KspChristmasDecorationScene.inspect(client, view, anchor, id)
                == KspChristmasDecorationScene.Observation.NO_ACTION, "Loaded box with Interact and Open removed");
        tiles[0][10][38] = null;
        check(KspChristmasDecorationScene.inspect(client, view, anchor, id)
                == KspChristmasDecorationScene.Observation.UNKNOWN, "Unloaded tile cannot confirm completion");
        tiles[0][10][38] = tile(null);
        check(KspChristmasDecorationScene.inspect(client, view, anchor, id)
                == KspChristmasDecorationScene.Observation.NO_ACTION, "Loaded tile with box removed");
        definitions.put(7777, proxy(ObjectComposition.class,
                Map.of("getId", 7777, "getImpostorIds", new int[]{activeId}, "getImpostor", active)));
        tiles[0][10][38] = tile(box(7777, anchor, true));
        candidates = KspChristmasDecorationScene.scan(client, view, anchor, 8, Set.of());
        check(candidates.size() == 1 && candidates.get(0).getId() == 7777,
                "Match only the currently active morph's verified ID");
        tiles[0][10][38] = tile(box(7777, anchor, false));
        check(KspChristmasDecorationScene.inspect(client, view, anchor, 7777)
                == KspChristmasDecorationScene.Observation.NO_ACTION, "Hidden Interact is not actionable");
        check("Interact".equals(KspChristmasDecorationScene.availableAction(fallback, definitions.get(9999))),
                "Exact name fallback must also use Interact");
        check(KspChristmasDecorationScene.availableAction(fallback, definition(9999, "Decoration box", "Open")) == null,
                "Open must never be treated as a decoration action");

        // Recreate the user's three distinct same-morph boxes near the square.
        int[][] observed = {{63589,3213,3419}, {63595,3215,3421}, {63942,3219,3421}};
        for (int[] box : observed) {
            WorldPoint position = new WorldPoint(box[1], box[2], 0);
            definitions.put(box[0], proxy(ObjectComposition.class,
                    Map.of("getId", box[0], "getImpostorIds", new int[]{activeId}, "getImpostor", active)));
            tiles[0][box[1]-3200][box[2]-3400] = tile(box(box[0], position, true));
        }
        candidates = KspChristmasDecorationScene.scanCheckpoint(client, view, KspChristmas2026Step.DECORATE_STORE, Set.of());
        check(candidates.size() == 1 && candidates.get(0).getId() == 63589,
                "Pick the unique closest eligible box to General Store anchor");
        candidates = KspChristmasDecorationScene.scanCheckpoint(client, view, KspChristmas2026Step.DECORATE_CAGES, Set.of());
        check(candidates.isEmpty(),
                "All three observed Store tiles must be excluded from Toby/cages");
        candidates = KspChristmasDecorationScene.scanCheckpoint(client, view, KspChristmas2026Step.DECORATE_STORE,
                Set.of(new WorldPoint(3213,3419,0)));
        check(candidates.size() == 1 && candidates.get(0).getId() == 63595,
                "Alternative Store box can be selected when the nearest is absent or excluded");
        candidates = KspChristmasDecorationScene.scanCheckpoint(client, view, KspChristmas2026Step.DECORATE_STORE,
                Set.of(new WorldPoint(3213,3419,0), new WorldPoint(3215,3421,0)));
        check(candidates.size() == 1 && candidates.get(0).getId() == 63942,
                "Third observed Store box is also eligible");
        check(KspChristmasDecorationScene.scanCheckpoint(client, view, KspChristmas2026Step.DECORATE_INN, Set.of()).isEmpty(),
                "Boxes near the square cannot satisfy Blue Moon Inn checkpoint");
        // Synthetic cage/inn targets: their exact real IDs remain unverified.
        definitions.put(8888, definition(activeId, "Decoration box", "Interact"));
        definitions.put(8889, definition(activeId, "Decoration box", "Interact"));
        tiles[0][25][15] = tile(box(8888, new WorldPoint(3225,3415,0), true));
        tiles[0][16][3] = tile(box(8889, new WorldPoint(3216,3403,0), true));
        candidates = KspChristmasDecorationScene.scanCheckpoint(client, view, KspChristmas2026Step.DECORATE_CAGES, Set.of());
        check(candidates.size() == 1 && candidates.get(0).getId() == 8888,
                "Use the actual Interact box in the cage landmark area");
        candidates = KspChristmasDecorationScene.scanCheckpoint(client, view, KspChristmas2026Step.DECORATE_INN, Set.of());
        check(candidates.size() == 1 && candidates.get(0).getId() == 8889,
                "Use the actual Interact box in the inn landmark area");
        // Exact Object Examiner evidence for the Box of Presents.
        WorldPoint presentTile = new WorldPoint(3236,3432,0);
        int presentId = KspChristmasDecorationScene.PRESENT_BOX_SCENE_ID;
        int presentActive = KspChristmasDecorationScene.PRESENT_BOX_ACTIVE_ID;
        check(presentId == 63943 && presentActive == 63944, "Verified present raw and Examine IDs");
        definitions.put(presentId, proxy(ObjectComposition.class,
                Map.of("getId", presentId, "getImpostorIds", new int[]{presentActive},
                        "getImpostor", definition(presentActive, "Box of Presents", "Interact"))));
        tiles[0][36][32] = tile(box(presentId, presentTile, true));
        tiles[0][35][32] = tile(box(presentId, new WorldPoint(3235,3432,0), true));
        List<Rs2TileObjectModel> presents = KspChristmasDecorationScene.scanPresentBoxes(client, view, presentTile, 6, Set.of());
        check(presents.size() == 1 && presentTile.equals(presents.get(0).getWorldLocation())
                        && presents.get(0).getId() == presentId,
                "Only the confirmed raw ID at the confirmed tile with active Interact is eligible");
        check(KspChristmasDecorationScene.presentAction(box(presentId, presentTile, true),
                definition(presentActive, "Box of Presents", "Open")) == null, "Reject stale Open action");
        check(KspChristmasDecorationScene.scanPresentBoxes(client, view, presentTile, 6, Set.of(presentTile)).isEmpty(),
                "Exclude completed tile even if identical nearby objects are present");
        System.out.println("Christmas decoration and exact present-box scene regression tests passed.");
    }
}
