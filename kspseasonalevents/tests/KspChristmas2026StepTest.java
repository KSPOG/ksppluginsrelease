package net.runelite.client.plugins.microbot.kspseasonalevents;

public final class KspChristmas2026StepTest {
    public static void main(String[] args) {
        KspChristmas2026Step[] steps = KspChristmas2026Step.values();
        assert steps.length == 18;
        assert steps[0] == KspChristmas2026Step.INTRO;
        int boxes = 0, gifts = 0, dust = 0;
        for (int i = 0; i < steps.length - 1; i++) {
            assert steps[i].next() == steps[i + 1];
            assert steps[i].allowsManualConfirmation();
            if (steps[i].kind == KspChristmas2026Step.Kind.DECORATION) boxes++;
            if (steps[i].kind == KspChristmas2026Step.Kind.GIFT) gifts++;
            if (steps[i].kind == KspChristmas2026Step.Kind.DUST) dust++;
        }
        assert boxes == 4 && gifts == 3 && dust == 3;
        assert KspChristmas2026Step.DECORATE_GATE.x == 3210;
        assert KspChristmas2026Step.DECORATE_GATE.y == 3438;
        assert KspChristmas2026Step.DECORATE_GATE.radius == 0;
        assert KspChristmas2026Step.DECORATE_STORE.radius > 0;
        assert KspChristmas2026Step.DECORATE_CAGES.radius > 0;
        assert KspChristmas2026Step.DECORATE_INN.radius > 0;
        assert KspChristmas2026Step.DECORATE_GATE.decorationObjectId == 63575;
        assert KspChristmas2026Step.DECORATE_GATE.next() == KspChristmas2026Step.DECORATE_STORE;
        assert KspChristmas2026Step.DECORATE_STORE.next() == KspChristmas2026Step.DECORATE_CAGES;
        assert KspChristmas2026Step.DECORATE_CAGES.next() == KspChristmas2026Step.DECORATE_INN;
        assert KspChristmas2026Step.DECORATE_INN.next() == KspChristmas2026Step.REPORT_DECORATIONS;
        assert KspChristmas2026Step.observedDecoration(63589,3213,3419,0);
        assert KspChristmas2026Step.observedDecoration(63595,3215,3421,0);
        assert KspChristmas2026Step.observedDecoration(63942,3219,3421,0);
        assert KspChristmas2026Step.DECORATE_STORE.matchesDecorationArea(3213,3419,0);
        assert !KspChristmas2026Step.DECORATE_CAGES.matchesDecorationArea(3213,3419,0);
        assert !KspChristmas2026Step.DECORATE_INN.matchesDecorationArea(3213,3419,0);
        assert KspChristmas2026Step.DECORATE_STORE.x == 3216 && KspChristmas2026Step.DECORATE_STORE.y == 3415;
        assert KspChristmas2026Step.DECORATE_CAGES.x == 3225 && KspChristmas2026Step.DECORATE_CAGES.y == 3415;
        assert KspChristmas2026Step.DECORATE_STORE.matchesDecorationArea(3215,3421,0);
        assert KspChristmas2026Step.DECORATE_STORE.matchesDecorationArea(3219,3421,0);
        assert !KspChristmas2026Step.DECORATE_CAGES.matchesDecorationArea(3215,3421,0);
        assert !KspChristmas2026Step.DECORATE_CAGES.matchesDecorationArea(3219,3421,0);
        assert !KspChristmas2026Step.DECORATE_INN.matchesDecorationArea(3219,3421,0);
        assert !KspChristmas2026Step.DECORATE_STORE.matchesDecorationArea(3225,3415,0);
        assert KspChristmas2026Step.DECORATE_CAGES.matchesDecorationArea(3225,3415,0);
        assert KspChristmas2026Step.DECORATE_INN.matchesDecorationArea(3216,3403,0);
        assert "JOLLY".equals(KspChristmas2026Step.LOCK_CODE);
        assert KspChristmas2026Step.OPEN_PRESENTS.x == 3236 && KspChristmas2026Step.OPEN_PRESENTS.y == 3432;
        assert KspChristmas2026Step.OPEN_PRESENTS.radius == 0;
        assert KspChristmas2026Step.OPEN_PRESENTS.next() == KspChristmas2026Step.TALK_AFTER_PRESENTS;
        assert KspChristmas2026Step.TALK_AFTER_PRESENTS.next() == KspChristmas2026Step.DELIVER_ROLAND;
        assert steps[17] == KspChristmas2026Step.FINAL_TALK;
        assert steps[17].next() == steps[17];
        assert !steps[17].allowsManualConfirmation();
        assert KspSeasonalEvent.HALLOWEEN.toString().equals("Halloween");
        assert KspSeasonalEvent.CHRISTMAS.toString().equals("Christmas");
        System.out.println("PASS Christmas walkthrough order, objective counts, terminal guard and event selector");
    }
}
