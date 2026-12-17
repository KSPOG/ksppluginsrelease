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
        // Live step 13: Talk-to at 02:20:52, last Continue at 02:20:59,
        // cutscene ends before the 02:21:17 review. The previous timeout
        // was already exhausted by the first post-cutscene tick.
        c.reset();
        long actionAt = 52_000L, lastDialogueAt = 59_000L, timeout = 15_000L;
        c.continued();
        assert c.hasContinued();
        assert c.observeCutscene(true, 59_300L) == KspChristmasConversation.CutsceneTransition.STARTED;
        assert c.observeCutscene(true, 76_900L) == KspChristmasConversation.CutsceneTransition.NONE;
        assert !c.actionTimedOut(76_900L, actionAt, lastDialogueAt, timeout);
        assert !c.closed(76_900L) : "Never advance while the cutscene runs";
        assert !c.receiptClosed(true, 76_900L);
        assert c.observeCutscene(false, 77_000L) == KspChristmasConversation.CutsceneTransition.ENDED;
        assert !c.closed(77_000L) : "Give the post-cutscene dialogue time to settle";
        assert !c.actionTimedOut(77_000L, actionAt, lastDialogueAt, timeout);
        assert c.observeCutscene(false, 78_999L) == KspChristmasConversation.CutsceneTransition.NONE;
        assert !c.closed(78_999L);
        assert c.closed(79_000L) : "Complete step 13 after stable closure, not the old timeout";
        assert !c.actionTimedOut(91_999L, actionAt, lastDialogueAt, timeout);
        assert c.actionTimedOut(92_000L, actionAt, lastDialogueAt, timeout) : "Fresh timeout remains bounded";
        c.reset();
        assert !c.hasContinued() : "New checkpoint must not inherit conversation evidence";
        assert !c.closed(100_000L);
        assert c.actionTimedOut(100_000L, actionAt, lastDialogueAt, timeout) : "No cutscene grace without evidence";
        // Multiple cutscenes, including a new page after one exits.
        c.continued();
        c.observeCutscene(true, 101_000L);
        c.observeCutscene(false, 121_000L);
        assert !c.closed(121_000L);
        c.continued();
        c.observeCutscene(true, 122_000L);
        c.observeCutscene(false, 141_000L);
        assert !c.closed(141_000L);
        assert c.closed(143_000L);
        assert !c.actionTimedOut(143_000L, 100_000L, 121_500L, timeout);
        assert KspChristmas2026Step.DELIVER_ROLAND.next() == KspChristmas2026Step.DELIVER_FELIX;
        assert KspChristmas2026Step.DELIVER_FELIX.next() == KspChristmas2026Step.DELIVER_MADELINE;
        assert KspChristmas2026Step.DELIVER_MADELINE.next() == KspChristmas2026Step.MEET_SOUTHEAST;
        assert KspChristmas2026Step.INTRO.next() == KspChristmas2026Step.DECORATE_GATE;
        assert KspChristmas2026Step.MEET_SOUTHEAST.next() == KspChristmas2026Step.GET_DUST;
        System.out.println("PASS Christmas dialogue completion, delayed gift dialogue, cutscene recovery, stable receipts and checkpoint transitions");
    }
}
