package net.runelite.client.plugins.microbot.kspsmartenchant;

import net.runelite.api.ItemID;

/** GE-tradeable jewellery enchantments. Quest-bound/untradeable results are excluded. */
@SuppressWarnings("deprecation")
public enum EnchantRecipe {
    AUTOMATIC("Automatic (best eligible)", -1, -1, null, false),
    SAPPHIRE_AMULET("Amulet of magic", ItemID.SAPPHIRE_AMULET, ItemID.AMULET_OF_MAGIC, EnchantTier.ONE, false),
    SAPPHIRE_RING("Ring of recoil", ItemID.SAPPHIRE_RING, ItemID.RING_OF_RECOIL, EnchantTier.ONE, true),
    SAPPHIRE_NECKLACE("Games necklace(8)", ItemID.SAPPHIRE_NECKLACE, ItemID.GAMES_NECKLACE8, EnchantTier.ONE, true),
    SAPPHIRE_BRACELET("Bracelet of clay", ItemID.SAPPHIRE_BRACELET, ItemID.BRACELET_OF_CLAY, EnchantTier.ONE, true),
    OPAL_RING("Ring of pursuit", ItemID.OPAL_RING, ItemID.RING_OF_PURSUIT, EnchantTier.ONE, true),
    OPAL_NECKLACE("Dodgy necklace", ItemID.OPAL_NECKLACE, ItemID.DODGY_NECKLACE, EnchantTier.ONE, true),
    OPAL_AMULET("Amulet of bounty", ItemID.OPAL_AMULET, ItemID.AMULET_OF_BOUNTY, EnchantTier.ONE, true),
    OPAL_BRACELET("Expeditious bracelet", ItemID.OPAL_BRACELET, ItemID.EXPEDITIOUS_BRACELET, EnchantTier.ONE, true),
    EMERALD_AMULET("Amulet of defence", ItemID.EMERALD_AMULET, ItemID.AMULET_OF_DEFENCE, EnchantTier.TWO, false),
    EMERALD_RING("Ring of dueling(8)", ItemID.EMERALD_RING, ItemID.RING_OF_DUELING8, EnchantTier.TWO, true),
    EMERALD_NECKLACE("Binding necklace", ItemID.EMERALD_NECKLACE, ItemID.BINDING_NECKLACE, EnchantTier.TWO, true),
    EMERALD_BRACELET("Castle wars bracelet(3)", ItemID.EMERALD_BRACELET, ItemID.CASTLE_WARS_BRACELET3, EnchantTier.TWO, true),
    JADE_RING("Ring of returning(5)", ItemID.JADE_RING, ItemID.RING_OF_RETURNING5, EnchantTier.TWO, true),
    JADE_NECKLACE("Necklace of passage(5)", ItemID.JADE_NECKLACE, ItemID.NECKLACE_OF_PASSAGE5, EnchantTier.TWO, true),
    JADE_AMULET("Amulet of chemistry", ItemID.JADE_AMULET, ItemID.AMULET_OF_CHEMISTRY, EnchantTier.TWO, true),
    JADE_BRACELET("Flamtaer bracelet", ItemID.JADE_BRACELET, ItemID.FLAMTAER_BRACELET, EnchantTier.TWO, true),
    RUBY_AMULET("Amulet of strength", ItemID.RUBY_AMULET, ItemID.AMULET_OF_STRENGTH, EnchantTier.THREE, false),
    RUBY_RING("Ring of forging", ItemID.RUBY_RING, ItemID.RING_OF_FORGING, EnchantTier.THREE, true),
    RUBY_BRACELET("Inoculation bracelet", ItemID.RUBY_BRACELET, ItemID.INOCULATION_BRACELET, EnchantTier.THREE, true),
    TOPAZ_RING("Efaritay's aid", ItemID.TOPAZ_RING, ItemID.EFARITAYS_AID, EnchantTier.THREE, true),
    TOPAZ_NECKLACE("Necklace of faith", ItemID.TOPAZ_NECKLACE, ItemID.NECKLACE_OF_FAITH, EnchantTier.THREE, true),
    TOPAZ_AMULET("Burning amulet(5)", ItemID.TOPAZ_AMULET, ItemID.BURNING_AMULET5, EnchantTier.THREE, true),
    TOPAZ_BRACELET("Bracelet of slaughter", ItemID.TOPAZ_BRACELET, ItemID.BRACELET_OF_SLAUGHTER, EnchantTier.THREE, true),
    DIAMOND_AMULET("Amulet of power", ItemID.DIAMOND_AMULET, ItemID.AMULET_OF_POWER, EnchantTier.FOUR, false),
    DIAMOND_RING("Ring of life", ItemID.DIAMOND_RING, ItemID.RING_OF_LIFE, EnchantTier.FOUR, true),
    DIAMOND_NECKLACE("Phoenix necklace", ItemID.DIAMOND_NECKLACE, ItemID.PHOENIX_NECKLACE, EnchantTier.FOUR, true),
    DIAMOND_BRACELET("Abyssal bracelet(5)", ItemID.DIAMOND_BRACELET, ItemID.ABYSSAL_BRACELET5, EnchantTier.FOUR, true),
    DRAGONSTONE_RING("Ring of wealth", ItemID.DRAGONSTONE_RING, ItemID.RING_OF_WEALTH, EnchantTier.FIVE, true),
    DRAGONSTONE_NECKLACE("Skills necklace", ItemID.DRAGON_NECKLACE, ItemID.SKILLS_NECKLACE, EnchantTier.FIVE, true),
    DRAGONSTONE_AMULET("Amulet of glory", ItemID.DRAGONSTONE_AMULET, ItemID.AMULET_OF_GLORY, EnchantTier.FIVE, true),
    DRAGONSTONE_BRACELET("Combat bracelet", ItemID.DRAGONSTONE_BRACELET, ItemID.COMBAT_BRACELET, EnchantTier.FIVE, true),
    ONYX_RING("Ring of stone", ItemID.ONYX_RING, ItemID.RING_OF_STONE, EnchantTier.SIX, true),
    ONYX_NECKLACE("Berserker necklace", ItemID.ONYX_NECKLACE, ItemID.BERSERKER_NECKLACE, EnchantTier.SIX, true),
    ONYX_AMULET("Amulet of fury", ItemID.ONYX_AMULET, ItemID.AMULET_OF_FURY, EnchantTier.SIX, true),
    ONYX_BRACELET("Regen bracelet", ItemID.ONYX_BRACELET, ItemID.REGEN_BRACELET, EnchantTier.SIX, true),
    ZENYTE_RING("Ring of suffering", ItemID.ZENYTE_RING, ItemID.RING_OF_SUFFERING, EnchantTier.SEVEN, true),
    ZENYTE_NECKLACE("Necklace of anguish", ItemID.ZENYTE_NECKLACE, ItemID.NECKLACE_OF_ANGUISH, EnchantTier.SEVEN, true),
    ZENYTE_AMULET("Amulet of torture", ItemID.ZENYTE_AMULET, ItemID.AMULET_OF_TORTURE, EnchantTier.SEVEN, true),
    ZENYTE_BRACELET("Tormented bracelet", ItemID.ZENYTE_BRACELET, ItemID.TORMENTED_BRACELET, EnchantTier.SEVEN, true);

    final String label;
    final int inputId;
    final int outputId;
    final EnchantTier tier;
    final boolean membersOnly;

    EnchantRecipe(String label, int inputId, int outputId, EnchantTier tier, boolean membersOnly) {
        this.label = label;
        this.inputId = inputId;
        this.outputId = outputId;
        this.tier = tier;
        this.membersOnly = membersOnly;
    }

    boolean available(int level, boolean members) {
        return tier != null && level >= tier.level && (!membersOnly || members);
    }

    @Override public String toString() { return label; }
}
