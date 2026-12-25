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

    /** the share of NTM's time a bus of the shot's animation takes; the kick's own is left alone, as the shot is as strong */
    public static float bus(String bus, float pace) {
        return "RECOIL".equals(bus) ? 1F : pace;
    }

    /**
     * the lengths of a bus's keys, one after another, at this pace. Each key ends at its own time in NTM's animation times
     * the pace: rounded one by one, a bus of many short keys would run ahead of the others
     */
    public static int[] lengths(int[] ntm, float pace) {
        int[] out = new int[ntm.length];
        long end = 0;
        int before = 0;
        for (int i = 0; i < ntm.length; i++) {
            end += ntm[i];
            int now = Math.round(end * pace);
            out[i] = now - before;
            before = now;
        }
        return out;
    }

    /**
     * the first of NTM's ticks after a shot that falls on tick {@code tick} or later: NTM's ticks from first(tick) up to
     * first(tick + 1) are played at once, so that each of its sounds comes, and only once
     */
    public static int first(int tick, float pace) {
        return tick <= 0 ? 0 : (int) Math.ceil((tick - 0.5F) / pace);
    }
}
