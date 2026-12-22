package net.runelite.client.plugins.microbot.kspsmartenchant;

public enum EnchantPriority {
    PROFIT("Highest projected GP/h"),
    MAGIC_XP("Highest Magic XP/h (profitable only)"),
    BALANCED("Balanced GP and Magic XP");
    private final String label;
    EnchantPriority(String label) { this.label = label; }
    @Override public String toString() { return label; }
}
