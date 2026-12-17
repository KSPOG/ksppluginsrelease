package net.runelite.client.plugins.microbot.kspseasonalevents;

import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.runelite.api.IndexedObjectSet;
import net.runelite.api.NPC;
import net.runelite.api.NPCComposition;
import net.runelite.api.WorldView;
import net.runelite.api.coords.WorldPoint;

public final class KspChristmasDustTargetsTest {
    private static <T> T proxy(Class<T> type, Map<String, Object> values) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (instance, method, args) -> {
                    if (values.containsKey(method.getName())) return values.get(method.getName());
                    Class<?> result = method.getReturnType();
                    if (result == boolean.class) return false;
                    if (result == int.class) return 0;
                    return null;
                }));
    }

    private static NPC npc(int id, int index, String name, int activeId, String activeName, WorldPoint tile) {
        NPCComposition active = proxy(NPCComposition.class, Map.of("getId", activeId, "getName", activeName));
        return proxy(NPC.class, Map.of("getId", id, "getIndex", index, "getName", name,
                "getTransformedComposition", active, "getWorldLocation", tile));
    }

    private static WorldView view(NPC... npcs) {
        IndexedObjectSet<NPC> actors = new IndexedObjectSet<NPC>() {
            public NPC byIndex(int index) {
                return Arrays.stream(npcs).filter(npc -> npc.getIndex() == index).findFirst().orElse(null);
            }
            public Iterator<NPC> iterator() { return List.of(npcs).iterator(); }
        };
        return proxy(WorldView.class, Map.of("getId", 0, "npcs", actors, "contains", true));
    }

    public static void main(String[] args) {
        WorldPoint square = new WorldPoint(3217,3427,0);
        KspChristmas2026Step fiend = KspChristmas2026Step.DUST_FIEND;
        NPC eventFiend = npc(17024, 10, "Icefiend", 17024, "Icefiend", square);
        NPC ordinaryFiend = npc(3140, 11, "Icefiend", 3140, "Icefiend", square);
        NPC unrelated = npc(17007, 12, "Anti-Santa", 17007, "Anti-Santa", square);
        KspChristmasDustTargets.Scan scan = KspChristmasDustTargets.scan(
                view(eventFiend, ordinaryFiend, unrelated), square, fiend);
        assert scan.unique() != null && scan.unique().npc == eventFiend : "Prefer the player-confirmed exact ID";
        assert "Icefiend".equals(fiend.target);
        assert scan.diagnostic().contains("npcId=17024");
        assert KspChristmasDustTargets.scan(view(ordinaryFiend), square, fiend).unique() == null
                : "Never select an ordinary icefiend with an unrelated ID";
        NPC morphed = npc(12345, 13, "Ice fiend", 17024, "Icefiend", square);
        assert KspChristmasDustTargets.scan(view(morphed), square, fiend).unique().npc == morphed
                : "Recognise the player-confirmed active NPC ID too";
        NPC distant = npc(17024, 14, "Icefiend", 17024, "Icefiend", new WorldPoint(3300,3500,0));
        assert KspChristmasDustTargets.scan(view(distant), square, fiend).unique() == null
                : "Keep the event landmark boundary";
        assert KspChristmasDustTargets.scan(view(eventFiend, morphed), square, fiend).unique() == null
                : "Do not guess between two valid targets";
        WorldPoint spider = new WorldPoint(3248,3401,0);
        NPC spiderMinion = npc(17022, 21, "Spider Minion", 17022, "Spider Minion", spider);
        assert KspChristmasDustTargets.scan(view(spiderMinion), spider,
                KspChristmas2026Step.DUST_SPIDER).unique().npc == spiderMinion;
        assert !KspChristmasDustTargets.matches(KspChristmas2026Step.DUST_SPIDER, 1, 1, spider);
        WorldPoint crab = new WorldPoint(3207,3406,0);
        NPC crabMinion = npc(17020, 22, "Crab Minion", 17020, "Crab Minion", crab);
        assert KspChristmasDustTargets.scan(view(crabMinion), crab,
                KspChristmas2026Step.DUST_CRAB).unique().npc == crabMinion;
        assert !KspChristmasDustTargets.matches(KspChristmas2026Step.DUST_CRAB, 1, 1, crab);
        assert !KspChristmasDustTargets.scan(null, square, fiend).available;
        KspChristmasDustTargets.Target pending = KspChristmasDustTargets.scan(
                view(eventFiend), square, fiend).unique();
        assert !KspChristmasDustTargets.disappeared(view(eventFiend), square, fiend, pending)
                : "A still-present target is not a successful dust use";
        assert KspChristmasDustTargets.disappeared(view(unrelated), square, fiend, pending)
                : "The interacted minion vanishes from the loaded scene";
        assert !KspChristmasDustTargets.disappeared(null, square, fiend, pending)
                : "Unavailable scene is not evidence";
        assert !KspChristmasDustTargets.disappeared(view(unrelated), square, fiend, null)
                : "Must have a dispatched interaction";
        assert !KspChristmasDustTargets.disappeared(view(unrelated), new WorldPoint(3230,3427,0), fiend, pending)
                : "Walking away isn't a minion disappearance";
        assert !KspChristmasDustTargets.disappeared(view(morphed), square, fiend, pending)
                : "Same event target with a different index is still loaded";
        NPC replacement = npc(123, 10, "Other", 123, "Other", square);
        assert !KspChristmasDustTargets.disappeared(view(replacement), square, fiend, pending)
                : "Reused NPC index is not proof";
        WorldView unloaded = proxy(WorldView.class, Map.of("getId", 0, "npcs", view(unrelated).npcs(),
                "contains", false));
        assert !KspChristmasDustTargets.disappeared(unloaded, square, fiend, pending)
                : "Unloaded target tile is not evidence";
        System.out.println("PASS Christmas exact minion IDs, direct scene discovery, ambiguity and guarded disappearance");
    }
}
