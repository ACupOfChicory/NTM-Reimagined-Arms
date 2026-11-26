package acup.gunfeel.smoke;

import java.util.function.BooleanSupplier;

import acup.gunfeel.CoreServices;
import acup.gunfeel.ReaimTimes;
import acup.gunfeel.host.GasGround;

/**
 * A mob does not see through smoke ({@code smokeBlocksMobSight} in the server's properties, off by default): its line
 * of sight to a target fails when the smoke between their eyes lets less than about 5% through. A mob loses a target
 * it cannot see as it would behind a wall; one close enough to touch still finds it.
 *
 * <p>The rule is here; the level's clouds are the version's ({@link GasGround#clouds}).
 */
public class SmokeSightBase {
    public static final String KEY = "smokeBlocksMobSight";
    // optical depth past which nothing is seen (e^-3 = 5%), and how near a target is felt rather than seen
    static final float DEPTH = 3F;
    static final double TOUCH = 2.5;

    private static final class Ports {
        static final GasGround GROUND = CoreServices.load(GasGround.class, GasGround.MISSING);
    }

    protected SmokeSightBase() {
    }

    static boolean enabled() {
        return ReaimTimes.flag(KEY, false);
    }

    /**
     * Whether the smoke hides a target whose eyes are at tx, ty, tz from a mob whose eyes are at fx, fy, fz, in a server
     * level. The cheap checks come first: no clouds, the key off, near enough to touch.
     */
    public static boolean hides(Object level, double fx, double fy, double fz, double tx, double ty, double tz) {
        return hides(level, fx, fy, fz, tx, ty, tz, SmokeSightBase::enabled, Ports.GROUND);
    }

    static boolean hides(Object level, double fx, double fy, double fz, double tx, double ty, double tz, BooleanSupplier on, GasGround ground) {
        SmokeCloudSet<?> all = ground.clouds(level);
        if (all == null || all.isEmpty()) return false;
        if (!on.getAsBoolean()) return false;
        // as Vec3.distanceToSqr: to minus from on each axis, x, y, z summed in that order
        double dx = tx - fx, dy = ty - fy, dz = tz - fz;
        if (dx * dx + dy * dy + dz * dz < TOUCH * TOUCH) return false;
        return all.opticalDepth(fx, fy, fz, tx, ty, tz) > DEPTH;
    }
}
