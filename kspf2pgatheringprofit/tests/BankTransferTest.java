package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import static net.runelite.client.plugins.microbot.kspf2pgatheringprofit.BankTransfer.Result.*;

public final class BankTransferTest
{
    public static void main(String[] args)
    {
        BankTransfer coins = new BankTransfer(995, 4, 77, 1000, 7, 995, 100);
        assert coins.observe(81, 2000, 7, 23) == WAIT;
        assert coins.observe(81, 2000, 0, 23) == WAIT;
        assert coins.observe(81, 13000, 7, 23) == REVIEW;
        assert coins.observe(4, 2000, 8, 23) == WAIT;
        assert coins.observe(80, 6500, 8, 23) == WAIT;
        assert coins.observe(81, 9000, 8, 23) == COMPLETE;
        assert coins.observe(82, 9000, 8, 23) == REVIEW;
        assert coins.observe(3, 9000, 8, 23) == REVIEW;
        assert coins.observe(4, 13000, 8, 23) == REVIEW;
        assert coins.observe(4, 900, 8, 23) == REVIEW;
        assert coins.observe(81, 2000, 9, 100) == WAIT;
        assert coins.observe(81, 13000, 9, 23) == REVIEW;
        assert coins.observe(4, 2000, 8, 101) == REVIEW;
        assert coins.observe(81, 2000, 8, 22) == REVIEW;
        assert coins.observe(81, 2000, 7, 22) == WAIT;
        BankTransfer notes = new BankTransfer(1740, 8, 0, 1000, 7, 1739, 2);
        assert notes.bankItem == 1739 && notes.observe(0, 2000, 8, 2) == WAIT;
        assert notes.observe(0, 2200, 9, 10) == COMPLETE;
        BankTransfer hides = new BankTransfer(1739, 28, 0, 1000, 7, 1739, 3);
        assert hides.observe(0, 3000, 8, 32) == REVIEW;
        assert hides.observe(0, 3000, 8, 2) == REVIEW;
        assert hides.observe(0, 3000, 8, 12) == WAIT;
        assert hides.observe(10, 3000, 8, 31) == WAIT;
        assert hides.observe(0, 4000, 8, 31) == COMPLETE;
        assert hides.observe(29, 4000, 8, 31) == REVIEW;
        BankTransfer large = new BankTransfer(995, Integer.MAX_VALUE, 1, 0, 7, 995, 1);
        assert large.observe(Integer.MIN_VALUE, 100, 8, 0) == REVIEW;
        System.out.println("Partial, delayed, reversed, excessive and timed-out bank transfers passed.");
    }
}
