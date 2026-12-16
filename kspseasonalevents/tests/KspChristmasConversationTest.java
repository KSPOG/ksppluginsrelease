package net.runelite.client.plugins.microbot.kspseasonalevents;

public final class KspChristmasConversationTest {
    public static void main(String[] args) {
        KspChristmasConversation c = new KspChristmasConversation();
        // Clicking an NPC without seeing a Continue page is not evidence.
        assert !c.closed(25_000L);
        c.continued();
        assert !c.closed(26_000L);
        assert !c.closed(27_999L);
        // A new page or cutscene invalidates the previous gap.
        c.visible();
        assert !c.closed(30_000L);
        c.continued();
        assert !c.closed(31_000L);
        assert c.closed(33_000L);
        c.reset();
        assert !c.closed(90_000L);
        assert KspChristmas2026Step.INTRO.next() == KspChristmas2026Step.DECORATE_GATE;
        assert KspChristmas2026Step.MEET_SOUTHEAST.next() == KspChristmas2026Step.GET_DUST;
        System.out.println("PASS Christmas dialogue completion and checkpoint transitions");
    }
}
