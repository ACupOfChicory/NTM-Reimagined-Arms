package acup.gunfeel.gl54;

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

    // the rangefinder: how far the ray reaches, blocks; the measure is off by up to NOISE either way (uniform)
    public static final double REACH = 200.0;
    public static final double NOISE = 0.5;
    // the burst's shift from the range, blocks: the most either way, and where it starts: past cover (a block hit), at a creature
    public static final int OFFSET_MAX = 3, OFFSET_BLOCK = 1, OFFSET_ENTITY = 0;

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

    // the measure with its noise: the true distance and up to NOISE more or less, never under 0
    public static double noisy(double distance, double unit) {
        return Math.max(0.0, distance + (unit * 2.0 - 1.0) * NOISE);
    }

    public static double horizontal(double fx, double fz, double tx, double tz) {
        return Math.hypot(tx - fx, tz - fz);
    }
}
