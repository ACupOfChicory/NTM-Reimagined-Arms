package acup.gunfeel.gl54;

// Where the barrel has to point for the grenade to meet a point in the world, from where the shooter stands now: the heading
// toward the point and the launch angle that Gl54Ballistics finds for the point's distance and height against the muzzle
// (not flat ground). The muzzle is where NTM puts the grenade: the receiver's offset from the eye, 0.75 forward along the look and
// 0.0625 down, so it moves a little with the aim, and the solution is taken again from where it then is. Aimed, NTM puts the
// shot on the line of sight with no sideways shift (from the hip it is 0.1875 to the right); the marker is for the aimed gun.
// On plain numbers, step for step as the version's vectors do them (the 26.2 Gl54Aim builds its Vec3s from these).
public final class Gl54AimMath {
    public static final double FORWARD = 0.75, DOWN = 0.0625;
    // a vector shorter than this normalises to zero (the version's normalize: 1.0E-5F as a double)
    static final double TINY = 1.0E-5F;

    private Gl54AimMath() {
    }

    // the direction to fly (a unit vector), the muzzle it is for, the horizontal distance from there to the point, the launch
    // angle, and whether the grenade reaches that far
    public record Aim(double dx, double dy, double dz, double mx, double my, double mz, double horizontal, double elevation,
            boolean reachable) {
    }

    // a vector of length one along (x, y, z), zero for one too short
    static double[] normalize(double x, double y, double z) {
        double d = Math.sqrt(x * x + y * y + z * z);
        return d < TINY ? new double[] {0, 0, 0} : new double[] {x / d, y / d, z / d};
    }

    // where a grenade fired along (lx, ly, lz) from the eye begins
    public static double[] muzzle(double ex, double ey, double ez, double lx, double ly, double lz) {
        double[] f = normalize(lx, ly, lz);
        double h = Math.hypot(f[0], f[2]);
        double rx, ry, rz;
        if (h < 1e-6) {
            rx = -1;
            ry = 0;
            rz = 0;
        } else {
            rx = -f[2] / h;
            ry = 0;
            rz = f[0] / h;
        }
        // up = right x f
        double ux = ry * f[2] - rz * f[1], uy = rz * f[0] - rx * f[2], uz = rx * f[1] - ry * f[0];
        double ax = ex + f[0] * FORWARD, ay = ey + f[1] * FORWARD, az = ez + f[2] * FORWARD;
        return new double[] {ax + ux * -DOWN, ay + uy * -DOWN, az + uz * -DOWN};
    }

    // the look only seeds the muzzle's place; the answer is the same for any look near the aim
    public static Aim solve(double ex, double ey, double ez, double lx, double ly, double lz, double tx, double ty, double tz) {
        double[] dir = normalize(lx, ly, lz);
        double[] muzzle = muzzle(ex, ey, ez, dir[0], dir[1], dir[2]);
        Gl54Ballistics.Holdover h = new Gl54Ballistics.Holdover(0, true);
        for (int i = 0; i < 4; i++) {
            double dx = tx + -muzzle[0], dy = ty + -muzzle[1], dz = tz + -muzzle[2];
            double flat = Math.hypot(dx, dz);
            if (flat < 1e-3) {
                // straight above or below: up or down
                return new Aim(0, dy >= 0 ? 1 : -1, 0, muzzle[0], muzzle[1], muzzle[2], flat, dy >= 0 ? Math.PI / 2 : -Math.PI / 2, true);
            }
            h = Gl54Ballistics.elevation(flat, dy);
            double c = Math.cos(h.angle()), s = Math.sin(h.angle());
            dir = new double[] {dx / flat * c, s, dz / flat * c};
            muzzle = muzzle(ex, ey, ez, dir[0], dir[1], dir[2]);
        }
        double dx = tx + -muzzle[0], dz = tz + -muzzle[2];
        return new Aim(dir[0], dir[1], dir[2], muzzle[0], muzzle[1], muzzle[2], Math.hypot(dx, dz), h.angle(), h.reachable());
    }
}
