package acup.ntmarms.gl54;

/**
 * The grenades in the GL-54's magazine, as they lie in its model: two columns, nose ahead, the next one to go on top. All it
 * holds (Gl54Hud.CAPACITY) have their place there. A grenade is the two models of its parts, the spent case's (Gl54Casing)
 * and the one that flies (gl54_shell, one wide), set together; seen while the magazine is out of the gun.
 */
public final class Gl54Rounds {
    private static final float SIDE = 0.101F, TOP = 0.510F, STEP = 0.112F, MIDDLE = -1.921F;
    /** the case's model in the gun's units: a grenade is 0.22 thick; and the flying part's, as wide as the case's body */
    public static final float CASE_SIZE = 0.22F / 0.6F, SHELL_SIZE = 0.552F * CASE_SIZE;
    // the case's model is this long each way from its middle, and the flying part sits this much of its own units in it
    private static final float CASE_HALF = 0.525F, SEAT = 0.25F;

    private Gl54Rounds() {
    }

    /** where the middle of grenade i, from the top, is in the gun's model */
    public static float x(int i) {
        return i % 2 == 0 ? SIDE : -SIDE;
    }

    public static float y(int i) {
        return TOP - STEP * i;
    }

    /** where its case's model is along the gun, half: half the length of its flying part's model */
    public static float caseZ(float half) {
        return MIDDLE - shellAhead(half) + length(half) / 2 - CASE_HALF * CASE_SIZE;
    }

    /** where its flying part's model is */
    public static float shellZ(float half) {
        return MIDDLE + length(half) / 2 - half * SHELL_SIZE;
    }

    /** a whole grenade's length */
    public static float length(float half) {
        return 2 * CASE_HALF * CASE_SIZE + shellAhead(half);
    }

    // how much of the flying part is out of the case
    private static float shellAhead(float half) {
        return (2 * half - SEAT) * SHELL_SIZE;
    }

    /** how many a reload leaves in the magazine; carried: how many more there are, negative for no end of them */
    public static int filled(int left, int carried) {
        return carried < 0 ? Gl54Hud.CAPACITY : Math.min(Gl54Hud.CAPACITY, left + Math.min(Gl54Hud.CAPACITY, carried));
    }
}
