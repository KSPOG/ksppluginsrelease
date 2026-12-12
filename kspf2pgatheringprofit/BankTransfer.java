package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

/** A single inventory change requested from the bank. Never retry an ambiguous withdrawal. */
final class BankTransfer
{
    enum Result { WAIT, COMPLETE, REVIEW }

    final int item;
    private final int before;
    private final long target;
    private final long started;

    BankTransfer(int item, int before, int withdrawal, long started)
    {
        if (item <= 0 || before < 0 || withdrawal < 0)
            throw new IllegalArgumentException("Invalid bank transfer");
        this.item = item;
        this.before = before;
        // Zero denotes deposit-all for this item.
        target = withdrawal == 0 ? 0 : (long) before + withdrawal;
        this.started = started;
    }

    Result observe(int current, long now)
    {
        if (current == target) return Result.COMPLETE;
        if (current < Math.min(before, target) || current > Math.max(before, target)
                || now < started || now - started >= 12000)
            return Result.REVIEW;
        return Result.WAIT;
    }
}
