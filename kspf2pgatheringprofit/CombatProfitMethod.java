package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import net.runelite.api.coords.WorldPoint;

/**
 * Free-to-play combat profit candidates. Requirements are conservative
 * recommendations for automated combat, not game-enforced unlock levels.
 *
 * GUIDE estimates are comparative starting assumptions, not guaranteed profit.
 * AUTO only travels to verified, straightforward surface locations. Other
 * targets require the player to enter their combat area before selection;
 * quests, safespots, keys, doors and ladders must not be bypassed.
 */
public enum CombatProfitMethod
{
    CHICKENS("Chicken", 1, 1, 0, true, new WorldPoint(3235, 3295, 0),
            "Feather", "Bones"),
    COWS("Cow", 12, 1, 0, true, new WorldPoint(3174, 3336, 0),
            "Cowhide", "Bones", "Raw beef"),
    MONKEYS("Monkey", 5, 1, 32_000, false, null, "Monkey bones"),
    BEARS("Bear", 30, 1, 15_000, false, null, "Bear fur"),
    IMPS("Imp", 25, 1, 49_000, false, null,
            "Black bead", "Red bead", "White bead", "Yellow bead", "Mind talisman"),
    WIZARDS("Wizard", 25, 1, 26_000, false, null,
            "Law rune", "Nature rune", "Cosmic rune", "Fire rune", "Water rune"),
    DARK_WIZARDS("Dark wizard", 41, 40, 21_000, false, null,
            "Law rune", "Nature rune", "Fire talisman", "Water talisman"),
    ZAMORAK_MONKS("Monk of Zamorak", 40, 1, 24_000, false, null,
            "Law rune", "Nature rune", "Wine of zamorak"),
    HILL_GIANTS("Hill Giant", 40, 30, 64_000, false, null,
            "Big bones", "Limpwurt root", "Giant key"),
    ELEMENTAL_WIZARDS("Fire wizard", 40, 31, 50_000, false, null,
            "Fire talisman", "Nature rune", "Law rune"),
    MOSS_GIANTS("Moss giant", 55, 40, 0, false, null,
            "Big bones", "Mossy key", "Limpwurt root"),
    FLESH_CRAWLERS("Flesh Crawler", 40, 1, 0, false, null,
            "Nature rune", "Law rune", "Herb"),
    GIANT_SPIDERS("Giant spider", 55, 40, 0, false, null,
            "Coins"),
    LESSER_DEMONS("Lesser demon", 65, 50, 0, false, null,
            "Rune med helm", "Fire rune", "Chaos rune"),
    CHAOS_DWARVES("Chaos dwarf", 60, 40, 64_000, false, null,
            "Muddy key", "Mithril bar", "Nature rune", "Law rune"),
    ANKOU("Ankou", 65, 50, 28_000, false, null,
            "Law rune", "Death rune", "Blood rune", "Coins"),
    OGRESSES("Ogress Warrior", 70, 60, 88_000, false, null,
            "Rune full helm", "Rune med helm", "Rune battleaxe", "Nature rune",
            "Law rune", "Limpwurt root", "Big bones"),
    OGRE_SHAMANS("Ogress Shaman", 85, 80, 147_000, false, null,
            "Rune full helm", "Rune med helm", "Rune battleaxe", "Nature rune",
            "Law rune", "Limpwurt root", "Big bones");

    public final String npcName;
    public final int recommendedCombat;
    public final int recommendedRanged;
    public final int guideGpHour;
    public final boolean simpleSurfaceLocation;
    public final WorldPoint location;
    public final String[] preferredDrops;

    CombatProfitMethod(String npcName, int recommendedCombat, int recommendedRanged,
                       int guideGpHour, boolean simpleSurfaceLocation,
                       WorldPoint location, String... preferredDrops)
    {
        this.npcName = npcName;
        this.recommendedCombat = recommendedCombat;
        this.recommendedRanged = recommendedRanged;
        this.guideGpHour = guideGpHour;
        this.simpleSurfaceLocation = simpleSurfaceLocation;
        this.location = location;
        this.preferredDrops = preferredDrops;
    }

    public boolean matchesNpc(String name)
    {
        if (name == null) return false;
        if (this == ELEMENTAL_WIZARDS)
            return "Fire wizard".equalsIgnoreCase(name)
                    || "Water wizard".equalsIgnoreCase(name)
                    || "Air wizard".equalsIgnoreCase(name)
                    || "Earth wizard".equalsIgnoreCase(name);
        return npcName.equalsIgnoreCase(name);
    }

    public boolean preferredDrop(String name)
    {
        if (name == null) return false;
        for (String drop : preferredDrops)
            if (drop.equalsIgnoreCase(name)) return true;
        return false;
    }

    public static CombatProfitMethod selected(KspF2pGatheringProfitConfig.CombatTarget target)
    {
        if (target == null || target == KspF2pGatheringProfitConfig.CombatTarget.AUTO) return null;
        return valueOf(target.name());
    }
}
