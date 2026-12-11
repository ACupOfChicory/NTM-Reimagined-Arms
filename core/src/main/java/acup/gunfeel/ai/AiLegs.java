package acup.gunfeel.ai;

import acup.gunfeel.GameMath;

/**
 * An AI mob's legs as a player's, the plain part (26.2's AiMoveControl gives the mob's numbers and sets what comes
 * out): walking, it keeps facing where it aims and steps along its path sideways or back, as a player walks with the
 * keys while looking anywhere. Running it faces its path, as the game has it; so does a mob with nothing to face this
 * tick. Also: when jumping where it stands makes it stuck, its input in water, and what it does on a ladder.
 */
public final class AiLegs {
    /** this many jumps with no way made: it is stuck (a step it cannot get up) */
    public static final int STUCK_JUMPS = 3;
    /** no way made: the jumps start within this of the first, blocks */
    public static final double STUCK_ROOM = 0.5;
    /** and each within this many ticks of the one before */
    public static final int STUCK_WITHIN = 40;
    /** stuck: it faces its path for this many ticks, as the game walks a mob (ahead, up the step), ticks */
    public static final int TURN = 30;
    /** off a ladder's way up or down this far at least the next point is, blocks: it climbs, not walks */
    public static final double LADDER_DY = 0.5;
    /** the same, the next point straight over or under it on the ladder, blocks */
    public static final double LADDER_NEAR = 0.05;
    /** jumps steered to the wanted place (off only for the step stage's "before") */
    public static boolean steerJumps = true;

    private float faceYaw;
    private boolean facing;
    /** jumps started from about the same place (within STUCK_ROOM), where the first was, and till when it faces its path */
    private int jumpsHere;
    private double jumpX, jumpZ;
    private int lastJump = Integer.MIN_VALUE / 2;
    private int turnUntil = Integer.MIN_VALUE;
    private boolean stuck;
    /** steer's input: forward and sideways (the game's zza and xxa) */
    public float zza, xxa;

    /** face this way this tick, walking or not (from the mob's goal, before the control ticks) */
    public void face(float yaw) {
        faceYaw = yaw;
        facing = true;
    }

    /** the way asked this tick */
    public float faceYaw() {
        return faceYaw;
    }

    /** whether a way was asked this tick, and clears it (the legs read it once a tick) */
    public boolean takeFacing() {
        boolean f = facing;
        facing = false;
        return f;
    }

    /** stuck jumping a while ago: it faces its path now (the gunner does not turn its body to the aim); age: mob's tickCount */
    public boolean turned(int age) {
        return age < turnUntil;
    }

    /** stuck since asked last (the mover looks for another way), and clears it */
    public boolean stuck() {
        boolean s = stuck;
        stuck = false;
        return s;
    }

    /** a jump started this tick at x, z: the third from about the same place, it is stuck */
    public void jumped(int age, double x, double z) {
        double dx = x - jumpX, dz = z - jumpZ;
        boolean again = age - lastJump <= STUCK_WITHIN;
        lastJump = age;
        if (jumpsHere > 0 && again && dx * dx + dz * dz <= STUCK_ROOM * STUCK_ROOM) jumpsHere++;
        else {
            jumpsHere = 1;
            jumpX = x;
            jumpZ = z;
        }
        if (jumpsHere >= STUCK_JUMPS) {
            jumpsHere = 0;
            stuck = true;
            turnUntil = age + TURN;
        }
    }

    /**
     * The step from x, z towards wx, wz, as forward and sideways from where it faces (the game's input vector:
     * x = sideways cos - forward sin, z = forward cos + sideways sin), into zza and xxa; false (nothing set) when it is
     * there already
     */
    public boolean steer(double x, double z, double wx, double wz, float yaw, float speed) {
        double dx = wx - x, dz = wz - z, len = Math.sqrt(dx * dx + dz * dz);
        if (len < 1e-4) return false;
        double r = yaw * GameMath.DEG_TO_RAD, sin = Math.sin(r), cos = Math.cos(r), ux = dx / len, uz = dz / len;
        zza = (float) ((uz * cos - ux * sin) * speed);
        xxa = (float) ((ux * cos + uz * sin) * speed);
        return true;
    }

    /**
     * In water the game pushes a mob on by 0.02 of its input a tick, and a mob's input is its speed (0.3 or so), a
     * player's a whole key: a mob walking into a river made a quarter of a block a second and stood in the ford for
     * half a minute. In water its input is a player's, of the length of its pace (the speed modifier: a creep 0.7, a
     * walk 1, a run no more): the factor for its input, or NaN for none to change (no input).
     */
    public static double waterScale(float xxa, float zza, double speedModifier) {
        double len = Math.sqrt(xxa * xxa + zza * zza);
        if (len < 1e-4) return Double.NaN;
        return Math.min(1.0, speedModifier) / len;
    }

    /** on a ladder, the next point (nx, ny, nz) straight over or under it: whether it is up at that rung with the point after higher */
    public static boolean upAtRung(double y, int ny, boolean hasAfter, int afterY) {
        return y >= ny - LADDER_NEAR && y < ny + 0.5 && hasAfter && afterY > ny;
    }

    /** the same down: at the rung it slid to, the point after under it */
    public static boolean downAtRung(double y, int ny, boolean hasAfter, int afterY) {
        return Math.abs(y - ny) < 0.5 && hasAfter && afterY < ny;
    }

    /** on a ladder: walk as on the ground (the game's own) */
    public static final int LADDER_WALK = 0;
    /** on a ladder: a jump only, climbing on to the step a little over its feet */
    public static final int LADDER_JUMP = 1;
    /** on a ladder: no step on, kept to the middle of the shaft; up (dy over 0) a climb as a jump */
    public static final int LADDER_HOLD = 2;

    /**
     * What it does on a ladder, dy off the next point (column: straight over or under it), on the ground or not, the
     * step the game lets it walk up
     */
    public static int ladder(double dy, boolean column, boolean onGround, double maxUpStep) {
        // the next point beside the ladder's top a little over its feet: it climbs on till its feet are up to it (off
        // the ground a step up is no step: it walked against the shaft's rim, slid back and climbed again, over and over)
        boolean off = dy > 0 && !column && !onGround;
        if (Math.abs(dy) < (column || off ? LADDER_NEAR : LADDER_DY)) return LADDER_WALK;
        // the same a little under it (the step up beside a shaft's floor, a ladder's top): on to it climbing as it goes
        // (held still under it, it slid back under it each tick it walked: it bobbed in the column for good)
        if (off && dy < LADDER_DY) return LADDER_JUMP;
        // on its feet on a ladder's foot, the way on off it and down (a step down beside it), or up a slab's height
        // beside it (the game steps it up): it walks
        if (!column && onGround && (dy < 0 || dy <= maxUpStep)) return LADDER_WALK;
        return LADDER_HOLD;
    }

    /** held in a shaft: its step across towards the middle of its cell (off the middle by d), blocks a tick */
    public static double toMiddle(double d) {
        return Math.clamp(d * 0.3, -0.05, 0.05);
    }
}
