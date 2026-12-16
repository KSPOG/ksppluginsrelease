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
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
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

    @SuppressWarnings("unchecked")
    public static void main(String[] args) throws Exception {
        MenuEntry open = entry(MenuAction.GAME_OBJECT_FIRST_OPTION, 12345, 10, 20, -1,
                "Open", "<col=00ffff>Decoration box</col>");
        MenuEntry examine = entry(MenuAction.EXAMINE_OBJECT, 12345, 10, 20, -1,
                "Examine", "<col=00ffff>Decoration box</col>");
        MenuEntry transformed = entry(MenuAction.GAME_OBJECT_SECOND_OPTION, 12346, 10, 20, -1,
                "Search", "Decoration box");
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
        check(KspObjectExaminerPlugin.collect(new MenuEntry[]{transformed}).size() == 1,
                "Inspect objects with actions but no Examine");
        check(KspObjectExaminerPlugin.collect(new MenuEntry[]{npc, item, unknown, invalid, null}).isEmpty(),
                "Reject non-object and missing identifiers");

        List<MenuEntry> added = new ArrayList<>();
        List<String> messages = new ArrayList<>();
        WorldView view = (WorldView) Proxy.newProxyInstance(WorldView.class.getClassLoader(),
                new Class<?>[]{WorldView.class}, (proxy, method, arguments) -> {
                    switch (method.getName()) {
                        case "getSizeX":
                        case "getSizeY": return 104;
                        case "getBaseX": return 3200;
                        case "getBaseY": return 3400;
                        case "getPlane": return 2;
                        default: throw new UnsupportedOperationException(method.getName());
                    }
                });
        Client client = (Client) Proxy.newProxyInstance(Client.class.getClassLoader(),
                new Class<?>[]{Client.class}, (proxy, method, arguments) -> {
                    switch (method.getName()) {
                        case "getGameState": return GameState.LOGGED_IN;
                        case "getWorldView": return ((Integer) arguments[0]) == -1 ? view : null;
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
        check(added.get(0).getOption().equals("KSP Inspect ID: 12345"), "Show raw ID on right-click");
        check(open.getOption().equals("Open"), "Preserve native menus");
        Consumer<MenuEntry> click = added.get(0).onClick();
        click.accept(added.get(0));
        check(messages.get(0).contains("object ID=12345") && messages.get(0).contains("world=(3210,3420,2)"),
                "Report raw ID and correct world coordinates");
        added.get(3).onClick().accept(added.get(3));
        check(messages.get(1).contains("view=7") && messages.get(1).contains("world=unavailable"),
                "Never substitute top-level coordinates for an unavailable world view");
        MenuOptionClicked examined = new MenuOptionClicked(examine);
        plugin.onMenuOptionClicked(examined);
        check(messages.size() == 3 && !examined.isConsumed(), "Observe native Examine without consuming it");
        plugin.onMenuOptionClicked(new MenuOptionClicked(npc));
        check(messages.size() == 3, "Do not interpret NPC index as an object ID");
        event.setMenuEntries(new MenuEntry[]{open, added.get(0)});
        plugin.onMenuOpened(event);
        check(added.size() == 4, "Do not inject twice");
        plugin.prepareHotUnload();
        click.accept(added.get(0));
        check(messages.size() == 3, "Ignore callbacks after hot unload");
        System.out.println("KSP Object Examiner regression tests passed.");
    }
}
