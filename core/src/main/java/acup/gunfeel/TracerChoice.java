package acup.gunfeel;

/**
 * Which of the server's shots this mod's tracers take, and which NTM's own tracer renderer still draws. The game's
 * answers come from a {@link Staff} (one for all calls, no objects per call); each is asked only where the rule needs
 * it, in the order of the rule ({@code colored} first: a round's first ask draws NTM's tracer once to read its colours).
 */
public final class TracerChoice<B> {
    /** The least speed, blocks a tick, of a round the server sends a shot for (slower: NTM's own projectile). */
    public static final float MIN_SPEED = 5F;

    /** What a shot of a round gets here. */
    public enum Kind {
        /** too slow: no shot of ours, nothing said */
        SLOW,
        /** not a plain tracer (a grenade, a rocket): NTM draws it, its path is not followed here */
        NONE,
        /** a plain tracer: drawn and followed here */
        DRAWN,
        /** a shell NTM draws as a model: its path is followed here for its holes, not drawn */
        UNDRAWN
    }

    /** The game's side: a round's speed, whether NTM draws it as a plain tracer (its colours), whether it is a shell. */
    public interface Staff<B> {
        float velocity(B round);

        boolean colored(B round);

        boolean shell(B round);
    }

    private final Staff<B> staff;

    public TracerChoice(Staff<B> staff) {
        this.staff = staff;
    }

    /** Whether a shot is looked at at all: tracers, holes or bullet effects on. */
    public static boolean anyOn(boolean tracers, boolean holes, boolean fx) {
        return tracers || holes || fx;
    }

    /** What a shot of {@code round} gets (Tracers.handle). */
    public Kind kind(B round) {
        // (< here, >= in traced and replaces: a NaN speed goes on here, as it did)
        if (staff.velocity(round) < MIN_SPEED) return Kind.SLOW;
        if (staff.colored(round)) return Kind.DRAWN;
        return staff.shell(round) ? Kind.UNDRAWN : Kind.NONE;
    }

    /** Whether a shot of {@code round} starts a tracer of ours, drawn or followed for its holes. */
    public boolean traced(B round) {
        return staff.velocity(round) >= MIN_SPEED && (staff.colored(round) || staff.shell(round));
    }

    /** Whether this mod draws {@code round}'s tracer in place of NTM: the server says so, tracers on, a plain tracer. */
    public boolean replaces(boolean serverAnnounces, boolean tracers, B round) {
        return serverAnnounces && tracers && round != null && staff.velocity(round) >= MIN_SPEED && staff.colored(round);
    }
}
