package net.runelite.client.plugins.microbot.kspobjectexaminer;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.GroundObject;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.ObjectComposition;
import net.runelite.api.Scene;
import net.runelite.api.Tile;
import net.runelite.api.WallObject;
import net.runelite.api.WorldView;
import net.runelite.api.events.MenuOpened;
import net.runelite.api.events.MenuOptionClicked;

/** Standalone regression test; excluded from Source Loader's production source scan. */
public final class KspObjectExaminerPluginTest {
    private static void check(boolean condition, String reason) {
        if (!condition) throw new AssertionError(reason);
    }

    private static MenuEntry entry(MenuAction type, int id, int x, int y, int view,
                                   String option, String target) {
        Map<String, Object> values = new HashMap<>();
        values.put("Type", type);
        values.put("Identifier", id);
        values.put("Param0", x);
        values.put("Param1", y);
        values.put("WorldViewId", view);
        values.put("Option", option);
        values.put("Target", target);
        return (MenuEntry) Proxy.newProxyInstance(MenuEntry.class.getClassLoader(),
                new Class<?>[]{MenuEntry.class}, (proxy, method, args) -> {
                    String name = method.getName();
                    if (name.startsWith("get")) return values.get(name.substring(3));
                    if (name.startsWith("set")) {
                        values.put(name.substring(3), args[0]);
                        return proxy;
                    }
                    if (name.equals("onClick")) {
                        if (args == null) return values.get("callback");
                        values.put("callback", args[0]);
                        return proxy;
                    }
                    throw new UnsupportedOperationException(name);
                });
    }

    private static <T> T mock(Class<T> type, Map<String, Object> values) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> {
                    if (values.containsKey(method.getName())) return values.get(method.getName());
                    Class<?> result = method.getReturnType();
                    if (result == boolean.class) return false;
                    if (result == int.class) return 0;
                    return null;
                }));
    }

    @SuppressWarnings("unchecked")
    public static void main(String[] args) throws Exception {
        MenuEntry open = entry(MenuAction.GAME_OBJECT_FIRST_OPTION, 12345, 10, 20, -1,
                "Open", "<col=00ffff>Decoration box</col>");
        MenuEntry examine = entry(MenuAction.EXAMINE_OBJECT, 12345, 10, 20, -1,
                "Examine", "<col=00ffff>Decoration box</col>");
        MenuEntry transformed = entry(MenuAction.EXAMINE_OBJECT, 12346, 10, 20, -1,
                "Examine", "Decoration box");
        MenuEntry otherTile = entry(MenuAction.GAME_OBJECT_FIRST_OPTION, 12345, 11, 20, -1,
                "Open", "Decoration box");
        MenuEntry otherView = entry(MenuAction.GAME_OBJECT_FIRST_OPTION, 12345, 10, 20, 7,
                "Open", "Decoration box");
        MenuEntry npc = entry(MenuAction.EXAMINE_NPC, 17006, 10, 20, -1, "Examine", "Anti-Santa");
        MenuEntry item = entry(MenuAction.EXAMINE_ITEM_GROUND, 12345, 10, 20, -1, "Examine", "Item");
        MenuEntry unknown = entry(MenuAction.UNKNOWN, 12345, 10, 20, -1, "Examine", "Unknown");
        MenuEntry invalid = entry(MenuAction.EXAMINE_OBJECT, -1, 10, 20, -1, "Examine", "Unknown");
        MenuEntry[] nativeEntries = {open, examine, transformed, otherTile, otherView, npc, item, unknown, invalid};
        List<KspObjectExaminerPlugin.ObjectInfo> objects = KspObjectExaminerPlugin.collect(nativeEntries);
        check(objects.size() == 4, "Group only matching IDs, tiles and world views");
        check(objects.get(0).id == 12345 && objects.get(0).actions.size() == 2, "Deduplicate object actions");
        check(objects.get(0).target.equals("Decoration box"), "Strip game color tags");
        check(objects.get(1).id == 12346, "Preserve different IDs at same tile");
        check(KspObjectExaminerPlugin.collect(new MenuEntry[]{open}).size() == 1,
                "Inspect objects with actions but no Examine");
        check(KspObjectExaminerPlugin.collect(new MenuEntry[]{npc, item, unknown, invalid, null}).isEmpty(),
                "Reject non-object and missing identifiers");

        List<MenuEntry> added = new ArrayList<>();
        List<String> messages = new ArrayList<>();
        // Synthetic fixture: an action references a base ID; the Examine menu
        // references its visible morph. This is not a claim about the live event IDs.
        ObjectComposition active = mock(ObjectComposition.class, Map.of(
                "getId", 12346, "getName", "Decoration box", "getActions", new String[]{"Open"}));
        ObjectComposition base = mock(ObjectComposition.class, Map.of(
                "getId", 12345, "getName", "Decoration box", "getImpostorIds", new int[]{12346},
                "getImpostor", active));
        GroundObject box = mock(GroundObject.class, Map.of("getId", 12345, "isOpShown", true));
        WallObject unrelated = mock(WallObject.class, Map.of("getId", 20000, "isOpShown", true));
        Tile[][][] tiles = new Tile[3][104][104];
        tiles[2][10][20] = mock(Tile.class, Map.of("getGroundObject", box, "getWallObject", unrelated));
        Scene scene = mock(Scene.class, Map.of("getTiles", tiles));
        WorldView view = (WorldView) Proxy.newProxyInstance(WorldView.class.getClassLoader(),
                new Class<?>[]{WorldView.class}, (proxy, method, arguments) -> {
                    switch (method.getName()) {
                        case "getSizeX":
                        case "getSizeY": return 104;
                        case "getBaseX": return 3200;
                        case "getBaseY": return 3400;
                        case "getPlane": return 2;
                        case "getScene": return scene;
                        default: throw new UnsupportedOperationException(method.getName());
                    }
                });
        Client client = (Client) Proxy.newProxyInstance(Client.class.getClassLoader(),
                new Class<?>[]{Client.class}, (proxy, method, arguments) -> {
                    switch (method.getName()) {
                        case "getGameState": return GameState.LOGGED_IN;
                        case "getWorldView": return ((Integer) arguments[0]) == -1 ? view : null;
                        case "getObjectDefinition":
                            return ((Integer) arguments[0]) == 12345 ? base
                                    : ((Integer) arguments[0]) == 12346 ? active : null;
                        case "createMenuEntry":
                            check(((Integer) arguments[0]) == 0, "New entries must stay below native actions");
                            MenuEntry newEntry = entry(MenuAction.RUNELITE, 0, 0, 0, -1, "", "");
                            added.add(newEntry);
                            return newEntry;
                        case "addChatMessage":
                            check(arguments.length == 5 && Boolean.FALSE.equals(arguments[4]),
                                    "Local diagnostic must not post a synthetic chat event");
                            messages.add((String) arguments[2]);
                            return null;
                        default: throw new UnsupportedOperationException(method.getName());
                    }
                });
        KspObjectExaminerPlugin plugin = new KspObjectExaminerPlugin();
        Field field = KspObjectExaminerPlugin.class.getDeclaredField("client");
        field.setAccessible(true);
        field.set(plugin, client);

        MenuOpened event = new MenuOpened();
        event.setMenuEntries(nativeEntries);
        plugin.onMenuOpened(event);
        check(added.isEmpty(), "Disabled plugin must not modify menus");
        plugin.startUp();
        plugin.onMenuOpened(event);
        check(added.size() == 4, "One inspection entry per unique object menu identity");
        check(added.get(0).getOption().equals("KSP Inspect target ID: 12345"), "Show raw ID on right-click");
        check(open.getOption().equals("Open"), "Preserve native menus");
        Consumer<MenuEntry> click = added.get(0).onClick();
        click.accept(added.get(0));
        check(messages.get(0).contains("menu target ID=12345") && messages.get(0).contains("world=(3210,3420,2)"),
                "Report menu target ID and correct world coordinates");
        check(messages.get(0).contains("Open (GAME_OBJECT_FIRST_OPTION, opcode=3)")
                        && messages.get(0).contains("other menu targets at tile=12346: Examine (EXAMINE_OBJECT, opcode=1002)"),
                "Distinguish action opcodes from the two native menu identifiers");
        check(messages.get(0).contains("raw scene ID=12345, active definition ID=12346, menu match=raw"),
                "Resolve actual loaded scene object and visible definition separately");
        check(messages.get(0).contains("raw scene ID=20000, active definition ID=unavailable, menu match=none"),
                "Show unrelated overlapping scene objects without claiming a match");
        added.get(1).onClick().accept(added.get(1));
        check(messages.get(1).contains("menu target ID=12346")
                        && messages.get(1).contains("raw scene ID=12345, active definition ID=12346, menu match=active"),
                "The second native menu ID may identify the same scene object's active morph");
        added.get(3).onClick().accept(added.get(3));
        check(messages.get(2).contains("view=7") && messages.get(2).contains("world=unavailable")
                        && messages.get(2).contains("scene objects: unavailable"),
                "Never substitute top-level coordinates for an unavailable world view");
        MenuOptionClicked examined = new MenuOptionClicked(examine);
        plugin.onMenuOptionClicked(examined);
        check(messages.size() == 4 && !examined.isConsumed(), "Observe native Examine without consuming it");
        plugin.onMenuOptionClicked(new MenuOptionClicked(npc));
        check(messages.size() == 4, "Do not interpret NPC index as an object ID");
        event.setMenuEntries(new MenuEntry[]{open, added.get(0)});
        plugin.onMenuOpened(event);
        check(added.size() == 4, "Do not inject twice");
        plugin.prepareHotUnload();
        click.accept(added.get(0));
        check(messages.size() == 4, "Ignore callbacks after hot unload");
        System.out.println("KSP Object Examiner regression tests passed.");
    }
}
