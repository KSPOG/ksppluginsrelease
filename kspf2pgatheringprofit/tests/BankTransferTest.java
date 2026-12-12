package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import static net.runelite.client.plugins.microbot.kspf2pgatheringprofit.BankTransfer.Result.*;

public final class BankTransferTest
{
    public static void main(String[] args)
    {
        BankTransfer coins = new BankTransfer(995, 4, 77, 1000);
        assert coins.observe(4, 2000) == WAIT;
        assert coins.observe(80, 6500) == WAIT;
        assert coins.observe(81, 9000) == COMPLETE;
        assert coins.observe(82, 9000) == REVIEW;
        assert coins.observe(3, 9000) == REVIEW;
        assert coins.observe(4, 13000) == REVIEW;
        assert coins.observe(4, 900) == REVIEW;
        BankTransfer hides = new BankTransfer(1739, 28, 0, 1000);
        assert hides.observe(10, 3000) == WAIT;
        assert hides.observe(0, 4000) == COMPLETE;
        assert hides.observe(29, 4000) == REVIEW;
        BankTransfer large = new BankTransfer(995, Integer.MAX_VALUE, 1, 0);
        assert large.observe(Integer.MIN_VALUE, 100) == REVIEW;
        System.out.println("Partial, delayed, reversed, excessive and timed-out bank transfers passed.");
    }
}
