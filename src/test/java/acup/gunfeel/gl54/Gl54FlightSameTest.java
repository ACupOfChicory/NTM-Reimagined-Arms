package acup.gunfeel.gl54;

import static org.junit.jupiter.api.Assertions.*;

import java.util.SplittableRandom;

import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

// G2: core's Gl54Flight and Gl54AimMath, and the 26.2 facades on them (Gl54Grenade, Gl54Fuse, Gl54Range, Gl54Aim), against
// the code they came from (Old, copied from main e9f4c44, on the game's own Vec3 and BlockPos): every double and float bit
// for bit, on grids and 10^5 random points, with the aim straight up and down, out of reach, and a zero look.
class Gl54FlightSameTest {
    static final int N = 100_000;

    // ---- the old code (26.2 at e9f4c44)
    static final class Old {
        static final float RADIUS = 3F, BASE_DAMAGE = 45F, AREA_SHARE = 0.4F, DUD_DAMAGE = 4F;
        static final double ARM_DISTANCE = 3.0, REACH = 200.0, NOISE = 0.5;
        static final int OFFSET_MAX = 3, OFFSET_BLOCK = 1, OFFSET_ENTITY = 0;
        static final double FORWARD = 0.75, DOWN = 0.0625;

        static float damageAt(double distance) {
            return distance >= RADIUS ? 0F : (float) (BASE_DAMAGE * (1.0 - distance / RADIUS));
        }

        static float areaDamageAt(double distance) {
            return damageAt(distance) * AREA_SHARE;
        }

        static boolean armed(double flown) {
            return flown >= ARM_DISTANCE;
        }

        static double distanceToBlock(Vec3 p, BlockPos pos) {
            double dx = Math.max(Math.max(pos.getX() - p.x, 0), p.x - (pos.getX() + 1));
            double dy = Math.max(Math.max(pos.getY() - p.y, 0), p.y - (pos.getY() + 1));
            double dz = Math.max(Math.max(pos.getZ() - p.z, 0), p.z - (pos.getZ() + 1));
            return Math.sqrt(dx * dx + dy * dy + dz * dz);
        }

        static double distance(float range, int offset) {
            return Float.isNaN(range) ? Double.NaN : Math.max(range + offset, ARM_DISTANCE);
        }

        static double crossing(double d0, double d1, double f) {
            if (Double.isNaN(f) || d0 >= f || d1 < f) return Double.NaN;
            return d1 == d0 ? 1.0 : (f - d0) / (d1 - d0);
        }

        static double distance(Vec3 target, Vec3 start, int offset) {
            if (target == null) return Double.NaN;
            return Math.max(Math.hypot(target.x - start.x, target.z - start.z) + offset, ARM_DISTANCE);
        }

        static int clamp(int offset) {
            return Math.max(-OFFSET_MAX, Math.min(OFFSET_MAX, offset));
        }

        static int defaultOffset(boolean entity) {
            return entity ? OFFSET_ENTITY : OFFSET_BLOCK;
        }

        static double noisy(double distance, double unit) {
            return Math.max(0.0, distance + (unit * 2.0 - 1.0) * NOISE);
        }

        static double horizontal(Vec3 from, Vec3 to) {
            return Math.hypot(to.x - from.x, to.z - from.z);
        }

        record Aim(Vec3 direction, Vec3 muzzle, double horizontal, double elevation, boolean reachable) {
        }

        static Vec3 muzzle(Vec3 eye, Vec3 look) {
            Vec3 f = look.normalize();
            double h = Math.hypot(f.x, f.z);
            Vec3 right = h < 1e-6 ? new Vec3(-1, 0, 0) : new Vec3(-f.z / h, 0, f.x / h);
            Vec3 up = right.cross(f);
            return eye.add(f.scale(FORWARD)).add(up.scale(-DOWN));
        }

        static Aim solve(Vec3 eye, Vec3 look, Vec3 target) {
            Vec3 dir = look.normalize();
            Vec3 muzzle = muzzle(eye, dir);
            Gl54Ballistics.Holdover h = new Gl54Ballistics.Holdover(0, true);
            for (int i = 0; i < 4; i++) {
                Vec3 d = target.subtract(muzzle);
                double flat = Math.hypot(d.x, d.z);
                if (flat < 1e-3) {
                    return new Aim(new Vec3(0, d.y >= 0 ? 1 : -1, 0), muzzle, flat, d.y >= 0 ? Math.PI / 2 : -Math.PI / 2, true);
                }
                h = Gl54Ballistics.elevation(flat, d.y);
                double c = Math.cos(h.angle()), s = Math.sin(h.angle());
                dir = new Vec3(d.x / flat * c, s, d.z / flat * c);
                muzzle = muzzle(eye, dir);
            }
            Vec3 d = target.subtract(muzzle);
            return new Aim(dir, muzzle, Math.hypot(d.x, d.z), h.angle(), h.reachable());
        }
    }

    static void same(double a, double b, String at) {
        assertEquals(Double.doubleToRawLongBits(a), Double.doubleToRawLongBits(b), at + ": " + a + " vs " + b);
    }

    static void same(float a, float b, String at) {
        assertEquals(Float.floatToRawIntBits(a), Float.floatToRawIntBits(b), at + ": " + a + " vs " + b);
    }

    static void same(Vec3 a, Vec3 b, String at) {
        same(a.x, b.x, at + " x");
        same(a.y, b.y, at + " y");
        same(a.z, b.z, at + " z");
    }

    // a double from a few scales, with the edges the code branches on
    static double any(SplittableRandom r, double scale) {
        return switch (r.nextInt(12)) {
            case 0 -> 0.0;
            case 1 -> -0.0;
            case 2 -> 3.0;
            case 3 -> r.nextInt(9) - 4;
            default -> (r.nextDouble() * 2 - 1) * scale;
        };
    }

    @Test
    void theBlastAndTheArmingAsBefore() {
        for (int i = -400; i <= 600; i++) {
            double d = i / 100.0;
            same(Old.damageAt(d), Gl54Flight.damageAt(d), "damage " + d);
            same(Old.damageAt(d), Gl54Grenade.damageAt(d), "facade damage " + d);
            same(Old.areaDamageAt(d), Gl54Flight.areaDamageAt(d), "area " + d);
            same(Old.areaDamageAt(d), Gl54Grenade.areaDamageAt(d), "facade area " + d);
            assertEquals(Old.armed(d), Gl54Flight.armed(d), "armed " + d);
            assertEquals(Old.armed(d), Gl54Grenade.armed(d), "facade armed " + d);
        }
        SplittableRandom r = new SplittableRandom(54);
        for (int n = 0; n < N; n++) {
            double d = any(r, 4);
            same(Old.damageAt(d), Gl54Flight.damageAt(d), "damage " + d);
            same(Old.areaDamageAt(d), Gl54Flight.areaDamageAt(d), "area " + d);
            Vec3 p = new Vec3(any(r, 300), any(r, 300), any(r, 300));
            BlockPos pos = new BlockPos((int) Math.floor(p.x) + r.nextInt(9) - 4, (int) Math.floor(p.y) + r.nextInt(9) - 4, (int) Math.floor(p.z) + r.nextInt(9) - 4);
            same(Old.distanceToBlock(p, pos), Gl54Flight.distanceToBlock(p.x, p.y, p.z, pos.getX(), pos.getY(), pos.getZ()), "block " + p + " " + pos);
            same(Old.distanceToBlock(p, pos), Gl54Grenade.distanceToBlock(p, pos), "facade block " + p + " " + pos);
        }
        for (double d : new double[] {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Math.nextDown(3.0), Math.nextUp(3.0)}) {
            same(Old.damageAt(d), Gl54Flight.damageAt(d), "damage " + d);
            assertEquals(Old.armed(d), Gl54Flight.armed(d), "armed " + d);
        }
    }

    @Test
    void theFuseAsBefore() {
        SplittableRandom r = new SplittableRandom(7);
        for (int n = 0; n < N; n++) {
            float range = r.nextInt(10) == 0 ? Float.NaN : (float) any(r, 250);
            int offset = r.nextInt(13) - 6;
            same(Old.distance(range, offset), Gl54Flight.fuse(range, offset), "fuse " + range + " " + offset);
            same(Old.distance(range, offset), Gl54Fuse.distance(range, offset), "facade fuse " + range + " " + offset);
            Vec3 start = new Vec3(any(r, 1000), any(r, 100), any(r, 1000)), target = start.add(any(r, 200), any(r, 50), any(r, 200));
            same(Old.distance(target, start, offset), Gl54Flight.fuse(target.x, target.z, start.x, start.z, offset), "point " + target);
            same(Old.distance(target, start, offset), Gl54Fuse.distance(target, start, offset), "facade point " + target);
            double f = r.nextInt(10) == 0 ? Double.NaN : any(r, 30), d0 = r.nextInt(4) == 0 ? f : any(r, 30), d1 = r.nextInt(5) == 0 ? d0 : r.nextInt(4) == 0 ? f : d0 + any(r, 6);
            same(Old.crossing(d0, d1, f), Gl54Flight.crossing(d0, d1, f), "crossing " + d0 + " " + d1 + " " + f);
            same(Old.crossing(d0, d1, f), Gl54Fuse.crossing(d0, d1, f), "facade crossing " + d0 + " " + d1 + " " + f);
        }
        same(Old.distance(null, Vec3.ZERO, 1), Gl54Fuse.distance(null, Vec3.ZERO, 1), "no point");
    }

    @Test
    void theRangefinderAsBefore() {
        for (int o = -10; o <= 10; o++) {
            assertEquals(Old.clamp(o), Gl54Flight.clamp(o));
            assertEquals(Old.clamp(o), Gl54Range.clamp(o));
        }
        for (int o : new int[] {Integer.MIN_VALUE, Integer.MAX_VALUE}) assertEquals(Old.clamp(o), Gl54Range.clamp(o));
        for (boolean e : new boolean[] {false, true}) {
            assertEquals(Old.defaultOffset(e), Gl54Flight.defaultOffset(e));
            assertEquals(Old.defaultOffset(e), Gl54Range.defaultOffset(e));
        }
        SplittableRandom r = new SplittableRandom(200);
        for (int n = 0; n < N; n++) {
            double d = any(r, 220), u = r.nextInt(8) == 0 ? r.nextInt(2) : r.nextDouble();
            same(Old.noisy(d, u), Gl54Flight.noisy(d, u), "noisy " + d + " " + u);
            same(Old.noisy(d, u), Gl54Range.noisy(d, u), "facade noisy " + d + " " + u);
            Vec3 a = new Vec3(any(r, 1000), any(r, 100), any(r, 1000)), b = new Vec3(any(r, 1000), any(r, 100), any(r, 1000));
            same(Old.horizontal(a, b), Gl54Flight.horizontal(a.x, a.z, b.x, b.z), "horizontal");
            same(Old.horizontal(a, b), Gl54Range.horizontal(a, b), "facade horizontal");
        }
    }

    @Test
    void theAimAsBefore() {
        SplittableRandom r = new SplittableRandom(1);
        int straight = 0, unreachable = 0;
        for (int n = 0; n < N; n++) {
            Vec3 eye = new Vec3(any(r, 3000), any(r, 200), any(r, 3000));
            Vec3 look = switch (r.nextInt(20)) {
                case 0 -> Vec3.ZERO;
                case 1 -> new Vec3(0, r.nextBoolean() ? 1 : -1, 0);
                case 2 -> new Vec3(1e-7, 1e-7, 0);
                default -> new Vec3(any(r, 1), any(r, 1), any(r, 1));
            };
            Vec3 target = switch (r.nextInt(25)) {
                case 0 -> eye.add(0, any(r, 30), 0);
                case 1 -> eye.add(r.nextDouble() * 1e-3, any(r, 30), r.nextDouble() * 1e-3);
                case 2 -> eye.add(any(r, 400), any(r, 100), any(r, 400));
                default -> eye.add(any(r, 120), any(r, 30), any(r, 120));
            };
            Old.Aim o = aimSame(eye, look, target, n + " " + eye + " " + look + " " + target);
            if (Math.abs(o.elevation()) == Math.PI / 2) straight++;
            if (!o.reachable()) unreachable++;
        }
        // the cases are there (about 1 % straight up or down, a few % out of reach)
        assertTrue(straight > N / 200, "straight " + straight);
        assertTrue(unreachable > N / 100, "unreachable " + unreachable);
    }

    // the old and the new aim on one point, the facade too; the old answer
    static Old.Aim aimSame(Vec3 eye, Vec3 look, Vec3 target, String at) {
            same(Old.muzzle(eye, look), Gl54Aim.muzzle(eye, look), "muzzle " + at);
            Old.Aim o = Old.solve(eye, look, target);
            Gl54AimMath.Aim a = Gl54AimMath.solve(eye.x, eye.y, eye.z, look.x, look.y, look.z, target.x, target.y, target.z);
            same(o.direction(), new Vec3(a.dx(), a.dy(), a.dz()), "dir " + at);
            same(o.muzzle(), new Vec3(a.mx(), a.my(), a.mz()), "muzzle " + at);
            same(o.horizontal(), a.horizontal(), "flat " + at);
            same(o.elevation(), a.elevation(), "angle " + at);
            assertEquals(o.reachable(), a.reachable(), "reach " + at);
            Gl54Aim.Aim f = Gl54Aim.solve(eye, look, target);
            same(o.direction(), f.direction(), "facade dir " + at);
            same(o.muzzle(), f.muzzle(), "facade muzzle " + at);
            same(o.horizontal(), f.horizontal(), "facade flat " + at);
            same(o.elevation(), f.elevation(), "facade angle " + at);
            assertEquals(o.reachable(), f.reachable(), "facade reach " + at);
            return o;
    }

    // the edges the random points do not hit: each one a single point where one bound decides
    @Test
    void theAimAtItsEdges() {
        // a look between 1.0E-5F and 1.0E-5 long: the version normalises it (its bound is the float), it is not zero
        double shortest = (double) 1.0E-5F;
        Vec3 look = new Vec3(0, 0, (shortest + 1e-5) / 2);
        assertTrue(look.length() >= shortest && look.length() < 1e-5);
        assertTrue(look.normalize().z == 1.0, "normalised, not zero");
        aimSame(new Vec3(3, 70, -8), look, new Vec3(40, 75, 30), "short look");
        // a look almost straight up, its horizontal part between 1e-6 and 1e-5: the right hand is still taken from it
        for (double h : new double[] {2e-6, 5e-6, 9e-6}) {
            Vec3 up = new Vec3(h, 1, 0);
            aimSame(new Vec3(3, 70, -8), up, new Vec3(3.5, 90, -8), "steep look " + h);
            Vec3 m = Old.muzzle(new Vec3(3, 70, -8), up);
            // right hand (0, 0, 1), up (-1, h, 0): the muzzle goes DOWN along +x (with the fallback right (-1, 0, 0) it would not)
            assertTrue(m.x > 3 + Old.DOWN * 0.99 && m.z == -8.0, "the steep look's own right hand " + h + " " + m);
        }
        // the target exactly 1e-3 to the side of the muzzle (looking along +z the muzzle's x is the eye's): not straight up
        Vec3 eye = new Vec3(0, 70, 0), along = new Vec3(0, 0, 1);
        Vec3 muzzle = Old.muzzle(eye, along);
        assertEquals(0.0, muzzle.x);
        Old.Aim o = aimSame(eye, along, new Vec3(1e-3, 80, muzzle.z), "flat 1e-3");
        assertTrue(Math.abs(o.elevation()) != Math.PI / 2, "at flat 1e-3 the aim is solved, not straight up");
    }

    // bytes per call of the aim, old and new, interpreted (-Xint: no escape analysis), as ReflexDraw calls solve every
    // frame: printed for the commit message; the facade may not allocate more than the old code
    @Test
    void theAimsAllocations() throws Exception {
        String java = ProcessHandle.current().info().command().orElseThrow();
        Process pr = new ProcessBuilder(java, "-Xint", "-cp", System.getProperty("java.class.path"), Alloc.class.getName())
                .redirectErrorStream(true).start();
        String out = new String(pr.getInputStream().readAllBytes());
        assertEquals(0, pr.waitFor(), out);
        System.out.println("Gl54FlightSameTest: bytes per call interpreted: " + out.trim().replace('\n', ';'));
        String[] w = out.trim().replace(",", "").split("\\s+");
        // "solve old A facade B core C muzzle old D facade E core F": the facade allocates no more than the old code
        assertTrue(Long.parseLong(w[4]) <= Long.parseLong(w[2]), "solve " + out);
        assertTrue(Long.parseLong(w[11]) <= Long.parseLong(w[9]), "muzzle " + out);
    }

    static final class Alloc {
        static volatile Object sink;

        public static void main(String[] args) {
            for (int round = 0; round < 2; round++) {
                long[] b = new long[6];
                Vec3 eye = new Vec3(3, 70, -8), look = new Vec3(0.3, -0.1, 0.9), target = new Vec3(40, 66, 30);
                int n = 2000;
                b[0] = bytes(() -> { for (int i = 0; i < n; i++) sink = Old.solve(eye, look, target); });
                b[1] = bytes(() -> { for (int i = 0; i < n; i++) sink = Gl54Aim.solve(eye, look, target); });
                b[2] = bytes(() -> { for (int i = 0; i < n; i++) sink = Gl54AimMath.solve(3, 70, -8, 0.3, -0.1, 0.9, 40, 66, 30); });
                b[3] = bytes(() -> { for (int i = 0; i < n; i++) sink = Old.muzzle(eye, look); });
                b[4] = bytes(() -> { for (int i = 0; i < n; i++) sink = Gl54Aim.muzzle(eye, look); });
                b[5] = bytes(() -> { for (int i = 0; i < n; i++) sink = Gl54AimMath.muzzle(3, 70, -8, 0.3, -0.1, 0.9); });
                if (round == 1)
                    System.out.printf("solve old %d facade %d core %d, muzzle old %d facade %d core %d%n",
                            b[0] / n, b[1] / n, b[2] / n, b[3] / n, b[4] / n, b[5] / n);
            }
        }

        static long bytes(Runnable r) {
            com.sun.management.ThreadMXBean t = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
            long id = Thread.currentThread().threadId(), a = t.getThreadAllocatedBytes(id);
            r.run();
            return t.getThreadAllocatedBytes(id) - a;
        }
    }

    @Test
    void theConstantsAreTheOld() {
        same(Old.RADIUS, Gl54Grenade.RADIUS, "radius");
        same(Old.BASE_DAMAGE, Gl54Grenade.BASE_DAMAGE, "damage");
        same(Old.AREA_SHARE, Gl54Grenade.AREA_SHARE, "share");
        same(Old.DUD_DAMAGE, Gl54Grenade.DUD_DAMAGE, "dud");
        same(Old.ARM_DISTANCE, Gl54Grenade.ARM_DISTANCE, "arm");
        same(Old.REACH, Gl54Range.REACH, "reach");
        same(Old.NOISE, Gl54Range.NOISE, "noise");
        assertEquals(Old.OFFSET_MAX, Gl54Range.OFFSET_MAX);
        assertEquals(Old.OFFSET_BLOCK, Gl54Range.OFFSET_BLOCK);
        assertEquals(Old.OFFSET_ENTITY, Gl54Range.OFFSET_ENTITY);
        same(Old.FORWARD, Gl54Aim.FORWARD, "forward");
        same(Old.DOWN, Gl54Aim.DOWN, "down");
    }
}
