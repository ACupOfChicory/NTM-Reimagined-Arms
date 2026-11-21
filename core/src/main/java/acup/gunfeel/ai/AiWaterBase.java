package acup.gunfeel.ai;

import acup.gunfeel.PosLong;
import acup.gunfeel.host.BlockTable;
import acup.gunfeel.host.Body;
import acup.gunfeel.host.WorldView;
import acup.gunfeel.host.Worlds;

/**
 * An AI mob in water: wading (on the bed, its head out: it walks and fights as on land, slower) or swimming (afloat
 * over water too deep to stand in, or its eyes under). Swimming it does not fire, throw or lie down; its paths keep
 * out of such water where they can ({@link PathSearch}: a swim costs {@link PathSearch#SWIM} a step, and under fire
 * none is begun). Server thread.
 */
public final class AiWaterBase {
    private AiWaterBase() {
    }

    /** how far under its feet a bed it stands on is looked for, blocks: a mob bobs up some way off the bed of a ford */
    public static final double BED = 1.2;
    /** the depths under its feet looked at for a bed, in their order */
    private static final double[] DEPTHS = {0.2, BED};

    /** its suppression (a share) from which it counts as under fire; hurt by a mob this many ticks ago or less, too */
    public static final float FIRE = 0.25F;
    public static final int HURT = 60;

    /** under fire: it begins no swim (pinned down, suppressed a quarter, or hurt by a mob lately) */
    public static boolean underFire(AiBotBase bot, long tick) {
        Body m = bot.body;
        return bot.prone().pinned(tick) || bot.prone().suppressed() >= FIRE
                || m.lastHurtBy() != null && m.age() - m.lastHurtTime() <= HURT;
    }

    /** how far round a swimming mob a cell to get out at is looked for, blocks across; and down (up: a step, one) */
    public static final int SHORE = 10, SHORE_DOWN = 2;

    /**
     * The nearest cell across where a mob swimming here gets out of the water (on the bank, or on the bed of a ford),
     * no more than a step over the surface it swims at and not `not` (one it could not get to): a block position
     * long, or Long.MIN_VALUE if none is within {@link #SHORE}
     */
    public static long ashore(CellSource map, Body mob, long not) {
        int bx = mob.blockX(), by = mob.blockY(), bz = mob.blockZ();
        long best = Long.MIN_VALUE;
        double bestD = Double.MAX_VALUE;
        for (int sx = (bx - SHORE) >> 4; sx <= (bx + SHORE) >> 4; sx++)
            for (int sz = (bz - SHORE) >> 4; sz <= (bz + SHORE) >> 4; sz++)
                for (int sy = (by - SHORE_DOWN) >> 4; sy <= (by + 1) >> 4; sy++) {
                    SectionCells c = map.cells(PosLong.section(sx, sy, sz));
                    if (c == null) continue;
                    for (int i = 0; i < c.count(); i++) {
                        if ((c.flags(i) & SectionCells.SWIM) != 0) continue;
                        int x = (sx << 4) + c.x(i), y = (sy << 4) + c.y(i), z = (sz << 4) + c.z(i);
                        if (y > by + 1 || y < by - SHORE_DOWN) continue;
                        double dx = x + 0.5 - mob.x(), dz = z + 0.5 - mob.z(), d = dx * dx + dz * dz;
                        if (d > SHORE * SHORE || d >= bestD) continue;
                        long cell = PosLong.block(x, y, z);
                        if (cell == not) continue;
                        bestD = d;
                        best = cell;
                    }
                }
        return best;
    }

    /** afloat: in water, its eyes under, or no bed within {@link #BED} under its feet */
    public static boolean swims(Body mob) {
        return swims(mob, WORLDS);
    }

    private static final Worlds.Port WORLDS = Worlds::of;

    /** as above, the level's WorldView from these (the tests'), asked only once it is in water with its eyes out */
    static boolean swims(Body mob, Worlds.Port worlds) {
        if (!mob.inWater()) return false;
        if (mob.eyeInWater()) return true;
        WorldView level = worlds.world(mob.level());
        for (double d : DEPTHS) {
            int x = mob.blockX(), y = (int) Math.floor(mob.y() - d), z = mob.blockZ();
            int s = level.state(x, y, z);
            if (level.fluidKind(s) != BlockTable.WATER_FLUID || !level.collisionEmpty(s, x, y, z)) return false;
        }
        return true;
    }
}
