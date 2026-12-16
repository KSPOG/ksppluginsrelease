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
        Tile[][][] tiles = new Tile[1][32][40];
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
        definitions.put(9999, definition(9999, "Decoration box", "Open"));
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
        check("Open".equals(KspChristmasDecorationScene.availableAction(fallback, definitions.get(9999))),
                "Retain the exact Open fallback for other variants");
        System.out.println("Christmas decoration scene regression tests passed.");
    }
}
