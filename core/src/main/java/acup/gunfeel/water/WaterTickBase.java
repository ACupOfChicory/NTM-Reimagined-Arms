package acup.gunfeel.water;

/**
 * The numbers of a bullet's tick in water (26.2: WaterTick), the same on every version: the sinking speed, the skip's
 * seed, the damage share at a point and at the end of the tick. The version keeps the bullet, its path and the game's
 * calls; it hands the numbers here.
 */
public class WaterTickBase {
    protected WaterTickBase() {
    }

    // sinking: straight down by NTM's gravity (at least MIN_G a tick), no faster than SINK (1 block a second); its
    // motionMult is 1 meanwhile (MixinWaterBullet), so the motion is the path a tick
    public static final double SINK = 0.05, MIN_G = 0.01;
    // a level part of a motion shorter than this is none (straight down or up)
    public static final double FLAT_MIN = 1e-4;

    // the sinking bullet's vertical motion with NTM's gravity g: at least MIN_G a tick
    public static double sinkVy(double g, double vy) {
        if (g < MIN_G) vy -= MIN_G - g;
        return vy;
    }

    public static double sinkSpeed(double vy) {
        return Math.clamp(vy, -SINK, 0);
    }

    // the length of the level part of a motion
    public static double flatLength(double x, double z) {
        return Math.sqrt(x * x + z * z);
    }

    // the skip's turn: by the bullet's id and its skips so far, the same on the server, the client's bullet and the
    // tracer
    public static long seed(int id, int skips) {
        return id * 0x9E3779B97F4A7C15L + skips * 7919L;
    }

    // what is left of the bullet's damage at a point of its path: (f there / f the damage is counted at)²
    public static float kOf(double fAt, double unit) {
        double q = fAt / unit;
        return (float) (q * q);
    }

    // NTM's test found a block this tick (hitT: where along the path, NaN: none)
    public static boolean inPath(double hitT) {
        return !Double.isNaN(hitT);
    }

    // the block is before the end of the path (endT: the end's place along it)
    public static boolean before(double hitT, double endT) {
        return hitT < endT - 1e-7;
    }

    // Vec3.distanceToSqr(other) of the point (x, y, z) on core's other: other − this, (dx² + dy²) + dz² as there
    public static double distanceToSqr(double x, double y, double z, acup.gunfeel.Vec3d other) {
        double dx = other.x() - x, dy = other.y() - y, dz = other.z() - z;
        return dx * dx + dy * dy + dz * dz;
    }

    // the damage's factor from the tick's starting f0 to its new f1
    public static float damageMult(double f0, double f1) {
        return (float) ((f1 / f0) * (f1 / f0));
    }
}
