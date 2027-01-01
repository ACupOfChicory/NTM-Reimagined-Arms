package acup.ntmarms.gl54;

// The little lever on the gun's right side, over the grip: ahead while the rangefinder is on, turned down while it is off. Units
// and axes of the model (x left, y up, z ahead); it turns about its pin, along x.
public final class Gl54Selector {
    /** The lever with its pin, as the model names it. */
    public static final String PART = "Selector";
    public static final float PIN_Y = 1.241F, PIN_Z = -0.417F;
    /** Down from where the model has it, degrees. */
    static final float OFF = 60F;
    // from one end to the other, and a gun not seen for longer has it where it belongs at once
    static final long TURN_NANOS = 90_000_000L, UNSEEN_NANOS = 250_000_000L;

    private float at;
    private long seen;

    /** Where it belongs, degrees about x. */
    public static float turned(boolean on) {
        return on ? 0F : OFF;
    }

    /** The same for the gun in the hand drawn at that time: it goes over, as the switch clicks. */
    public float turned(boolean on, long nanos) {
        long passed = nanos - seen;
        seen = nanos;
        float to = turned(on);
        if (passed < 0 || passed > UNSEEN_NANOS) return at = to;
        float step = OFF * passed / TURN_NANOS;
        return at = at < to ? Math.min(to, at + step) : Math.max(to, at - step);
    }
}
