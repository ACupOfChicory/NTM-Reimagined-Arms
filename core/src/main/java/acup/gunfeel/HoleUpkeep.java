package acup.gunfeel;

/**
 * The holes' upkeep each frame before they are drawn: gone by age; the limits (holeMax, holeMaxMachines) applied when
 * they change, not when the next hole is made; gone with their block four times a second, with what a renderer drew
 * them on about three times a second; those on moving parts put where their part is this frame. Whether a block
 * changed, whether a renderer still draws there and where a part is are the game's (Staff). L the level.
 */
public final class HoleUpkeep<L> {
    /** how often every hole's block is looked at, and whether what it was made on is still drawn there */
    public static final long BLOCKS_NS = 250_000_000L, DRAWN_NS = 300_000_000L;

    public interface Staff<L> {
        /** the level shown (null: none) */
        L level();
        /**
         * the block the hole was made on was broken, replaced or changed its shape (a door opened); not a change that
         * leaves the block where it was (a door powered, a block waterlogged), not a hole on a moving part
         */
        boolean blockChanged(L level, Object host);
        /** a hole on what a renderer draws (a door's leaf), no longer drawn there (the door opened) */
        boolean undrawn(L level, Object host);
        /**
         * a hole on a moving part put where its part is this frame (its batch built again when it moved): 1, else 0
         * when the part is gone (the hole goes with it); -1 not on a moving part
         */
        int follow(L level, HoleDecal hole, long now);
    }

    private final Staff<L> w;
    private long blocksChecked, drawnChecked;
    private int trimmedMax = -1, trimmedMachines = -1;
    // holes on moving parts are rare: while there are none, the pass over every hole is skipped
    private boolean following, followed;

    public HoleUpkeep(Staff<L> staff) {
        this.w = staff;
    }

    /** a hole on a moving part was made */
    public void following() {
        following = true;
    }

    /** this frame's upkeep at `now` (nanos): false when there are no holes to draw */
    public boolean frame(long now) {
        if (!HoleDecals.any()) return false;
        long life = HoleDecals.life();
        HoleDecals.expire(now, life);
        if (Config.holeMax != trimmedMax || Config.holeMaxMachines != trimmedMachines) trim();
        L level = w.level();
        long pc = Perf.start();
        boolean checkBlocks = level != null && now - blocksChecked > BLOCKS_NS;
        if (checkBlocks) blocksChecked = now;
        if (checkBlocks) HoleDecals.HOLES.removeIf(d -> w.blockChanged(level, d.host));
        if (level != null && now - drawnChecked > DRAWN_NS) {
            drawnChecked = now;
            HoleDecals.HOLES.removeIf(d -> w.undrawn(level, d.host));
        }
        Perf.add(Perf.CHECKS, pc);
        long pf = Perf.start();
        if (level != null) follow(level, now);
        Perf.add(Perf.FOLLOW, pf);
        return true;
    }

    /** at most holeMax hits' holes on blocks and holeMaxMachines hits' on what a renderer draws (HoleLimits) */
    public void trim() {
        trimmedMax = Config.holeMax;
        trimmedMachines = Config.holeMaxMachines;
        HoleLimits.trim(HoleDecals.HOLES, d -> d.machine, d -> d.born, false, Config.holeMax);
        HoleLimits.trim(HoleDecals.HOLES, d -> d.machine, d -> d.born, true, Config.holeMaxMachines);
    }

    private void follow(L level, long now) {
        if (!following) return;
        followed = false;
        HoleDecals.HOLES.removeIf(d -> {
            int r = w.follow(level, d, now);
            if (r < 0) return false;
            if (r == 0) return true;
            followed = true;
            return false;
        });
        following = followed;
    }
}
