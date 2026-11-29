package acup.gunfeel.gl54;

import net.minecraft.world.phys.Vec3;

// A grenade fired while the gun holds a measured range bursts after flying that far (horizontally, from where it was fired),
// from the hip as well as aimed (design.md: "the grenade bursts after flying it, wherever it is fired"). An impact before that
// still bursts it, and the fuse is armed after the same 3 blocks as the rest (a range under 3 blocks fuses at 3). With no
// measurement there is no fuse. The distance is taken from the gun in the shooter's hand on the grenade's first tick.
final class Gl54Fuse {
    private Gl54Fuse() {
    }

    // the horizontal distance at which a grenade for this stored range bursts: the range and the shooter's shift (the offset);
    // NaN for none. Not before the arming distance.
    static double distance(float range, int offset) {
        return Gl54Flight.fuse(range, offset);
    }

    // where in a step that went from horizontal distance d0 to d1 the fuse f is crossed (0..1); NaN if it is not
    static double crossing(double d0, double d1, double f) {
        return Gl54Flight.crossing(d0, d1, f);
    }

    // The burst for a point in the world: the horizontal distance from where the grenade begins to the point, and the shift. The
    // distance is taken at the shot, so a shooter who has moved since the measurement still has it burst at the point.
    static double distance(Vec3 target, Vec3 start, int offset) {
        if (target == null) return Double.NaN;
        return Gl54Flight.fuse(target.x, target.z, start.x, start.z, offset);
    }
}
