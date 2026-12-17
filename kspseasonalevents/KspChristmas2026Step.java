package net.runelite.client.plugins.microbot.kspseasonalevents;

/** Ordered checkpoints from A Change of Claus. Coordinates are search anchors unless explicitly player-verified. */
public enum KspChristmas2026Step {
    INTRO("Talk to Anti-Santa at the castle gates", Kind.TALK, "Anti-Santa", 3212, 3434, 12),
    // First box's ID and tile are confirmed. The other checkpoints retain their
    // requested landmark anchors until the corresponding exact tile is verified.
    DECORATE_GATE("Interact with decoration box by Anti-Santa", Kind.DECORATION, "", 3210, 3438, 0, 63575),
    DECORATE_STORE("Interact with decoration box by the General Store", Kind.DECORATION, "", 3216, 3415, 9),
    DECORATE_CAGES("Interact with decoration box by Toby and the cages", Kind.DECORATION, "", 3225, 3415, 10),
    DECORATE_INN("Interact with decoration box by the Blue Moon Inn", Kind.DECORATION, "", 3216, 3403, 9),
    REPORT_DECORATIONS("Return to Anti-Santa for Santa's letter", Kind.TALK, "Anti-Santa", 3212, 3428, 15),
    READ_LETTER("Read Santa's letter", Kind.LETTER, "", 0, 0, 0),
    OPEN_PRESENTS("Interact with the Box of presents by Horvik (JOLLY)", Kind.LOCK, "", 3236, 3432, 0),
    TALK_AFTER_PRESENTS("Talk to Anti-Santa beside the unlocked present box", Kind.TALK, "Anti-Santa", 3236, 3432, 10),
    DELIVER_ROLAND("Give Roland his present (north of Zamorakian chapel)", Kind.GIFT, "Roland", 3250, 3388, 30),
    DELIVER_FELIX("Give Felix his present (south of Blue Moon Inn)", Kind.GIFT, "Felix", 3215, 3389, 22),
    DELIVER_MADELINE("Give Madeline her present (by Apothecary)", Kind.GIFT, "Madeline", 3196, 3404, 22),
    MEET_SOUTHEAST("Find Anti-Santa east of the cages", Kind.TALK, "Anti-Santa", 3239, 3401, 13),
    GET_DUST("Meet Anti-Santa in the square for magic dust", Kind.TALK, "Anti-Santa", 3212, 3428, 12),
    DUST_FIEND("Use magic dust on the Ice Fiend near Anti-Santa", Kind.DUST, "Icefiend", 3212, 3428, 15),
    DUST_SPIDER("Use magic dust on the Spider west of Aubury", Kind.DUST, "Spider Minion", 3248, 3401, 17),
    DUST_CRAB("Use magic dust on the Frost Crab south of Thessalia", Kind.DUST, "Crab Minion", 3207, 3406, 18),
    FINAL_TALK("Return to Anti-Santa in the square for the completion scroll", Kind.FINAL, "Anti-Santa", 3212, 3428, 12);

    enum Kind { TALK, DECORATION, LETTER, LOCK, GIFT, DUST, FINAL }

    public static final String LOCK_CODE = "JOLLY";
    final String instruction;
    final Kind kind;
    final String target;
    final int x, y, radius;
    final int decorationObjectId;

    KspChristmas2026Step(String instruction, Kind kind, String target, int x, int y, int radius) {
        this(instruction, kind, target, x, y, radius, -1);
    }

    KspChristmas2026Step(String instruction, Kind kind, String target, int x, int y,
                         int radius, int decorationObjectId) {
        this.instruction = instruction;
        this.kind = kind;
        this.target = target;
        this.x = x;
        this.y = y;
        this.radius = radius;
        this.decorationObjectId = decorationObjectId;
    }

    // Raw IDs/tile pairs from the Object Examiner. The video guide confirms
    // that the General Store has multiple interchangeable boxes, followed by
    // separate objectives farther south. Treat the observed northern cluster
    // as Store candidates only rather than assigning one ID to each objective.
    private static final int[][] OBSERVED_BOXES = {
            {63575, 3210, 3438, 0}, {63589, 3213, 3419, 0},
            {63595, 3215, 3421, 0}, {63942, 3219, 3421, 0}
    };

    static boolean knownDecorationId(int id) {
        for (int[] box : OBSERVED_BOXES) if (box[0] == id) return true;
        return false;
    }

    static boolean observedDecoration(int id, int x, int y, int plane) {
        for (int[] box : OBSERVED_BOXES) {
            if (box[0] == id && box[1] == x && box[2] == y && box[3] == plane) return true;
        }
        return false;
    }

    private static boolean observedStoreTile(int px, int py, int plane) {
        for (int i = 1; i < OBSERVED_BOXES.length; i++) {
            int[] box = OBSERVED_BOXES[i];
            if (box[1] == px && box[2] == py && box[3] == plane) return true;
        }
        return false;
    }

    int distanceToLandmark(int px, int py) {
        return Math.max(Math.abs(x - px), Math.abs(y - py));
    }

    /**
     * The observed Store cluster counts once, never towards Toby or the Inn.
     * The walkthrough places both later objectives farther south. Remaining
     * unknown box tiles are split by proximity to the two southern landmarks.
     */
    boolean matchesDecorationArea(int px, int py, int plane) {
        if (kind != Kind.DECORATION || plane != 0) return false;
        int distance = distanceToLandmark(px, py);
        if (distance > radius) return false;
        if (radius == 0) return distance == 0;
        if (this == DECORATE_STORE) return observedStoreTile(px, py, plane);
        // All observed Store boxes are at y >= 3419; the next two are south.
        if (py >= 3419 || observedStoreTile(px, py, plane)) return false;
        for (KspChristmas2026Step other : values()) {
            if (other == this || other.kind != Kind.DECORATION
                    || other == DECORATE_STORE || other == DECORATE_GATE) continue;
            int otherDistance = other.distanceToLandmark(px, py);
            if (otherDistance <= other.radius && (otherDistance < distance
                    || otherDistance == distance && other.ordinal() > ordinal())) return false;
        }
        return true;
    }

    public KspChristmas2026Step next() {
        return this == FINAL_TALK ? this : values()[ordinal() + 1];
    }

    public boolean allowsManualConfirmation() { return this != FINAL_TALK; }

    @Override public String toString() { return (ordinal() + 1) + ". " + instruction; }
}
