package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

/** A single inventory change requested from the bank. Never retry an ambiguous withdrawal. */
final class BankTransfer
{
    enum Result { WAIT, COMPLETE, REVIEW }

    final int item, bankItem;
    private final long bankTarget;
    private final int bankStart;
    private final int before;
    private final long target;
    private final long started;
    private final int epoch;

    BankTransfer(int item, int before, int withdrawal, long started, int epoch, int bankItem, int bankBefore)
    {
        if (bankItem <= 0 || bankBefore < 0 || item <= 0 || before < 0 || withdrawal < 0)
            throw new IllegalArgumentException("Invalid bank transfer");
        this.item = item;
        this.before = before;
        // Zero denotes deposit-all for this item.
        target = withdrawal == 0 ? 0 : (long) before + withdrawal;
        this.bankItem = bankItem;
        bankStart = bankBefore;
        bankTarget = bankBefore + (before - target);
        this.started = started;
        this.epoch = epoch;
    }

    Result observe(int current, long now, int liveEpoch, int bankNow)
    {
        // Inventory and bank container updates can arrive on different ticks.
        if (now < started || now - started >= 12000 || bankTarget < 0 || bankTarget > Integer.MAX_VALUE)
            return Result.REVIEW;
        if (liveEpoch > epoch && liveEpoch > 0
                && (bankNow < Math.min(bankStart, bankTarget) || bankNow > Math.max(bankStart, bankTarget)))
            return Result.REVIEW;
        if (current == target && liveEpoch > epoch && liveEpoch > 0 && bankNow == bankTarget)
            return Result.COMPLETE;
        if (current < Math.min(before, target) || current > Math.max(before, target))
            return Result.REVIEW;
        return Result.WAIT;
    }
}
