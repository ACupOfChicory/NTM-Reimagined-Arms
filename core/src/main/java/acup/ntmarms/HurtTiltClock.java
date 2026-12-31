package acup.ntmarms;

/**
 * When the player's view tilts with the hits of NTM's guns, and which way. The game tilts it anew with every hurt, which
 * its cooldown keeps half a second apart; NTM's hits pass that cooldown, so each pellet and each round of a burst would
 * jerk the view back and begin again. Here a gun's hit while a tilt goes leaves that tilt as it is, and a flamer's
 * burning, dealt twice a second, tilts no more often than the game's own burning does. Ticks are the player's own.
 */
public final class HurtTiltClock {
    /** the ticks a tilt takes, and the least between two of a gun's hits: the game's own, for both */
    public static final int TICKS = 10;
    /**
     * the least ticks from a tilt to a burning's: the game's fire on a body hurts it once a second. Two fewer, or a
     * burning's hurt a tick early by the player's clock would leave its tilt to the next one, half a second on
     */
    public static final int BURN = 18;

    private boolean began;
    private int at;
    private float dir;
    private int count;

    /** The game's own tilt is on, of a hit that is no gun's: {@code left} ticks of it still to go. */
    public void other(int tick, int left, float dir) {
        begin(tick - (TICKS - left), dir);
    }

    /** A gun's hit, or a flamer's burning ({@code burn}), at {@code tick} from {@code dir}. */
    public void hit(int tick, float dir, boolean burn) {
        // a tick before the last tilt's: another player's (a new life), whose clock starts again
        if (began && tick >= at && tick - at < (burn ? BURN : TICKS)) return;
        begin(tick, dir);
        count++;
    }

    private void begin(int tick, float dir) {
        began = true;
        at = tick;
        this.dir = dir;
    }

    /** The ticks the tilt still has to go at {@code tick}, as the game's hurtTime; -1: none goes. */
    public int left(int tick) {
        if (!began || tick < at || tick - at > TICKS) return -1;
        return TICKS - (tick - at);
    }

    /** The direction of the hit the tilt is of, as the game's hurtDir. */
    public float dir() {
        return dir;
    }

    /** The stand: the tilts the guns' hits and the burning began. */
    public int count() {
        return count;
    }

    public void clear() {
        began = false;
    }
}
