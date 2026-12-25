package acup.gunfeel;

/**
 * A gun the balance lets fire sooner than NTM does: what follows its shot (the bolt, its sounds, the case, the hands on
 * it) has NTM's length, and the next shot would cut it off. It goes as much faster as the pause got shorter; a gun left
 * alone or slowed down keeps NTM's pace.
 */
public final class ShotPace {
    private ShotPace() {
    }

    /** the share of NTM's time that what follows a shot takes; pauses in ticks */
    public static float of(int ntm, int now) {
        return ntm > 0 && now > 0 && now < ntm ? (float) now / ntm : 1F;
    }

    /**
     * the first of NTM's ticks after a shot that falls on tick {@code tick} or later: NTM's ticks from first(tick) up to
     * first(tick + 1) are played at once, so that each of its sounds comes, and only once
     */
    public static int first(int tick, float pace) {
        return tick <= 0 ? 0 : (int) Math.ceil((tick - 0.5F) / pace);
    }
}
