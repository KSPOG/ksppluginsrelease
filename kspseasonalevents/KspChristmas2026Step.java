package net.runelite.client.plugins.microbot.kspseasonalevents;

/** Ordered checkpoints from A Change of Claus. Coordinates are search anchors unless explicitly player-verified. */
public enum KspChristmas2026Step {
    INTRO("Talk to Anti-Santa at the castle gates", Kind.TALK, "Anti-Santa", 3212, 3434, 12),
    // Player-confirmed world tile (3210, 3438, 0), scene ID 63575, active definition 63574. Radius 0 is exact.
    DECORATE_GATE("Interact with decoration box by Anti-Santa", Kind.DECORATION, "", 3210, 3438, 0),
    DECORATE_STORE("Interact with decoration box by the General Store", Kind.DECORATION, "", 3216, 3416, 9),
    DECORATE_CAGES("Interact with decoration box by Toby and the cages", Kind.DECORATION, "", 3228, 3402, 10),
    DECORATE_INN("Interact with decoration box by the Blue Moon Inn", Kind.DECORATION, "", 3216, 3403, 9),
    REPORT_DECORATIONS("Return to Anti-Santa for Santa's letter", Kind.TALK, "Anti-Santa", 3212, 3428, 15),
    READ_LETTER("Read Santa's letter", Kind.LETTER, "", 0, 0, 0),
    OPEN_PRESENTS("Open the present box near Horvik (JOLLY)", Kind.LOCK, "", 3224, 3428, 14),
    DELIVER_ROLAND("Give Roland his present (north of Zamorakian chapel)", Kind.GIFT, "Roland", 3250, 3388, 30),
    DELIVER_FELIX("Give Felix his present (south of Blue Moon Inn)", Kind.GIFT, "Felix", 3215, 3389, 22),
    DELIVER_MADELINE("Give Madeline her present (by Apothecary)", Kind.GIFT, "Madeline", 3196, 3404, 22),
    MEET_SOUTHEAST("Find Anti-Santa east of the cages", Kind.TALK, "Anti-Santa", 3239, 3401, 13),
    GET_DUST("Meet Anti-Santa in the square for magic dust", Kind.TALK, "Anti-Santa", 3212, 3428, 12),
    DUST_FIEND("Use magic dust on the Ice Fiend near Anti-Santa", Kind.DUST, "Ice Fiend", 3212, 3428, 15),
    DUST_SPIDER("Use magic dust on the Spider west of Aubury", Kind.DUST, "Spider", 3248, 3401, 17),
    DUST_CRAB("Use magic dust on the Frost Crab south of Thessalia", Kind.DUST, "Frost Crab", 3207, 3406, 18),
    FINAL_TALK("Return to Anti-Santa in the square for the completion scroll", Kind.FINAL, "Anti-Santa", 3212, 3428, 12);

    enum Kind { TALK, DECORATION, LETTER, LOCK, GIFT, DUST, FINAL }

    public static final String LOCK_CODE = "JOLLY";
    final String instruction;
    final Kind kind;
    final String target;
    final int x, y, radius;

    KspChristmas2026Step(String instruction, Kind kind, String target, int x, int y, int radius) {
        this.instruction = instruction;
        this.kind = kind;
        this.target = target;
        this.x = x;
        this.y = y;
        this.radius = radius;
    }

    public KspChristmas2026Step next() {
        return this == FINAL_TALK ? this : values()[ordinal() + 1];
    }

    public boolean allowsManualConfirmation() { return this != FINAL_TALK; }

    @Override public String toString() { return (ordinal() + 1) + ". " + instruction; }
}
