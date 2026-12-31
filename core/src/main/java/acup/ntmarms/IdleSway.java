package acup.ntmarms;

/**
 * The gun while the player stands (or hangs in the air): a slow breathing sway, and once a cycle a short jolt, as if
 * the hands took a better hold. Modelled on the standing motion of TaCZ's guns (third-party/tacz.txt): its period, turns
 * and shifts were measured and are put here as a few swings and jolts of our own; no animation file of TaCZ is used.
 *
 * <p>It is the rest the walk and the run come out of and go back to: its share is what they leave (WalkSprintBase.Walker),
 * and it starts over after each. The motion is about its own mean, so the gun stands on average where it is held. The
 * turn is a rotation vector in view space and the shift is in the gun's length, as WalkSprintBase's moves.
 */
public final class IdleSway {
    /** One cycle, seconds. */
    public static final float PERIOD = 7.267F;
    /** Seconds to come in: the gun just taken or the player just stopped. */
    public static final float IN = 0.4F;
    /** Aimed, this share of it is left, as of the measured walk while aimed. */
    public static final float AIMED = 0.07F;

    // a swing: how many a cycle, its amplitude, where in the cycle it first peaks (0..1)
    private record Swing(int times, float amount, float peak) {
        float at(float u) {
            return amount * (float) Math.cos(2.0 * Math.PI * times * (u - peak));
        }
    }

    // a jolt: its peak, when it peaks and how long it takes (seconds; at `width` off the peak 1/e of it is left)
    private record Jolt(float amount, float when, float width) {
        float at(float t) {
            float d = (t - when) / width;
            return amount * (float) Math.exp(-d * d);
        }
    }

    // degrees
    private static final Swing[] PITCH = {new Swing(2, 0.058F, 0.195F), new Swing(1, 0.036F, 0.936F)};
    private static final Swing[] ROLL = {new Swing(2, 0.257F, 0.365F), new Swing(3, 0.133F, 0.236F),
            new Swing(5, 0.110F, 0.147F), new Swing(10, 0.072F, 0.048F), new Swing(1, 0.069F, 0.254F)};
    private static final Jolt[] PITCH_JOLT = {new Jolt(-0.26F, 3.423F, 0.259F), new Jolt(-1.212F, 3.563F, 0.104F),
            new Jolt(1.068F, 3.67F, 0.186F)};
    private static final Jolt[] YAW_JOLT = {new Jolt(-0.613F, 3.448F, 0.111F), new Jolt(1.217F, 3.531F, 0.141F)};
    private static final Jolt[] ROLL_JOLT = {new Jolt(1.537F, 3.561F, 0.1F), new Jolt(-0.408F, 3.837F, 0.331F)};
    // sixteenths of a block
    private static final Swing[] RIGHT = {new Swing(2, 0.0162F, 0.348F), new Swing(3, 0.0112F, 0.231F),
            new Swing(5, 0.0099F, 0.101F), new Swing(7, 0.0097F, 0.091F)};
    private static final Swing[] UP = {new Swing(2, 0.018F, 0.005F), new Swing(7, 0.0129F, 0.044F),
            new Swing(10, 0.0092F, 0.02F), new Swing(4, 0.0079F, 0.246F)};
    // the gun sinks around the jolt, by so much on average over the cycle
    private static final Jolt[] UP_JOLT = {new Jolt(-0.088F, 3.04F, 0.197F), new Jolt(-0.1566F, 3.732F, 0.318F)};
    private static final float SUNK = 0.0164F;

    // a sixteenth of a block in the measured gun's length (0.73 blocks a pistol, 2.43 a long gun), and that gun's middle
    // from the point the motion turns around, in its length: up and to the front
    private static final float UNIT_PISTOL = 0.0859F, UNIT_LONG = 0.0257F;
    private static final float ABOVE_PISTOL = 0.069F, ABOVE_LONG = 0.035F, AHEAD = 0.18F;

    // seconds into the cycle, how far it has come in, and the share of it left by the walk and the run
    private float time, in, share;

    /**
     * The next frame, dt seconds after the last: on = the gun is measured and the sway is not off, walk and sprint =
     * the weights of the walk and the run (0..1). Taken over by one of them, it starts its cycle over.
     */
    public void step(float dt, boolean on, float walk, float sprint) {
        if (!on || walk >= 1F || sprint >= 1F) {
            time = in = share = 0F;
            return;
        }
        time = (time + dt) % PERIOD;
        in = Math.min(1F, in + dt / IN);
        share = WalkSprintBase.ease(in) * (1F - WalkSprintBase.ease(walk)) * (1F - WalkSprintBase.ease(sprint));
    }

    /** How much of it there is this frame, 0..1. */
    public float share() {
        return share;
    }

    /** Seconds into the cycle. */
    public float time() {
        return time;
    }

    /** This frame's pose, times `by`: the setting and what else takes the gun (a wall). */
    public WalkSprintBase.Pose pose(boolean pistol, float aiming, float by) {
        return at(time, pistol, share * by * GameMath.lerp(Math.clamp(aiming, 0F, 1F), 1F, AIMED));
    }

    /** The pose t seconds into the cycle, by the weight w. */
    public static WalkSprintBase.Pose at(float t, boolean pistol, float w) {
        float u = t / PERIOD;
        float rx = w * (sum(PITCH, u) + sum(PITCH_JOLT, t)), ry = w * sum(YAW_JOLT, t);
        float rz = w * (sum(ROLL, u) + sum(ROLL_JOLT, t));
        float unit = w * (pistol ? UNIT_PISTOL : UNIT_LONG), above = pistol ? ABOVE_PISTOL : ABOVE_LONG;
        // we turn the gun around its middle, the measured one turns around a point behind and below it
        float x = unit * sum(RIGHT, u) - rad(ry) * AHEAD - rad(rz) * above;
        float y = unit * (sum(UP, u) + sum(UP_JOLT, t) + SUNK) + rad(rx) * AHEAD;
        return WalkSprintBase.fromVector(rx, ry, rz, x, y, rad(rx) * above);
    }

    private static float rad(float degrees) {
        return (float) Math.toRadians(degrees);
    }

    private static float sum(Swing[] swings, float u) {
        float v = 0F;
        for (Swing s : swings) v += s.at(u);
        return v;
    }

    private static float sum(Jolt[] jolts, float t) {
        float v = 0F;
        for (Jolt j : jolts) v += j.at(t);
        return v;
    }
}
