package net.runelite.client.plugins.microbot.kspstandaloneflipper;

/** Independent retry budgets for approaching the GE, opening a bank and talking to the clerk. */
final class ExchangeAccess {
    enum Target { WALK, BANK, CLERK }
    private final long[] next = new long[Target.values().length];
    private final int[] attempts = new int[next.length];

    void arrived(Target target) {
        next[target.ordinal()] = 0;
        attempts[target.ordinal()] = 0;
    }

    boolean request(Target target, long now) {
        int i = target.ordinal();
        if (now < next[i]) return false;
        long delay = target == Target.WALK ? 15000L : 2500L;
        next[i] = now + (attempts[i] == 2 ? 60000L : delay << attempts[i]);
        attempts[i] = (attempts[i] + 1) % 3;
        return true;
    }
}
