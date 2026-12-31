package acup.ntmarms;

/**
 * The lever action shotgun's shell on its way into the gun. NTM's is there all at once, before the gun; a hand brings it from
 * aside, and by {@link #OVER} it is where NTM has it.
 */
public final class ShellWay {
    /** how far aside of where NTM has it a shell appears, in the model's units */
    public static final double ASIDE_X = -1.2, ASIDE_Y = -1.3, ASIDE_Z = -0.5;
    /** by where on NTM's way (its SHELL bus, along the barrel) it appears, and by where it is no more aside */
    private static final double FROM = -3, OVER = -2.1;

    private ShellWay() {
    }

    /** how much of ASIDE is left at this place on NTM's way: 1 as the shell appears, 0 when it is NTM's */
    public static double left(double along) {
        if (!(along < OVER)) return 0;
        double left = Math.min(1, (OVER - along) / (OVER - FROM));
        return left * (left * (3 - 2 * left));
    }
}
