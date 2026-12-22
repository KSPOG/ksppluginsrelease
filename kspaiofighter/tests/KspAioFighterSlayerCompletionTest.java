package net.runelite.client.plugins.microbot.kspaiofighter;

public final class KspAioFighterSlayerCompletionTest
{
    public static void main(String[] args)
    {
        KspAioFighterSlayerCompletion tracker = new KspAioFighterSlayerCompletion();

        // No assignment or unavailable game value must not send the fighter to a bank.
        assert !tracker.observe(0, 100);
        assert !tracker.observe(-1, 200);
        assert !tracker.isTriggered();
        assert !tracker.markBankReached();

        // An ordinary countdown triggers exactly once when zero is observed.
        assert !tracker.observe(12, 300);
        assert !tracker.observe(2, 400);
        assert !tracker.observe(1, 500);
        assert tracker.observe(0, 600);
        assert tracker.isTriggered();
        assert !tracker.observe(0, 700);
        assert tracker.isLootWindow(2_999);
        assert !tracker.isLootWindow(3_000);
        assert !tracker.isBankReached();
        assert tracker.markBankReached();
        assert tracker.isBankReached();
        assert !tracker.markBankReached();

        // A newly assigned task must not un-latch a confirmed return.
        assert !tracker.observe(20, 3_100);
        assert tracker.isTriggered();

        // New runs and option changes clear a previous completion.
        tracker.reset();
        assert !tracker.isTriggered();
        assert !tracker.isBankReached();
        assert !tracker.observe(0, 4_000);

        // A login/world-hop varp reset is not a completion.
        assert !tracker.observe(15, 4_100);
        tracker.forgetAssignment();
        assert !tracker.observe(0, 4_200);
        assert !tracker.isTriggered();

        // Multiple kills on one tick can skip the count of one.
        assert !tracker.observe(3, 4_300);
        assert tracker.observe(0, 4_400);
        tracker.forgetAssignment();
        assert tracker.isTriggered(); // confirmed trip survives a break
        assert !tracker.observe(0, 4_500);
        assert tracker.markBankReached();

        System.out.println("PASS Slayer assignment completion, reset, final-loot window and one-shot bank arrival");
    }
}
