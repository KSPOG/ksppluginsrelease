package net.runelite.client.plugins.microbot.kspstandaloneflipper;

final class StandaloneFlipperStrategy {
    private StandaloneFlipperStrategy() {}

    static int deviation(int value, int reference) {
        if (reference <= 0 || value <= 0) return Integer.MAX_VALUE;
        return (int)
                Math.min(
                        Integer.MAX_VALUE,
                        (Math.abs((long) value - reference) * 100 + reference - 1) / reference);
    }

    static boolean eligible(
            boolean requiresMembers, boolean members, int deviation, int threshold) {
        return (!requiresMembers || members) && (threshold <= 0 || deviation <= threshold);
    }

    static long tax(int price) {
        return Math.min(5_000_000L, price * 2L / 100L);
    }

    static long margin(int buy, int sell) {
        return (long) sell - buy - tax(sell);
    }

    static int quantity(int coins, int cap, int price, int limit, int max, int volume) {
        if (price <= 0 || limit <= 0 || volume <= 0) return 0;
        return Math.max(
                0,
                Math.min(
                        Math.min(Math.min(coins, cap) / price, limit),
                        Math.min(max, Math.max(1, volume / 10))));
    }

    static boolean fresh(long stamp, long now, int age) {
        return stamp > 0 && stamp <= now && now - stamp <= age;
    }
}
