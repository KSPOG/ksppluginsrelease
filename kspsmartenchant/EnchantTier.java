package net.runelite.client.plugins.microbot.kspsmartenchant;

import net.runelite.client.plugins.microbot.util.magic.Rs2Spells;
import net.runelite.client.plugins.microbot.util.magic.Runes;
import net.runelite.client.plugins.microbot.util.magic.Rs2Staff;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/** One cast per piece of jewellery, using the standard spellbook. */
enum EnchantTier {
    ONE(7, 17.5, Rs2Spells.ENCHANT_SAPPHIRE_JEWELLERY, Runes.WATER, 1),
    TWO(27, 37, Rs2Spells.ENCHANT_EMERALD_JEWELLERY, Runes.AIR, 3),
    THREE(49, 59, Rs2Spells.ENCHANT_RUBY_JEWELLERY, Runes.FIRE, 5),
    FOUR(57, 67, Rs2Spells.ENCHANT_DIAMOND_JEWELLERY, Runes.EARTH, 10),
    FIVE(68, 78, Rs2Spells.ENCHANT_DRAGONSTONE_JEWELLERY, Runes.EARTH, 15, Runes.WATER, 15),
    SIX(87, 97, Rs2Spells.ENCHANT_ONYX_JEWELLERY, Runes.EARTH, 20, Runes.FIRE, 20),
    SEVEN(93, 110, Rs2Spells.ENCHANT_ZENYTE_JEWELLERY, Runes.BLOOD, 20, Runes.SOUL, 20);

    final int level;
    final double xp;
    final Rs2Spells spell;
    private final Map<Runes, Integer> runes;

    EnchantTier(int level, double xp, Rs2Spells spell, Runes first, int firstAmount) {
        this(level, xp, spell, first, firstAmount, null, 0);
    }

    EnchantTier(int level, double xp, Rs2Spells spell, Runes first, int firstAmount,
                Runes second, int secondAmount) {
        this.level = level;
        this.xp = xp;
        this.spell = spell;
        EnumMap<Runes, Integer> required = new EnumMap<>(Runes.class);
        required.put(Runes.COSMIC, 1);
        required.put(first, firstAmount);
        if (second != null) required.put(second, secondAmount);
        runes = Collections.unmodifiableMap(required);
    }

    Map<Runes, Integer> paidRunes(int staffId) {
        EnumMap<Runes, Integer> result = new EnumMap<>(runes);
        Rs2Staff staff = Rs2Staff.byItemId(staffId);
        if (staff != null) {
            // Do not assume charged cosmic staves, tomes or consumable rune sources are free.
            result.keySet().removeIf(r -> (r == Runes.AIR || r == Runes.WATER
                    || r == Runes.EARTH || r == Runes.FIRE) && staff.provides(r));
        }
        return result;
    }
}
