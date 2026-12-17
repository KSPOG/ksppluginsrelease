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
        // The player log shows Roland's item consumed at 02:16:23,
        // followed by a dialogue visible at 02:16:24.
        assert !c.receiptClosed(false, 0L);
        assert !c.receiptClosed(true, 23_000L) : "Never advance immediately on consumption";
        assert !c.receiptClosed(true, 23_900L) : "Allow the late recipient dialogue to open";
        c.visible(); // 02:16:24, now still owned by Roland's checkpoint.
        assert !c.receiptClosed(true, 25_000L);
        c.visible(); // next dialogue page or cutscene.
        assert !c.receiptClosed(true, 27_000L);
        assert !c.receiptClosed(true, 29_999L) : "Wait a full stable three seconds";
        assert c.receiptClosed(true, 30_000L);
        c.reset();
        assert !c.receiptClosed(true, 31_000L) : "Felix must get a fresh settling window";
        assert !c.receiptClosed(false, 32_000L) : "Transient inventory change is not proof";
        assert !c.receiptClosed(true, 34_000L);
        assert !c.receiptClosed(true, 36_999L);
        assert c.receiptClosed(true, 37_000L) : "A receipt without dialogue can still complete";
        c.reset();
        assert !c.receiptClosed(true, 38_000L);
        c.visible(); // cutscene or an open combination lock.
        assert !c.receiptClosed(true, 42_000L);
        assert c.receiptClosed(true, 45_000L);
        assert KspChristmas2026Step.DELIVER_ROLAND.next() == KspChristmas2026Step.DELIVER_FELIX;
        assert KspChristmas2026Step.DELIVER_FELIX.next() == KspChristmas2026Step.DELIVER_MADELINE;
        assert KspChristmas2026Step.DELIVER_MADELINE.next() == KspChristmas2026Step.MEET_SOUTHEAST;
        assert KspChristmas2026Step.INTRO.next() == KspChristmas2026Step.DECORATE_GATE;
        assert KspChristmas2026Step.MEET_SOUTHEAST.next() == KspChristmas2026Step.GET_DUST;
        System.out.println("PASS Christmas dialogue completion, delayed gift dialogue, stable receipts and checkpoint transitions");
    }
}
