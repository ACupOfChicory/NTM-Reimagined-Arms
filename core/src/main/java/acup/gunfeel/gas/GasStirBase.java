package acup.gunfeel.gas;

import java.util.function.BooleanSupplier;

import acup.gunfeel.CoreServices;
import acup.gunfeel.ReaimTimes;
import acup.gunfeel.host.GasGround;

/**
 * Bullets and blasts stir the gas clouds (server key {@code gasStir}, on by default); smoke has its own rule
 * (26.2's {@code SmokeHole}: a blast's hole that closes, bullets nothing). The numbers:
 *
 * <ul>
 * <li>a bullet's path through a cloud: the cells it crosses keep 80% of their gas, the cells next to them 94%. One shot
 * leaves a faint trace; a burst of ten down one line clears a channel (0.8^10, about a tenth left) a block or so wide;
 * <li>a blast: within twice its reach the gas goes, all but 5% in the middle and less out to the edge (a quadratic fall
 * off). A GL-54 high-explosive grenade (reach 3) clears a ball of 6 blocks, some 60% of a chlorine grenade's cloud
 * three seconds after it burst; a creeper (power 3, reach 6) up to 12; the reach is at most 16, the cloud's own half
 * width and a little more.
 * </ul>
 *
 * What is taken is gone, not pushed aside: the cloud has nothing outside its cells to push it into.
 *
 * <p>The rules are here; going through the clouds and stirring them is the version's smoke ({@link GasGround#stir}).
 */
public class GasStirBase {
    public static final String KEY = "gasStir";
    public static final float LINE_KEEP = 0.80F, LINE_KEEP_NEAR = 0.94F;
    public static final float BLAST_MOST = 0.95F;
    /** The gas's reach of a blast, times the blast's own reach. */
    public static final float BLAST_REACH = 2F;
    public static final float BLAST_REACH_MAX = 16F;

    private static final class Ports {
        static final GasGround GROUND = CoreServices.load(GasGround.class, GasGround.MISSING);
    }

    protected GasStirBase() {
    }

    public static boolean enabled() {
        return ReaimTimes.flag(KEY, true);
    }

    /** A bullet moved from x0, y0, z0 to x1, y1, z1 this tick. */
    public static void bullet(Object level, double x0, double y0, double z0, double x1, double y1, double z1) {
        bullet(level, x0, y0, z0, x1, y1, z1, GasStirBase::enabled, Ports.GROUND);
    }

    static void bullet(Object level, double x0, double y0, double z0, double x1, double y1, double z1, BooleanSupplier on, GasGround ground) {
        // a bullet that did not move (stuck after a hit) stirs nothing
        double dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
        if (dx * dx + dy * dy + dz * dz < 1e-6 || !on.getAsBoolean() || ground.clouds(level) == null) return;
        ground.stir(level, true, false, x0, y0, z0, x1, y1, z1, LINE_KEEP, LINE_KEEP_NEAR);
    }

    /** A blast of this reach (where it hurts, in blocks) went off at x, y, z. */
    public static void blast(Object level, double x, double y, double z, float reach) {
        blast(level, x, y, z, reach, GasStirBase::enabled, Ports.GROUND);
    }

    static void blast(Object level, double x, double y, double z, float reach, BooleanSupplier on, GasGround ground) {
        if (!(reach > 0F) || !on.getAsBoolean() || ground.clouds(level) == null) return;
        float r = Math.min(BLAST_REACH_MAX, reach * BLAST_REACH);
        ground.stir(level, true, true, x, y, z, r, 0, 0, BLAST_MOST, 0F);
    }
}
