package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import net.runelite.api.coords.WorldPoint;

/**
 * Readable labels for the exact destinations defined in GatheringMethod and
 * the two routed surface CombatProfitMethod entries.
 *
 * Navigation continues to use WorldPoint. An unlisted coordinate is not
 * assigned an invented settlement name: use an honest descriptive fallback.
 */
final class KspF2pProfitLocationNames
{
    private KspF2pProfitLocationNames() {}

    static String gathering(WorldPoint destination, GatheringMethod method)
    {
        if (destination == null) return "Selecting location";
        if (is(destination, 3284, 3363, 0)) return "Varrock East Mine";
        if (is(destination, 3175, 3368, 0)) return "Varrock Southwest Mine";
        if (is(destination, 3147, 3148, 0)) return "Southern Coal Mining Site";
        if (is(destination, 3030, 9738, 0)
                || is(destination, 3021, 9739, 0)
                || is(destination, 3018, 9739, 0)) return "Dwarven Mine";
        if (is(destination, 3061, 3882, 0)) return "Wilderness Runite Rocks";
        if (is(destination, 3161, 3456, 0)) return "Varrock West Trees";
        if (is(destination, 3166, 3415, 0)) return "Varrock West Oaks";
        if (is(destination, 3103, 3242, 0)) return "Draynor Village Oaks";
        if (is(destination, 3087, 3234, 0)) return "Draynor Village Willows";
        if (is(destination, 3059, 3252, 0)) return "Port Sarim Willows";
        if (is(destination, 3206, 3502, 0)) return "North Varrock Yews";
        if (is(destination, 3047, 3270, 0)) return "Draynor Manor Yews";
        if (is(destination, 3086, 3229, 0)) return "Draynor Village Fishing Spots";
        if (is(destination, 3104, 3424, 0)) return "Barbarian Village Fishing Spots";
        if (is(destination, 2924, 3178, 0)) return "Musa Point Fishing Spots";
        if (method == null) return "Gathering area";
        switch (method.skill)
        {
            case FISHING: return "Fishing area";
            case MINING: return "Mining area";
            case WOODCUTTING: return "Woodcutting area";
            default: return "Gathering area";
        }
    }

    static String combat(WorldPoint destination, CombatProfitMethod method)
    {
        if (destination == null) return "Nearby combat area";
        if (is(destination, 3229, 3298, 0)) return "Lumbridge Chicken Farm";
        if (is(destination, 3252, 3270, 0)) return "Lumbridge Cow Field";
        return method == null ? "Combat area" : method.npcName + " area";
    }

    private static boolean is(WorldPoint point, int x, int y, int plane)
    {
        return point.getX() == x && point.getY() == y && point.getPlane() == plane;
    }
}
