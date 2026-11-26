package acup.gunfeel.gl54;

import net.minecraft.world.phys.Vec3;

// Where the barrel has to point for the grenade to meet a point in the world, from where the shooter stands now: the heading
// toward the point and the launch angle that Gl54Ballistics finds for the point's distance and height against the muzzle
// (not flat ground). The muzzle is where NTM puts the grenade: the receiver's offset from the eye, 0.75 forward along the look and
// 0.0625 down, so it moves a little with the aim, and the solution is taken again from where it then is. Aimed, NTM puts the
// shot on the line of sight with no sideways shift (from the hip it is 0.1875 to the right); the marker is for the aimed gun.
// The numbers are core's Gl54AimMath; this keeps the Vec3 form its callers (ReflexDraw, the stands) link against.
public final class Gl54Aim {
    public static final double FORWARD = Gl54AimMath.FORWARD, DOWN = Gl54AimMath.DOWN;

    private Gl54Aim() {
    }

    // the direction to fly (a unit vector), the muzzle it is for, the horizontal distance from there to the point, the launch
    // angle, and whether the grenade reaches that far
    public record Aim(Vec3 direction, Vec3 muzzle, double horizontal, double elevation, boolean reachable) {
    }

    // where a grenade fired along `look` from the eye begins
    public static Vec3 muzzle(Vec3 eye, Vec3 look) {
        double[] m = Gl54AimMath.muzzle(eye.x, eye.y, eye.z, look.x, look.y, look.z);
        return new Vec3(m[0], m[1], m[2]);
    }

    // `look` only seeds the muzzle's place; the answer is the same for any look near the aim
    public static Aim solve(Vec3 eye, Vec3 look, Vec3 target) {
        Gl54AimMath.Aim a = Gl54AimMath.solve(eye.x, eye.y, eye.z, look.x, look.y, look.z, target.x, target.y, target.z);
        return new Aim(new Vec3(a.dx(), a.dy(), a.dz()), new Vec3(a.mx(), a.my(), a.mz()), a.horizontal(), a.elevation(), a.reachable());
    }
}
