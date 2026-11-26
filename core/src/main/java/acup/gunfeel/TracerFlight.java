package acup.gunfeel;

// A tracer's flight on the client without the world: the path tested a tick at a time, where and when a piece stops,
// a bounce's and water's next piece, the server's stop on the pieces. The version (26.2: Tracers) keeps the piece
// (its Shot), tests the path against its world and makes the holes. The vector arithmetic is the version's Vec3's, in
// its order (26.2's javap: add(x, y, z) as x + x', subtract as add of the negations, scale as multiply(k, k, k),
// dot x·x' + y·y' + z·z', length sqrt(x·x + y·y + z·z)).
public final class TracerFlight {
    private TracerFlight() {
    }

    // tests of the path in one frame at most (a slow frame spans several ticks)
    static final int MAX_STEPS = 64;

    // a piece flown: how far its path is tested, where it stopped (NaN: not yet), one step of the test up to t (the
    // version's world, c)
    public interface Flown<C> {
        double checked();

        double end();

        void step(C c, double t);
    }

    // test the piece's path up to t ticks, a tick at a time, as the server moves the bullet: water changes the speed
    // only at a tick's end. Stops when a step moves no further
    public static <C> void fly(Flown<C> s, C c, double t) {
        for (int i = 0; i < MAX_STEPS && Double.isNaN(s.end()) && s.checked() < t; i++) {
            double before = s.checked();
            s.step(c, Math.min(t, Math.floor(s.checked() + 1e-9) + 1));
            if (s.checked() <= before) break;
        }
    }

    // how far one step tests: with a trace, whole ticks and up to the whole tick past the server's stop (where it meets
    // a block hangs neither on the frames nor on when the stop came); else not past the server's stop
    public static double stepTo(double t, double confirmedEnd, boolean trace) {
        if (trace) return Double.isNaN(confirmedEnd) ? Math.floor(t) : Math.min(Math.floor(t), Math.ceil(confirmedEnd));
        if (!Double.isNaN(confirmedEnd)) return Math.min(t, confirmedEnd);
        return t;
    }

    // the tick whose water the piece meets next
    public static int tick(double checked) {
        return (int) Math.floor(checked + 1e-9);
    }

    // a piece's speed (blocks a tick, never 0)
    public static double speed(double vx, double vy, double vz) {
        return Math.max(Math.sqrt(vx * vx + vy * vy + vz * vz), 1e-3);
    }

    // the vertical speed after t ticks of gravity g
    public static double vy(double vy, float g, double t) {
        return vy - g * t;
    }

    // the point of the tested path at t ticks into o. The first tick runs straight from the shooter's eyes (eye) to
    // where the bullet is after it, as the server tests it
    public static void tested(double sx, double sy, double sz, double vx, double vy, double vz, float g, boolean eye,
            double ex, double ey, double ez, double t, double[] o) {
        if (!eye || t >= 1.0) {
            o[0] = sx + vx * t;
            o[1] = sy + (vy * t - 0.5 * g * t * t);
            o[2] = sz + vz * t;
            return;
        }
        double ox = sx + vx, oy = sy + (vy - 0.5 * g), oz = sz + vz;
        o[0] = ex + (ox + -ex) * t;
        o[1] = ey + (oy + -ey) * t;
        o[2] = ez + (oz + -ez) * t;
    }

    // the tick a step met something d along its len (from checked to t): by an entity, a block
    public static double endByEntity(double checked, double t, double d, double len) {
        return checked + (t - checked) * d / len;
    }

    public static double endByBlock(double checked, double t, double reach, double len) {
        return checked + (t - checked) * (len > 1e-6 ? reach / len : 0.0);
    }

    // the time of a hit d along the step, from the bullet's first piece's start
    public static double hitTime(double born, double rootBorn, double checked, double t, double d, double len) {
        return born - rootBorn + checked + (t - checked) * d / len;
    }

    // the point k of the way along dir from a (a.add(dir.scale(k))), into o
    public static void along(double ax, double ay, double az, double dx, double dy, double dz, double k, double[] o) {
        o[0] = ax + dx * k;
        o[1] = ay + dy * k;
        o[2] = az + dz * k;
    }

    // NTM's ricochet: the velocity mirrored on the face's axis (0 x, 1 y, 2 z) and scaled by water's q, into o
    public static void bounce(int axis, double vx, double vy, double vz, double q, double[] o) {
        o[0] = (axis == 0 ? -vx : vx) * q;
        o[1] = (axis == 1 ? -vy : vy) * q;
        o[2] = (axis == 2 ? -vz : vz) * q;
    }

    // ticks a piece begun at `at` still has
    public static long left(long lifeTicks, double at) {
        return (long) Math.max(0.0, lifeTicks - at);
    }

    // a bounced piece starts this far along (not at the very face it left)
    public static final double BOUNCED_CHECKED = 1e-4;

    // the speed fraction water left at a point, of the piece's own (f: water's there; 1 without water)
    public static double ratio(double f, double waterF) {
        return f / waterF;
    }

    // what is left of the damage at that fraction (WaterTick.k)
    public static float k(double q) {
        return (float) (q * q);
    }

    // the piece after water: from where water cut it at tick `at`, its velocity there scaled by ratio, or along the
    // skip's direction (skip) at its speed by ratio. Into o
    public static void afterWater(double vx, double vy, double vz, float g, double at, boolean skip, double dx, double dy,
            double dz, double ratio, double[] o) {
        double wy = vy - g * at;
        if (skip) {
            double s = Math.sqrt(vx * vx + wy * wy + vz * vz) * ratio;
            o[0] = dx * s;
            o[1] = dy * s;
            o[2] = dz * s;
            return;
        }
        o[0] = vx * ratio;
        o[1] = wy * ratio;
        o[2] = vz * ratio;
    }

    // the server's stop at age (ticks since the bullet's first piece) on a piece begun at born: the tick it stopped
    // at; where it ends now: there when tested that far, else not yet (NaN)
    public static double confirmedEnd(double age, double born, double rootBorn) {
        return Math.max(0, age - (born - rootBorn));
    }

    public static double endAtStop(double checked, double confirmedEnd) {
        return checked >= confirmedEnd ? confirmedEnd : Double.NaN;
    }

    // a piece begun after the one the stop fell on: its stop, and whether it already stops there (end, else as it was)
    public static double endFrom(double checked, double confirmedEnd, double end) {
        return checked >= confirmedEnd ? confirmedEnd : end;
    }

    // p lies past the server's stop point along the bullet's velocity v (its holes there are taken back)
    public static boolean past(double px, double py, double pz, double sx, double sy, double sz, double vx, double vy, double vz) {
        return (px + -sx) * vx + (py + -sy) * vy + (pz + -sz) * vz > 1e-5;
    }

    // the drawn muzzle's offset from the bullet's start is over 3 blocks: none (zero)
    public static boolean farMuzzle(double x, double y, double z) {
        return x * x + y * y + z * z > 9.0;
    }
}
