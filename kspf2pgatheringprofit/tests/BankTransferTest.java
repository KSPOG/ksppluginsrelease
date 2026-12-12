package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import static net.runelite.client.plugins.microbot.kspf2pgatheringprofit.BankTransfer.Result.*;

public final class BankTransferTest
{
    public static void main(String[] args)
    {
        BankTransfer coins = new BankTransfer(995, 4, 77, 1000, 7);
        assert coins.observe(81, 2000, 7) == WAIT;
        assert coins.observe(81, 2000, 0) == WAIT;
        assert coins.observe(81, 13000, 7) == REVIEW;
        assert coins.observe(4, 2000, 8) == WAIT;
        assert coins.observe(80, 6500, 8) == WAIT;
        assert coins.observe(81, 9000, 8) == COMPLETE;
        assert coins.observe(82, 9000, 8) == REVIEW;
        assert coins.observe(3, 9000, 8) == REVIEW;
        assert coins.observe(4, 13000, 8) == REVIEW;
        assert coins.observe(4, 900, 8) == REVIEW;
        BankTransfer hides = new BankTransfer(1739, 28, 0, 1000, 7);
        assert hides.observe(10, 3000, 8) == WAIT;
        assert hides.observe(0, 4000, 8) == COMPLETE;
        assert hides.observe(29, 4000, 8) == REVIEW;
        BankTransfer large = new BankTransfer(995, Integer.MAX_VALUE, 1, 0, 7);
        assert large.observe(Integer.MIN_VALUE, 100, 8) == REVIEW;
        System.out.println("Partial, delayed, reversed, excessive and timed-out bank transfers passed.");
    }
}
