package acup.gunfeel.ai;

/**
 * One holding its place in its squad's bounds (C3): when it holds, and whether it moves (AiHold's push hook stays with
 * the game). Server thread only (its scratch below is shared).
 */
public final class AiHoldBase {
    /** a hold seen this many ticks ago at most still holds (a soldier steps every tick) */
    public static final int FRESH = 1;
    /** the first ticks of a hold: still slowing from its run, not counted as moving (the stands) */
    public static final int SETTLE = 5;

    // the server thread's motion of the one asked; moving never re-enters
    private static final double[] MOTION = new double[3];

    private AiHoldBase() {
    }

    /** it holds its place this tick (AiCommander's leg) */
    public static void held(AiBotBase bot, long tick) {
        if (bot.holdAt < tick - FRESH) bot.holdSince = tick;
        bot.holdAt = tick;
    }

    /**
     * A push between x and y this tick: the one of them that holds its place against one of its side (it is not pushed,
     * the other goes round), or null: both or neither hold, or they are of two sides.
     */
    public static <B extends AiBotBase> @org.jspecify.annotations.Nullable B shielded(B x, B y, long tick) {
        boolean hx = holds(x, tick), hy = holds(y, tick);
        if (hx == hy || !AiSquadsBase.teamOf(x).equals(AiSquadsBase.teamOf(y))) return null;
        return hx ? x : y;
    }

    public static boolean holds(AiBotBase bot, long tick) {
        return bot.holdAt >= tick - FRESH;
    }

    /**
     * moving (its speed, Vec3.horizontalDistance of its motion), not counting a hold's first SETTLE ticks: still slowing
     * from its run; tick: its level's game time now
     */
    public static boolean moving(AiBotBase bot, long tick) {
        if (holds(bot, tick) && tick - bot.holdSince < SETTLE) return false;
        double[] m = MOTION;
        bot.body.motion(m);
        return Math.sqrt(m[0] * m[0] + m[2] * m[2]) >= 0.05;
    }
}
