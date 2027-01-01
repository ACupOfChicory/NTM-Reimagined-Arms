package acup.ntmarms.gl54;

// The GL-54 grenade's numbers on the way and at the end (design.md, 2026-11-06 and -07), without the game: the blast's
// fall-off, arming, the range fuse and the laser rangefinder's measure. The 26.2 Gl54Grenade, Gl54Fuse and Gl54Range keep
// the world (the entity, the stack, the clip) and ask these.
public final class Gl54Flight {
    // the blast's reach in blocks; NTM's ExplosionVNT size is half of it (the entity processor doubles it)
    public static final float RADIUS = 3F;
    // the bullet's damage; a direct armed hit does about 31
    public static final float BASE_DAMAGE = 45F;
    // the mod's share of it that the blast does by area (ExplosiveDamage.BLAST)
    public static final float AREA_SHARE = 0.4F;
    // flight before the fuze is armed, blocks
    public static final double ARM_DISTANCE = 3.0;
    public static final float DUD_DAMAGE = 4F;
    // the high-explosive grenade's own blow on the creature it strikes, besides its blast: a quarter more (the table's hit)
    public static final float STRIKE_DAMAGE = 7.75F;

    // the rangefinder: how far the ray reaches, blocks; the measure is off by up to NOISE either way (uniform)
    public static final double REACH = 200.0;
    public static final double NOISE = 0.5;
    // the burst's shift from the range, blocks: the most either way, and where it starts: past cover (a block hit), at a creature;
    // the fragment kinds have their own (FragSpec)
    public static final int OFFSET_MAX = 3, OFFSET_BLOCK = 1, OFFSET_ENTITY = 0;
    // nearer to where it was fired than this, blocks, a grenade that goes off by itself throws all its fragments ahead: its
    // shooter would be in their reach
    public static final double NEAR_DISTANCE = 6.0;
    // then it goes off so much before it is beside its enemy, blocks, and as far again as it goes by them: the whole of them is
    // in the cone. AHEAD_LEAST is the least of it: with less way left it does not go off
    public static final double AHEAD = 0.8, AHEAD_LEAST = 0.3;

    private Gl54Flight() {
    }

    // NTM's blast: the straight fall-off from the middle to the edge (EntityProcessorCrossSmooth.calculateDamage) of the bullet's
    // damage: what the glass takes
    public static float damageAt(double distance) {
        return distance >= RADIUS ? 0F : (float) (BASE_DAMAGE * (1.0 - distance / RADIUS));
    }

    // the damage by area to a creature at this distance from the blast: 18 in the middle, 12 at a block, 6 at two
    public static float areaDamageAt(double distance) {
        return damageAt(distance) * AREA_SHARE;
    }

    public static boolean armed(double flown) {
        return flown >= ARM_DISTANCE;
    }

    // from a point to the nearest point of the block at (x, y, z)
    public static double distanceToBlock(double px, double py, double pz, int x, int y, int z) {
        double dx = Math.max(Math.max(x - px, 0), px - (x + 1));
        double dy = Math.max(Math.max(y - py, 0), py - (y + 1));
        double dz = Math.max(Math.max(z - pz, 0), pz - (z + 1));
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    // the horizontal distance at which a grenade for this stored range bursts: the range and the shooter's shift (the offset);
    // NaN for none. Not before the arming distance.
    public static double fuse(float range, int offset) {
        return Float.isNaN(range) ? Double.NaN : Math.max(range + offset, ARM_DISTANCE);
    }

    // the burst for a point in the world: the horizontal distance from where the grenade begins (sx, sz) to the point (tx, tz),
    // and the shift
    public static double fuse(double tx, double tz, double sx, double sz, int offset) {
        return Math.max(Math.hypot(tx - sx, tz - sz) + offset, ARM_DISTANCE);
    }

    // where in a step that went from horizontal distance d0 to d1 the fuse f is crossed (0..1); NaN if it is not
    public static double crossing(double d0, double d1, double f) {
        if (Double.isNaN(f) || d0 >= f || d1 < f) return Double.NaN;
        return d1 == d0 ? 1.0 : (f - d0) / (d1 - d0);
    }

    public static int clamp(int offset) {
        return Math.max(-OFFSET_MAX, Math.min(OFFSET_MAX, offset));
    }

    // where the shift starts for what the ray hit
    public static int defaultOffset(boolean entity) {
        return entity ? OFFSET_ENTITY : OFFSET_BLOCK;
    }

    // the same for the grenade loaded, null for none
    public static int defaultOffset(boolean entity, @org.jspecify.annotations.Nullable GrenadeKind kind) {
        var spec = acup.ntmarms.gl54.frag.FragSpec.of(kind);
        return spec == null ? defaultOffset(entity) : entity ? spec.shiftEntity() : spec.shiftBlock();
    }

    /**
     * Where on the way from (x0, y0, z0) to (x1, y1, z1) the grenade goes by the box (min x, y, z, max x, y, z) nearest to
     * it, 0..1; NaN when that is farther than {@code within}, or when it is still coming nearer at the end of the way.
     */
    public static double passes(double x0, double y0, double z0, double x1, double y1, double z1, double[] box, double within) {
        // the distance to a box falls and then rises along a line: thirds find its bottom, the first of them if it is flat
        double lo = 0, hi = 1;
        for (int i = 0; i < 40; i++) {
            double a = lo + (hi - lo) / 3, b = hi - (hi - lo) / 3;
            if (off(x0 + (x1 - x0) * a, y0 + (y1 - y0) * a, z0 + (z1 - z0) * a, box) <= off(x0 + (x1 - x0) * b, y0 + (y1 - y0) * b, z0 + (z1 - z0) * b, box)) hi = b;
            else lo = a;
        }
        double t = hi < 1e-5 ? 0 : hi;
        if (t > 1 - 1e-5) return Double.NaN;
        return off(x0 + (x1 - x0) * t, y0 + (y1 - y0) * t, z0 + (z1 - z0) * t, box) <= within ? t : Double.NaN;
    }

    /** The distance from a point to a box. */
    static double off(double x, double y, double z, double[] box) {
        double dx = Math.max(Math.max(box[0] - x, 0), x - box[3]), dy = Math.max(Math.max(box[1] - y, 0), y - box[4]),
                dz = Math.max(Math.max(box[2] - z, 0), z - box[5]);
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    // the measure with its noise: the true distance and up to NOISE more or less, never under 0
    public static double noisy(double distance, double unit) {
        return Math.max(0.0, distance + (unit * 2.0 - 1.0) * NOISE);
    }

    public static double horizontal(double fx, double fz, double tx, double tz) {
        return Math.hypot(tx - fx, tz - fz);
    }
}
