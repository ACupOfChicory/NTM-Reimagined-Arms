package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import org.junit.jupiter.api.Test;

import acup.gunfeel.BulletMotion;
import acup.gunfeel.Vec3d;
import acup.gunfeel.ammo.FlamerArc;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/**
 * FireStreamDrops in core (Vec3d, a face as an int, FireFlight) flies, draws and ends its drops as it did on 26.2
 * (FireStreamDropsOld): two guns of each pair of fuels swung about, firing and stopping, among a floor, a ceiling, a wall,
 * a mob's box and water, at changing frame rates; every call to the world the same, with the same numbers, every frame.
 * Both by the flight of the NTM the old copy was written for; the later one's is FireStreamPhysicsTest's.
 */
class FireStreamDropsCoreTest {
    // the places a drop meets (blocks' faces by Direction's 3D value, -1 a mob): {x, y, z, face}, or null
    private static double[] meet(double ax, double ay, double az, double bx, double by, double bz, int owner) {
        double best = 2;
        int face = 0;
        if (by < 0 && ay >= 0) { best = ay / (ay - by); face = Direction.UP.get3DDataValue(); }
        if (by > 6 && ay <= 6 && (6 - ay) / (by - ay) < best) { best = (6 - ay) / (by - ay); face = Direction.DOWN.get3DDataValue(); }
        if (bz > 9 && az <= 9 && ay < 3 && (9 - az) / (bz - az) < best) { best = (9 - az) / (bz - az); face = Direction.NORTH.get3DDataValue(); }
        if (bx < -4 && ax >= -4 && (-4 - ax) / (bx - ax) < best) { best = (-4 - ax) / (bx - ax); face = Direction.EAST.get3DDataValue(); }
        // a mob's box in front of the second gun (not its own)
        if (owner != 2 && bz > 4 && az <= 4 && (4 - az) / (bz - az) < best) {
            double t = (4 - az) / (bz - az), x = ax + t * (bx - ax), y = ay + t * (by - ay);
            if (x > 1 && x < 2 && y > 0 && y < 2) { best = t; face = -1; }
        }
        if (best > 1) return null;
        return new double[] {ax + best * (bx - ax), ay + best * (by - ay), az + best * (bz - az), face};
    }

    private static boolean wet(double ax, double az, double bx, double bz) { return Math.max(ax, bx) > 5 && Math.max(az, bz) > 7; }

    private static float day(double x, double y, double z) { return (float) (0.5 + 0.5 * Math.sin(x * 0.7 + z * 0.3)) * (y > 4 ? 0.5F : 1F); }

    private static final int[] seen = new int[8];

    private static void v(StringBuilder b, double x, double y, double z) { b.append(' ').append(x).append(',').append(y).append(',').append(z); }

    private static void v(StringBuilder b, Vec3 p) { if (p == null) b.append(" null"); else v(b, p.x, p.y, p.z); }

    private static void v(StringBuilder b, Vec3d p) { if (p == null) b.append(" null"); else v(b, p.x(), p.y(), p.z()); }

    private static FireStreamDropsOld.World oldWorld(StringBuilder b) {
        return new FireStreamDropsOld.World() {
            public FireStreamDropsOld.Hit hit(Vec3 a, Vec3 c, int owner) {
                double[] m = meet(a.x, a.y, a.z, c.x, c.y, c.z, owner);
                b.append("\nhit").append(owner); v(b, a); v(b, c);
                if (m == null) return null;
                seen[(int) m[3] + 1]++;
                return new FireStreamDropsOld.Hit(new Vec3(m[0], m[1], m[2]), m[3] < 0 ? null : Direction.from3DDataValue((int) m[3]));
            }
            public boolean wet(Vec3 a, Vec3 c, int fuel) {
                boolean w = FireStreamDropsCoreTest.wet(a.x, a.z, c.x, c.z);
                b.append("\nwet").append(fuel).append(w); v(b, a); v(b, c);
                if (w) seen[7]++;
                return w;
            }
            public float day(Vec3 at) { b.append("\nday"); v(b, at); return FireStreamDropsCoreTest.day(at.x, at.y, at.z); }
            public void drop(FireStreamDropsOld.Drop d) {
                b.append("\ndrop ").append(d.id).append(' ').append(d.owner).append(' ').append(d.fuel);
                v(b, d.origin); v(b, d.axis); v(b, d.position); v(b, d.velocity); v(b, d.line);
                b.append(' ').append(d.age).append(' ').append(d.out).append(' ').append(d.previousSpeed).append(' ').append(d.life).append(' ').append(d.day);
            }
            public void puff(int fuel, Vec3 at, int count, Vec3 velocity, float day) {
                b.append("\npuff").append(fuel).append(' ').append(count).append(' ').append(day); v(b, at); v(b, velocity);
            }
            public void puff(int fuel, Vec3 at, int count, Vec3 velocity, float day, float calm) {
                b.append("\npuffc").append(fuel).append(' ').append(count).append(' ').append(day).append(' ').append(calm); v(b, at); v(b, velocity);
            }
            public void tongue(int fuel, Vec3 at, Vec3 velocity, float day, float calm, double out, int owner) {
                b.append("\ntongue").append(fuel).append(' ').append(day).append(' ').append(calm).append(' ').append(out).append(' ').append(owner); v(b, at); v(b, velocity);
            }
            public void fall(int fuel, Vec3 at, Vec3 velocity, float day) { b.append("\nfall").append(fuel).append(' ').append(day); v(b, at); v(b, velocity); }
            public void pilot(Vec3 at, Vec3 velocity, float day) { b.append("\npilot ").append(day); v(b, at); v(b, velocity); }
            public void ended(FireStreamDropsOld.Drop d, FireStreamDropsOld.Hit hit) {
                b.append("\nended ").append(d.id); v(b, d.position);
                if (hit != null) { v(b, hit.position()); b.append(' ').append(hit.face() == null ? -1 : hit.face().get3DDataValue()); }
            }
        };
    }

    private static FireStreamDrops.World newWorld(StringBuilder b) {
        return new FireStreamDrops.World() {
            public FireStreamDrops.Hit hit(Vec3d a, Vec3d c, int owner) {
                double[] m = meet(a.x(), a.y(), a.z(), c.x(), c.y(), c.z(), owner);
                b.append("\nhit").append(owner); v(b, a); v(b, c);
                return m == null ? null : new FireStreamDrops.Hit(new Vec3d(m[0], m[1], m[2]), (int) m[3]);
            }
            public boolean wet(Vec3d a, Vec3d c, int fuel) {
                boolean w = FireStreamDropsCoreTest.wet(a.x(), a.z(), c.x(), c.z());
                b.append("\nwet").append(fuel).append(w); v(b, a); v(b, c);
                return w;
            }
            public float day(Vec3d at) { b.append("\nday"); v(b, at); return FireStreamDropsCoreTest.day(at.x(), at.y(), at.z()); }
            public void drop(FireStreamDrops.Drop d) {
                b.append("\ndrop ").append(d.id).append(' ').append(d.owner).append(' ').append(d.fuel);
                v(b, d.origin); v(b, d.axis); v(b, d.position); v(b, d.velocity); v(b, d.line);
                b.append(' ').append(d.age).append(' ').append(d.out).append(' ').append(d.previousSpeed).append(' ').append(d.life).append(' ').append(d.day);
            }
            public void puff(int fuel, Vec3d at, int count, Vec3d velocity, float day) {
                b.append("\npuff").append(fuel).append(' ').append(count).append(' ').append(day); v(b, at); v(b, velocity);
            }
            public void puff(int fuel, Vec3d at, int count, Vec3d velocity, float day, float calm) {
                b.append("\npuffc").append(fuel).append(' ').append(count).append(' ').append(day).append(' ').append(calm); v(b, at); v(b, velocity);
            }
            public void tongue(int fuel, Vec3d at, Vec3d velocity, float day, float calm, double out, int owner) {
                b.append("\ntongue").append(fuel).append(' ').append(day).append(' ').append(calm).append(' ').append(out).append(' ').append(owner); v(b, at); v(b, velocity);
            }
            public void fall(int fuel, Vec3d at, Vec3d velocity, float day) { b.append("\nfall").append(fuel).append(' ').append(day); v(b, at); v(b, velocity); }
            public void pilot(Vec3d at, Vec3d velocity, float day) { b.append("\npilot ").append(day); v(b, at); v(b, velocity); }
            public void ended(FireStreamDrops.Drop d, FireStreamDrops.Hit hit) {
                b.append("\nended ").append(d.id); v(b, d.position);
                if (hit != null) { v(b, hit.position()); b.append(' ').append(hit.face()); }
            }
        };
    }

    private static final double[][] FLIGHTS = {{20, 0.02, 0, 199, 0}, {FlamerArc.GAS_SPEED * 20, 0, 0, FlamerArc.GAS_LIFE, 1}, {30, 0.035, 0.05, 60, 0}};

    // the tuning (F10) both read, set alike; put back after
    private static void tune(int fuel, double full, double near, double drift, double width, double from, double open) {
        FireStreamDrops.TUNE_TONGUE_FULL[fuel] = FireStreamDropsOld.TUNE_TONGUE_FULL[fuel] = full;
        FireStreamDrops.TUNE_TONGUE_NEAR[fuel] = FireStreamDropsOld.TUNE_TONGUE_NEAR[fuel] = near;
        FireStreamDrops.TUNE_TONGUE_DRIFT[fuel] = FireStreamDropsOld.TUNE_TONGUE_DRIFT[fuel] = drift;
        FireStreamDrops.TUNE_WIDTH[fuel] = FireStreamDropsOld.TUNE_WIDTH[fuel] = width;
        FireStreamDrops.TUNE_OPEN_FROM[fuel] = FireStreamDropsOld.TUNE_OPEN_FROM[fuel] = from;
        FireStreamDrops.TUNE_OPEN[fuel] = FireStreamDropsOld.TUNE_OPEN[fuel] = open;
    }

    private static void run(int fuelA, int fuelB, long seed) {
        Random r = new Random(seed);
        var a = new FireStreamDropsOld(seed);
        var b = new FireStreamDrops(seed);
        var la = new StringBuilder();
        var lb = new StringBuilder();
        var wa = oldWorld(la);
        var wb = newWorld(lb);
        int[] fuels = {fuelA, fuelB};
        double[][] fl = {FLIGHTS[r.nextInt(3)], FLIGHTS[r.nextInt(3)]};
        boolean[] topaz = {r.nextBoolean(), r.nextBoolean()};
        for (int f = 0; f < 700; f++) {
            String at = fuelA + "/" + fuelB + " frame " + f;
            if (f == 250) for (int fuel : fuels) tune(fuel, 2.0, 0.3, 0.35, 0.4, 1.5, 1.6);
            if (f == 300) { a.density = 0.4; b.density = 0.4; }
            if (f == 520) { a.density = 1.7; b.density = 1.7; }
            for (int k = 0; k < 2; k++) {
                int owner = k + 1;
                double t = f / 60.0, yaw = Math.sin(t * (1.3 + k)) * 0.9 + k * 0.4, pitch = Math.sin(t * 0.7 + k) * 0.5 + (k == 1 ? 0.25 : -0.1);
                double mx = k * 2.5 - 1 + Math.sin(t * 2) * 0.2, my = 1.5 + Math.cos(t * 1.1) * 0.1, mz = Math.cos(t * 0.9) * 0.3;
                double dx = Math.sin(yaw) * Math.cos(pitch), dy = Math.sin(pitch), dz = Math.cos(yaw) * Math.cos(pitch);
                boolean firing = (f / (90 + 40 * k)) % 3 != 2 && f < 620;
                double[] g = fl[k];
                var fa = new FireBulletFlightOld(g[0], g[1], g[2], (int) g[3], g[4] > 0);
                var fb = new FireFlight(g[0], g[1], g[2], (int) g[3], g[4] > 0, BulletMotion.HEADING);
                boolean spawn = (f / 70 + k) % 2 == 0;
                if ((f + k) % 5 != 4) {
                    var ea = a.source(owner, fuels[k], topaz[k], fa, new Vec3(mx, my, mz), new Vec3(dx, dy, dz), firing);
                    var eb = b.source(owner, fuels[k], topaz[k], fb, new Vec3d(mx, my, mz), new Vec3d(dx, dy, dz), firing);
                    ea.spawn = spawn ? new Vec3(mx - dx * 0.4, my - 0.1, mz - dz * 0.4) : null;
                    eb.spawn = spawn ? new Vec3d(mx - dx * 0.4, my - 0.1, mz - dz * 0.4) : null;
                    ea.remote = eb.remote = k == 1;
                } else if (a.emitters.get(owner) != null) {
                    // a remote gun's look now, as FireStreamClient sets it between its bullets
                    var ea = a.emitters.get(owner);
                    var eb = b.emitters.get(owner);
                    ea.muzzle = new Vec3(mx, my, mz);
                    eb.muzzle = new Vec3d(mx, my, mz);
                    ea.direction = new Vec3(dx, dy, dz);
                    eb.direction = new Vec3d(dx, dy, dz);
                    ea.firing = eb.firing = firing && f % 3 != 0;
                }
            }
            double dt = f % 97 == 50 ? 0 : f % 13 == 3 ? 0.11 : 1.0 / (30 + (f * 7) % 115);
            a.frame(dt, wa);
            b.frame(dt, wb);
            assertEquals(la.toString(), lb.toString(), at);
            la.setLength(0);
            lb.setLength(0);
            assertEquals(a.slices.size(), b.slices.size(), at + ": slices");
            assertEquals(a.emitted, b.emitted, at + ": emitted");
            assertEquals(a.tongues, b.tongues, at + ": tongues");
            assertEquals(a.drawn, b.drawn, at + ": drawn");
            assertEquals(a.endedCount, b.endedCount, at + ": ended");
            assertEquals(a.time, b.time, at + ": time");
            for (int owner = 1; owner <= 2; owner++) {
                double px = Math.sin(f * 0.05) * 2, py = 1.2 + Math.cos(f * 0.03) * 0.5, pz = 3 + (f % 40) * 0.15;
                double[] oa = a.against(owner, new Vec3(px, py, pz)), ob = b.against(owner, new Vec3d(px, py, pz));
                assertEquals(java.util.Arrays.toString(oa), java.util.Arrays.toString(ob), at + ": against " + owner);
            }
        }
    }

    @Test
    void fliesAndEndsAsOn262() {
        double[][] keep = {FireStreamDrops.TUNE_TONGUE_FULL.clone(), FireStreamDrops.TUNE_TONGUE_NEAR.clone(), FireStreamDrops.TUNE_TONGUE_DRIFT.clone(),
                FireStreamDrops.TUNE_WIDTH.clone(), FireStreamDrops.TUNE_OPEN_FROM.clone(), FireStreamDrops.TUNE_OPEN.clone()};
        try {
            // both from the code's own tuning (the owner's for diesel, gas and napalm since 12-12; the old copy keeps X2223's)
            for (int fuel = 0; fuel < 4; fuel++)
                tune(fuel, keep[0][fuel], keep[1][fuel], keep[2][fuel], keep[3][fuel], keep[4][fuel], keep[5][fuel]);
            run(FireStreamDrops.DIESEL, FireStreamDrops.GAS, 5);
            run(FireStreamDrops.NAPALM, FireStreamDrops.BALEFIRE, 6);
            run(FireStreamDrops.GAS, FireStreamDrops.NAPALM, 7);
        } finally {
            for (int fuel = 0; fuel < 4; fuel++)
                tune(fuel, keep[0][fuel], keep[1][fuel], keep[2][fuel], keep[3][fuel], keep[4][fuel], keep[5][fuel]);
        }
        // (met: a mob, the floor's top, the ceiling, the wall's side, the side wall; water)
        String why = java.util.Arrays.toString(seen);
        for (int i : new int[] {0, 1, 2, 3, 6, 7}) assertTrue(seen[i] > 10, why);
    }
}
