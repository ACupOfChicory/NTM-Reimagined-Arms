package acup.gunfeel.nuke;

// The small nuclear cloud's numbers (MiniNukeCloud in 26.2: NTM's cloud, its packet, the waste, the volley's memory):
// its scale by the blast, the shock ring, the waste's reach, the heat its puffs are coloured by
public class MiniNukeCloudBase {
    MiniNukeCloudBase() {
    }

    // torex types of the mod's own, the colours of NTM's types 0 (a bomb) and 1 (the balefire bomb)
    public static final byte MINI = 64, MINI_BALE = 65;
    // NTM's EntityNukeTorex.statFac: scale = yield * 0.01
    static final float SCALE_PER_BLOCK = 0.01F;
    // a muke without a known blast nearby: the Fat Mine's and the standard Fat Man shell's radius
    static final float DEFAULT_SIZE = 10F;
    // the Fat Man's Tiny Tot volley (eight small blasts at once): one cloud the size of a standard shell's
    static final float TINY_VOLLEY_SIZE = 10F;
    // a tiny blast this close in blocks and ticks to the volley's first cloud joins it
    static final double MERGE_RANGE = 16;
    static final long MERGE_TICKS = 2;
    // a blast's radius (ExplosionVNT, NTM's MK5, ExplosionNukeSmall's params) counts for a muke this close, same tick
    static final double HINT_RANGE = 2;

    public static float scale(float size) {
        return Math.max(0.01F, Math.min(5F, size * SCALE_PER_BLOCK));
    }

    // the ticks a small cloud's shock ring grows (1.5 blocks a tick as a bomb's, NTM's bombs: 150 at any size): to
    // three times the blast's radius, where its waste ends (wasteRadius)
    public static int shockTicks(double scale) {
        return (int) Math.max(8, Math.min(150, Math.round(scale / SCALE_PER_BLOCK * WASTE_TIMES / 1.5)));
    }

    // a shock ring puff's width and height at least, blocks: NTM's are the scale times 5 and 2, half a block at a Fat
    // Mine's: specks of smoke on the ground, no ring to see (a bomb's are 5 blocks and more)
    static final float SHOCK_WIDE = 2.5F, SHOCK_HIGH = 1F;

    public static float shockWidth(float ntm) {
        return Math.max(SHOCK_WIDE, ntm);
    }

    public static float shockHeight(float ntm) {
        return Math.max(SHOCK_HIGH, ntm);
    }

    // NTM's shock ring is laid down a tick at a time at 1.5 blocks a tick more, its puffs going out at the scale times
    // 0.25 a tick (still at a small one's) and living up to 400 ticks: under scale 1 the ring left behind fills its
    // disc, smoke all over the ground and no ring to see. A small cloud's puffs ride the ring out at its own pace and
    // live SHOCK_LIFE ticks: a band at its edge, the ground behind it clear
    static final double SHOCK_PACE = 1.5;
    static final int SHOCK_LIFE = 10;

    // the motion NTM's shock puff is given (its own speed: the scale times 0.25) for it to go out SHOCK_PACE a tick
    public static double shockMotion(double scale) {
        return SHOCK_PACE / Math.max(1e-3, scale * 0.25);
    }

    public static int shockLife() {
        return SHOCK_LIFE;
    }

    // NTM's cloud is fed from three blocks under its blast at first, then from three under the ground there, half a
    // block a tick on the way (EntityNukeTorex.simulateTick: max(surface - 3, 1)). Where that is over the blast (a
    // world whose ground is under height 1, a flat one's at -60; a roof or leaves over it) the point goes up past a
    // small cloud's core within ten ticks, and the puffs come down into it from above: a mushroom upside down
    static final int FED_UNDER = 3;

    // the height a small cloud is fed from: the ground's as NTM has it (ground: surface - 3), never over the blast
    public static int fedFrom(int ground, double blastY) {
        return Math.min(ground, (int) Math.floor(blastY) - FED_UNDER);
    }

    // the ground laid waste round a small blast out to this many times its radius (within it the crater is bare), and
    // the passes made (the stand)
    static final float WASTE_TIMES = 3F, WASTE_WHOLE = 2F;

    public static float wasteRadius(float blast) {
        return blast * WASTE_TIMES;
    }

    // NTM's bomb at scale 1: its heat at the start (EntityNukeTorex.simulateTick: (int) (50 * s * s))
    static final double BOMB_HEAT = 50;

    // a small cloud's heat at an age, the one its puffs' colour is drawn from (EntityNukeTorex.Cloudlet.updateColor:
    // the colour falls off with the distance squared over the heat). NTM cuts the heat to a whole number, 50 * s * s:
    // under scale 0.142 (a blast of radius 14) none at all, and the cloud is grey from its first tick. Here a bomb's
    // at scale 1, cooling the same way, by the scale squared as the puffs' distances go by the scale: the colours of
    // a bomb's cloud the size of this one
    public static double heat(double scale, int age, int maxAge) {
        double cooled = BOMB_HEAT - Math.pow(BOMB_HEAT * age / Math.max(1, maxAge), 0.6);
        return Math.max(1e-3, scale * scale * cooled);
    }

    // the shock ring's puffs a tick at most (NTM's bombs: 100), 60 at least: fewer and a ring is a spot
    static final int SHOCK_PUFFS = 60;

    public static int shockPuffs(double scale) {
        return (int) Math.max(SHOCK_PUFFS, Math.min(100, Math.round(100 * scale / 0.25)));
    }

    // the smoke the ring leaves lying over the ground behind it (MixinMiniNukeTorex): NTM's own shock puffs, as many a
    // tick as before the ring (a bomb's 100 at scale 0.25, fewer for a smaller cloud)
    public static int smokePuffs(double scale) {
        return (int) Math.max(8, Math.min(100, Math.round(100 * scale / 0.25)));
    }

    // ---- the blasts remembered (server thread only): the hint of a blast's radius, a Tiny Tot volley's cloud and its
    // waste

    // the level held weakly: a world left to the menu is not kept by its last blast
    public record Mark(java.lang.ref.WeakReference<Object> ref, double x, double y, double z, float size, long time) {
        Mark(Object level, double x, double y, double z, float size, long time) {
            this(new java.lang.ref.WeakReference<>(level), x, y, z, size, time);
        }

        boolean in(Object level) {
            return ref.get() == level;
        }
    }

    private static Mark hint, lastTiny, lastWaste;

    static void mark(Object level, double x, double y, double z, float size, long time) {
        if (size > 0F) hint = new Mark(level, x, y, z, size, time);
    }

    static float sizeAt(Object level, double x, double y, double z, long time) {
        Mark h = hint;
        if (h == null || !h.in(level) || h.time != time) return DEFAULT_SIZE;
        double dx = h.x - x, dy = h.y - y, dz = h.z - z;
        return dx * dx + dy * dy + dz * dz <= HINT_RANGE * HINT_RANGE ? h.size : DEFAULT_SIZE;
    }

    // a tiny blast of a volley whose cloud is already there: true, and nothing to spawn
    static boolean joinsVolley(Object level, double x, double y, double z, long time) {
        Mark t = lastTiny;
        if (t != null && t.in(level) && time - t.time <= MERGE_TICKS && time >= t.time) {
            double dx = t.x - x, dz = t.z - z;
            if (dx * dx + dz * dz <= MERGE_RANGE * MERGE_RANGE) return true;
        }
        lastTiny = new Mark(level, x, y, z, TINY_VOLLEY_SIZE, time);
        return false;
    }

    // a tiny blast of a volley whose ground is laid waste already: true, and nothing to lay
    static boolean wasteJoins(Object level, double x, double y, double z, long time) {
        Mark t = lastWaste;
        if (t != null && t.in(level) && time - t.time <= MERGE_TICKS && time >= t.time) {
            double dx = t.x - x, dz = t.z - z;
            if (dx * dx + dz * dz <= MERGE_RANGE * MERGE_RANGE) return true;
        }
        lastWaste = new Mark(level, x, y, z, TINY_VOLLEY_SIZE, time);
        return false;
    }

    // NTM's muke at x, y, z now: the size of the cloud it stands for (the blast's that sent it, a tiny volley's for a
    // tiny one), or NaN for a tiny blast of a volley whose cloud is already there (nothing to spawn)
    static float mukeCloud(Object level, double x, double y, double z, boolean tiny, long time) {
        if (tiny) return joinsVolley(level, x, y, z, time) ? Float.NaN : TINY_VOLLEY_SIZE;
        return sizeAt(level, x, y, z, time);
    }

    // a mob's blast with the mob griefing off is going off
    private static boolean spares;

    // a mob's blast ({@code blast}: NTM's own, with the muke it sends): with the mob griefing off ({@code griefs} false)
    // its ground is not laid waste, as NTM's blast changes no block then. Its cloud is as ever, and so is every blast
    // that is not in this one
    public static void mobBlast(boolean griefs, Runnable blast) {
        boolean was = spares;
        spares = !griefs;
        try {
            blast.run();
        } finally {
            spares = was;
        }
    }

    // NTM's muke at x, y, z now: the size of the blast whose ground is laid waste, or NaN for a tiny blast of a volley
    // whose ground is laid waste already and for a mob's with the griefing off (nothing to lay)
    static float mukeWaste(Object level, double x, double y, double z, boolean tiny, long time) {
        if (spares) return Float.NaN;
        if (tiny && wasteJoins(level, x, y, z, time)) return Float.NaN;
        return tiny ? TINY_VOLLEY_SIZE : sizeAt(level, x, y, z, time);
    }

    // the hint as it is, to be put back after a pass of NTM's that would leave its own (MiniNukeCloud.lay)
    static Mark hint() {
        return hint;
    }

    static void hint(Mark kept) {
        hint = kept;
    }

    // ---- the colours of NTM's types 0 and 1 (EntityNukeTorex.Cloudlet.updateColor) under the mod's two types, at a
    // puff's col

    public static double red(boolean bale, double col) {
        return bale ? 0.1 + 0.9 * col : 0.1 + 2.4 * col;
    }

    public static double green(boolean bale, double col) {
        return bale ? 0.1 + 1.9 * col : 0.075 + 1.225 * col;
    }

    public static double blue(boolean bale, double col) {
        return bale ? 0.1 + 0.4 * col : 0.05 + 0.35 * col;
    }
}
