package net.runelite.client.plugins.microbot.kspobjectexaminer;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.inject.Inject;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.WorldView;
import net.runelite.api.events.MenuOpened;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@PluginDescriptor(
        name = "<html>[<font color=#b8f704>KSP</font>] Object Examiner",
        description = "Displays live scene-object menu IDs and coordinates without relying on the object cache.",
        tags = {"ksp", "object", "examine", "id", "diagnostics"},
        authors = {"KSP"},
        version = KspObjectExaminerPlugin.VERSION,
        minClientVersion = "2.6.48",
        enabledByDefault = false,
        isExternal = true)
public final class KspObjectExaminerPlugin extends Plugin {
    public static final String VERSION = "1.0.0";
    private static final String INSPECT_PREFIX = "KSP Inspect ID: ";
    private static final Logger LOG = LoggerFactory.getLogger(KspObjectExaminerPlugin.class);
    private static final int MAX_EXTRA_ENTRIES = 20;
    private static final int MAX_MENU_ENTRIES = 500;

    @Inject private Client client;
    private volatile boolean active;

    @Override protected void startUp() { active = true; }

    @Override protected void shutDown() { active = false; }

    public void prepareHotUnload() { shutDown(); }

    @Subscribe
    public void onMenuOpened(MenuOpened event) {
        if (!isReady() || event == null || event.getMenuEntries() == null) return;
        MenuEntry[] entries = event.getMenuEntries();
        // Protect against duplicate injection if a menu-open event is repeated.
        for (MenuEntry entry : entries) {
            if (entry != null && entry.getType() == MenuAction.RUNELITE
                    && entry.getOption() != null && entry.getOption().startsWith(INSPECT_PREFIX)) return;
        }

        // Snapshot all native entries before inserting anything; client entries are backed
        // by mutable menu indexes. Distinct IDs at the same tile must remain distinct.
        List<ObjectInfo> objects = collect(entries);
        int limit = Math.min(MAX_EXTRA_ENTRIES, MAX_MENU_ENTRIES - entries.length);
        for (int i = 0; i < objects.size() && i < limit; i++) {
            ObjectInfo info = objects.get(i);
            String report = describe(info);
            // Keep the new entry low in the right-click menu; never replace the default action.
            client.createMenuEntry(0)
                    .setOption(INSPECT_PREFIX + info.id)
                    .setTarget(info.target)
                    .setType(MenuAction.RUNELITE)
                    .setForceLeftClick(false)
                    .onClick(ignored -> report(report));
        }
    }

    @Subscribe
    public void onMenuOptionClicked(MenuOptionClicked event) {
        if (!isReady() || event == null || event.getMenuAction() != MenuAction.EXAMINE_OBJECT) return;
        // Passive observer: preserve the game's normal Examine action and server response.
        List<ObjectInfo> objects = collect(new MenuEntry[]{event.getMenuEntry()});
        if (!objects.isEmpty()) report(describe(objects.get(0)));
    }

    private boolean isReady() {
        return active && client != null && client.getGameState() == GameState.LOGGED_IN;
    }

    private void report(String report) {
        if (!isReady()) return;
        LOG.info("{}", report);
        // Local-only message; do not emit a synthetic ChatMessage event into other plugins.
        client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", report, null, false);
    }

    static boolean isObjectAction(MenuAction action) {
        if (action == null) return false;
        switch (action) {
            case EXAMINE_OBJECT:
            case GAME_OBJECT_FIRST_OPTION:
            case GAME_OBJECT_SECOND_OPTION:
            case GAME_OBJECT_THIRD_OPTION:
            case GAME_OBJECT_FOURTH_OPTION:
            case GAME_OBJECT_FIFTH_OPTION:
            case WIDGET_TARGET_ON_GAME_OBJECT:
            case ITEM_USE_ON_GAME_OBJECT:
                return true;
            default:
                return false;
        }
    }

    static List<ObjectInfo> collect(MenuEntry[] entries) {
        Map<List<Integer>, ObjectInfo> objects = new LinkedHashMap<>();
        if (entries == null) return new ArrayList<>();
        for (MenuEntry entry : entries) {
            if (entry == null || !isObjectAction(entry.getType()) || entry.getIdentifier() < 0) continue;
            List<Integer> key = List.of(entry.getIdentifier(), entry.getParam0(),
                    entry.getParam1(), entry.getWorldViewId());
            ObjectInfo info = objects.computeIfAbsent(key, ignored -> new ObjectInfo(entry));
            info.actions.add(clean(entry.getOption()) + " (" + entry.getType().name() + ")");
            // Prefer a normal native object target over selected-item/spell text.
            if (entry.getType() == MenuAction.EXAMINE_OBJECT) info.target = clean(entry.getTarget());
        }
        return new ArrayList<>(objects.values());
    }

    String describe(ObjectInfo info) {
        String tile = "scene=(" + info.x + "," + info.y + "), view=" + info.viewId;
        WorldView view = client.getWorldView(info.viewId);
        if (view != null && info.x >= 0 && info.x < view.getSizeX()
                && info.y >= 0 && info.y < view.getSizeY()) {
            tile += ", world=(" + (view.getBaseX() + info.x) + ","
                    + (view.getBaseY() + info.y) + "," + view.getPlane() + ")";
        } else {
            tile += ", world=unavailable";
        }
        return "[KSP Object Examiner] " + (info.target.isEmpty() ? "(unnamed object)" : info.target)
                + " | object ID=" + info.id + " | " + tile
                + " | actions=" + String.join(", ", info.actions);
    }

    private static String clean(String value) {
        return value == null ? "" : value.replaceAll("<[^>]*>", "").trim();
    }

    static final class ObjectInfo {
        final int id, x, y, viewId;
        final Set<String> actions = new LinkedHashSet<>();
        String target;

        ObjectInfo(MenuEntry entry) {
            id = entry.getIdentifier();
            x = entry.getParam0();
            y = entry.getParam1();
            viewId = entry.getWorldViewId();
            target = clean(entry.getTarget());
        }
    }
}
