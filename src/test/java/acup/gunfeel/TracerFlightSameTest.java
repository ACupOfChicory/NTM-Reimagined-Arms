package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

import org.junit.jupiter.api.Test;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

// B3: Tracers' flight arithmetic as it was (3dedbd3, word for word on the game's Vec3) against core's TracerFlight,
// doubles by raw bits, a NaN as NaN
class TracerFlightSameTest {
    // 3dedbd3's Tracers, the pieces that went to core
    static final class Old {
        static double speed(Vec3 v) {
            return Math.max(v.length(), 1e-3);
        }

        // Tracers.tested, s.start, s.v, s.g, s.eye
        static Vec3 tested(Vec3 start, Vec3 v, float g, Vec3 eye, double t) {
            Vec3 p = start.add(v.x * t, v.y * t - 0.5 * g * t * t, v.z * t);
            if (eye == null || t >= 1.0) return p;
            Vec3 one = start.add(v.x, v.y - 0.5 * g, v.z);
            return eye.add(one.subtract(eye).scale(t));
        }

        // Tracers.fly, the step being flyStep
        static void fly(Piece s, double t) {
            for (int i = 0; i < 64 && Double.isNaN(s.end) && s.checked < t; i++) {
                double before = s.checked;
                try {
                    s.step(Math.min(t, Math.floor(s.checked + 1e-9) + 1));
                } finally {
                    s.finallies++;
                }
                if (s.checked <= before) break;
            }
        }

        // flyStep's first lines
        static double stepTo(double t, double confirmedEnd, boolean traceOn) {
            if (traceOn) t = Double.isNaN(confirmedEnd) ? Math.floor(t) : Math.min(Math.floor(t), Math.ceil(confirmedEnd));
            else if(!Double.isNaN(confirmedEnd))t=Math.min(t,confirmedEnd);
            return t;
        }

        static int tick(double checked) {
            return (int) Math.floor(checked + 1e-9);
        }

        static double endByEntity(double checked, double t, double hitEntity, double len) {
            return checked + (t - checked) * hitEntity / len;
        }

        static Vec3 stopByEntity(Vec3 ra, Vec3 dir, double hitEntity, double len) {
            return ra.add(dir.scale(hitEntity / len));
        }

        static double endByBlock(double checked, double t, double reach, double len) {
            return checked + (t - checked) * (len > 1e-6 ? reach / len : 0.0);
        }

        static double hitTime(double born, double rootBorn, double checked, double t, double d, double len) {
            return born - rootBorn + checked + (t - checked) * d / len;
        }

        static Vec3 vel(Vec3 v, float g, double end) {
            return new Vec3(v.x, v.y - g * end, v.z);
        }

        // the bounce: out, left and the water's q on it (wp: fAt there, or NaN for no water path)
        static Vec3 bounce(Direction.Axis ax, Vec3 vel, double q) {
            Vec3 out = new Vec3(ax == Direction.Axis.X ? -vel.x : vel.x, ax == Direction.Axis.Y ? -vel.y : vel.y, ax == Direction.Axis.Z ? -vel.z : vel.z);
            return out.scale(q);
        }

        static long left(long lifeTicks, double end) {
            return (long) Math.max(0.0, lifeTicks - end);
        }

        static double q(boolean wp, double waterF, double fAt) {
            return wp && waterF > 0 ? fAt / waterF : 1;
        }

        static float damage(float damage, double q) {
            return damage * (float) (q * q);
        }

        static float waterK(double fAt, double waterF) {
            double q = fAt / waterF;
            return (float) (q * q);
        }

        // waterNext's arithmetic (skip: its f and direction, else r.f)
        static Object[] waterNext(Vec3 v, float g, int k, long lifeTicks, double waterF, float damage, boolean skip, double skipF, Vec3 skipDir, double rf) {
            double at = k + 1;
            long left = (long) Math.max(0.0, lifeTicks - at);
            if (left <= 0) return new Object[] {left};
            double f = skip ? skipF : rf, ratio = f / waterF;
            Vec3 vel = new Vec3(v.x, v.y - g * at, v.z);
            Vec3 nv = skip ? skipDir.scale(vel.length() * ratio) : vel.scale(ratio);
            return new Object[] {left, f, nv, damage * (float) (ratio * ratio)};
        }

        // stop(): the piece's stop and end
        static double[] stop(double age, double born, double rootBorn, double checked) {
            double confirmedEnd = Math.max(0, age - (born - rootBorn));
            double end = checked >= confirmedEnd ? confirmedEnd : Double.NaN;
            return new double[] {confirmedEnd, end};
        }

        static boolean past(Vec3 p, Vec3 point, Vec3 v) {
            return p.subtract(point).dot(v) > 1e-5;
        }

        // Shot.stopFrom's last line
        static double endFrom(double checked, double confirmedEnd, double end) {
            if (checked >= confirmedEnd) end = confirmedEnd;
            return end;
        }

        static Vec3 muzzle(Vec3 muzzle, Vec3 start) {
            Vec3 o = muzzle.subtract(start);
            if (o.lengthSqr() > 9.0) o = Vec3.ZERO;
            return o;
        }
    }

    // a piece whose step is a script drawn from a seed: it moves checked to t, a little short, not at all, sets end,
    // or throws; every call written down
    static class Piece implements TracerFlight.Flown<List<Double>> {
        double checked, end = Double.NaN;
        int finallies;
        final SplittableRandom r;
        final List<Double> calls = new ArrayList<>();

        final int odds;

        // odds: one in it steps does something else than move to t (20; 400 for runs that reach the limit)
        Piece(long seed, double checked, int odds) {
            this.odds = odds;
            r = new SplittableRandom(seed);
            this.checked = checked;
        }

        @Override
        public double checked() {
            return checked;
        }

        @Override
        public double end() {
            return end;
        }

        void step(double t) {
            calls.add(t);
            int k = r.nextInt(odds);
            if (k == 0) return; // no move: the loop stops
            if (k == 1) end = t * 0.5;
            if (k == 2) checked = t - 1e-12;
            else if (k == 3) throw new IllegalStateException("step");
            else checked = t;
        }

        @Override
        public void step(List<Double> c, double t) {
            try {
                step(t);
            } finally {
                finallies++;
            }
        }
    }

    final SplittableRandom r = new SplittableRandom(0x6B3);
    int checks;

    static void same(double a, double b, String what) {
        assertEquals(Double.doubleToLongBits(a), Double.doubleToLongBits(b), () -> what + ": " + a + " / " + b);
    }

    void same(Vec3 a, double[] b, String what) {
        same(a.x, b[0], what + " x");
        same(a.y, b[1], what + " y");
        same(a.z, b[2], what + " z");
        checks++;
    }

    double d(double lo, double hi) {
        return lo + r.nextDouble() * (hi - lo);
    }

    // a number for a time: whole ticks and a hair either side, 0, ±0, small, NaN, ordinary
    double time() {
        switch (r.nextInt(9)) {
            case 0: return r.nextInt(40);
            case 1: return r.nextInt(40) + 1e-9 * (r.nextBoolean() ? 1 : -1);
            case 2: return Math.nextUp((double) r.nextInt(40));
            case 3: return Math.nextDown((double) r.nextInt(1, 40));
            case 4: return r.nextBoolean() ? 0.0 : -0.0;
            case 5: return r.nextInt(40) - 1e-9 + Math.ulp(1.0) * r.nextInt(-2, 3);
            case 6: return Double.NaN;
            case 7: return d(0, 1e-3);
            default: return d(0, 40);
        }
    }

    double num() {
        switch (r.nextInt(12)) {
            case 0: return 0.0;
            case 1: return -0.0;
            case 2: return Double.NaN;
            case 3: return d(-1e-6, 1e-6);
            case 4: return d(-1e6, 1e6);
            default: return d(-20, 20);
        }
    }

    Vec3 vec() {
        return new Vec3(num(), num(), num());
    }

    int traceOn, traceOff, limit, stopped, threw, ended, stepsWhole, ticks;

    @Test
    void flightAsBefore() {
        double[] o = new double[3];
        for (int run = 0; run < 20000; run++) {
            // the step loop, with its 64 limit: t far ahead (up to 200 ticks), checked from a time
            long seed = r.nextLong();
            double c0 = time(), t = r.nextInt(4) == 0 ? d(64, 200) : time();
            if (Double.isNaN(c0)) c0 = 0;
            int odds = r.nextInt(3) == 0 ? 400 : 20;
            Piece a = new Piece(seed, c0, odds), b = new Piece(seed, c0, odds);
            RuntimeException ea = null, eb = null;
            try {
                Old.fly(a, t);
            } catch (IllegalStateException e) {
                ea = e;
            }
            try {
                TracerFlight.fly(b, null, t);
            } catch (IllegalStateException e) {
                eb = e;
            }
            assertEquals(ea == null, eb == null, "throws");
            if (ea != null) threw++;
            assertEquals(a.calls.size(), b.calls.size(), "steps");
            for (int i = 0; i < a.calls.size(); i++) same(a.calls.get(i), b.calls.get(i), "step " + i);
            same(a.checked, b.checked, "checked");
            same(a.end, b.end, "end");
            assertEquals(a.finallies, b.finallies, "finally");
            if (a.calls.size() == 64) limit++;
            if (!Double.isNaN(a.end)) ended++;
            if (a.calls.size() > 1) stepsWhole++;
            checks++;

            // the step's clamp, Trace on and off
            double ce = r.nextInt(3) == 0 ? Double.NaN : time(), tt = time();
            boolean on = r.nextBoolean();
            if (on) traceOn++;
            else traceOff++;
            same(Old.stepTo(tt, ce, on), TracerFlight.stepTo(tt, ce, on), "stepTo");
            int tk = Old.tick(c0);
            assertEquals(tk, TracerFlight.tick(c0), "tick");
            if (c0 != Math.floor(c0) && Math.abs(c0 - Math.rint(c0)) < 2e-9) ticks++;

            // the path
            Vec3 start = vec(), v = vec(), eye = r.nextBoolean() ? null : vec();
            float g = r.nextInt(5) == 0 ? 0F : (float) d(0, 0.1);
            double pt = r.nextInt(3) == 0 ? (r.nextBoolean() ? 1.0 : Math.nextDown(1.0)) : time();
            TracerFlight.tested(start.x, start.y, start.z, v.x, v.y, v.z, g, eye != null, eye == null ? 0 : eye.x, eye == null ? 0 : eye.y,
                    eye == null ? 0 : eye.z, pt, o);
            same(Old.tested(start, v, g, eye, pt), o, "tested");
            same(Old.speed(v), TracerFlight.speed(v.x, v.y, v.z), "speed");

            // where a step stops
            double checked = time(), st = time(), dd = num(), len = r.nextInt(4) == 0 ? (r.nextBoolean() ? 1e-6 : Math.nextUp(1e-6)) : Math.abs(num());
            same(Old.endByEntity(checked, st, dd, len), TracerFlight.endByEntity(checked, st, dd, len), "end by entity");
            same(Old.endByBlock(checked, st, dd, len), TracerFlight.endByBlock(checked, st, dd, len), "end by block");
            double born = time(), root = time();
            same(Old.hitTime(born, root, checked, st, dd, len), TracerFlight.hitTime(born, root, checked, st, dd, len), "hit time");
            Vec3 ra = vec(), dir = vec();
            TracerFlight.along(ra.x, ra.y, ra.z, dir.x, dir.y, dir.z, dd / len, o);
            same(Old.stopByEntity(ra, dir, dd, len), o, "stop point");
            Vec3 vel = Old.vel(v, g, st);
            same(vel.y, TracerFlight.vy(v.y, g, st), "vy");

            // the bounce
            Direction.Axis ax = Direction.Axis.values()[r.nextInt(3)];
            boolean wp = r.nextBoolean();
            double waterF = r.nextInt(4) == 0 ? 0 : d(0, 1), fAt = r.nextInt(5) == 0 ? waterF : d(0, 1);
            double q = Old.q(wp, waterF, fAt), nq = wp && waterF > 0 ? TracerFlight.ratio(fAt, waterF) : 1;
            same(q, nq, "q");
            TracerFlight.bounce(ax.ordinal(), vel.x, vel.y, vel.z, nq, o);
            same(Old.bounce(ax, vel, q), o, "bounce");
            long life = r.nextInt(5) == 0 ? 0 : r.nextInt(400);
            assertEquals(Old.left(life, st), TracerFlight.left(life, st), "left");
            float dmg = (float) d(0, 40);
            assertEquals(Float.floatToIntBits(Old.damage(dmg, q)), Float.floatToIntBits(dmg * TracerFlight.k(q)), "damage");
            assertEquals(Float.floatToIntBits(Old.waterK(fAt, waterF)), Float.floatToIntBits(TracerFlight.k(TracerFlight.ratio(fAt, waterF))), "waterK");
            same(1e-4, TracerFlight.BOUNCED_CHECKED, "bounced checked");

            // after water
            int k = r.nextInt(-1, 40);
            boolean skip = r.nextBoolean();
            double skipF = d(0, 1), rf = r.nextInt(5) == 0 ? waterF : d(0, 1);
            Vec3 sd = vec();
            Object[] w = Old.waterNext(v, g, k, life, waterF, dmg, skip, skipF, sd, rf);
            double at = k + 1;
            long nl = TracerFlight.left(life, at);
            assertEquals((long) w[0], nl, "water left");
            if (nl > 0) {
                double f = skip ? skipF : rf, ratio = TracerFlight.ratio(f, waterF);
                same((double) w[1], f, "water f");
                TracerFlight.afterWater(v.x, v.y, v.z, g, at, skip, sd.x, sd.y, sd.z, ratio, o);
                same((Vec3) w[2], o, "water v");
                assertEquals(Float.floatToIntBits((float) w[3]), Float.floatToIntBits(dmg * TracerFlight.k(ratio)), "water damage");
            }

            // the server's stop
            double age = time(), pb = time(), pr = r.nextBoolean() ? pb : time();
            double[] os = Old.stop(age, pb, pr, checked);
            double nc = TracerFlight.confirmedEnd(age, pb, pr);
            same(os[0], nc, "confirmedEnd");
            same(os[1], TracerFlight.endAtStop(checked, nc), "end at stop");
            if (!Double.isNaN(os[1])) stopped++;
            double e0 = r.nextBoolean() ? Double.NaN : time();
            same(Old.endFrom(checked, nc, e0), TracerFlight.endFrom(checked, nc, e0), "end from");
            Vec3 p = vec(), sp = r.nextInt(4) == 0 ? p.add(v.scale(r.nextBoolean() ? 1e-5 : d(-1e-4, 1e-4))) : vec();
            Vec3 pv = v;
            int pc = r.nextInt(4);
            if (pc == 0) {
                // exactly 1e-5 along an axis
                int a3 = r.nextInt(3);
                p = new Vec3(a3 == 0 ? 1e-5 : 0, a3 == 1 ? 1e-5 : 0, a3 == 2 ? 1e-5 : 0);
                sp = Vec3.ZERO;
                pv = new Vec3(a3 == 0 ? 1 : 0, a3 == 1 ? 1 : 0, a3 == 2 ? 1 : 0);
                pastEdge++;
            } else if (pc == 1) {
                // three terms summing to within ulps of 1e-5: their order decides
                p = new Vec3(d(-2, 2), d(-2, 2), d(-2, 2));
                sp = new Vec3(d(-2, 2), d(-2, 2), d(-2, 2));
                Vec3 pw = new Vec3(d(-1, 1), d(-1, 1), d(-1, 1));
                double dt = p.subtract(sp).dot(pw);
                if (Math.abs(dt) > 1e-3) {
                    pv = pw.scale(1e-5 / dt);
                    pastNear++;
                }
            }
            v = pv;
            assertEquals(Old.past(p, sp, v), TracerFlight.past(p.x, p.y, p.z, sp.x, sp.y, sp.z, v.x, v.y, v.z), "past");
            if (Old.past(p, sp, v)) pastN++;
            if (pc == 1 && Old.past(p, sp, v) != (p.x - sp.x) * v.x + ((p.y - sp.y) * v.y + (p.z - sp.z) * v.z) > 1e-5) pastOrder++;

            // the muzzle
            if (r.nextInt(3) == 0) {
                // the offset's length within ulps of 3: the squares' order decides
                Vec3 u = new Vec3(d(-1, 1), d(-1, 1), d(-1, 1));
                if (u.lengthSqr() > 1e-2) {
                    Vec3 off3 = u.scale(3 / u.length());
                    Vec3 mo = Old.muzzle(start.add(off3), start), mn = start.add(off3).subtract(start);
                    Vec3 nn = TracerFlight.farMuzzle(mn.x, mn.y, mn.z) ? Vec3.ZERO : mn;
                    same(mo, new double[] {nn.x, nn.y, nn.z}, "muzzle at 3");
                    muzzle3++;
                }
            }
            // the stop point with signed zeros (ra and dir of ±0, k ±1)
            if (r.nextInt(4) == 0) {
                Vec3 zr = new Vec3(z(), z(), z()), zd = new Vec3(z(), z(), z());
                double zl = 1.0, zk = r.nextBoolean() ? 1.0 : -1.0;
                TracerFlight.along(zr.x, zr.y, zr.z, zd.x, zd.y, zd.z, zk / zl, o);
                same(Old.stopByEntity(zr, zd, zk, zl), o, "stop point at zeros");
                zeros++;
            }
            Vec3 m = r.nextInt(3) == 0 ? start.add(new Vec3(3, 0, 0).scale(r.nextBoolean() ? 1 : Math.nextUp(1.0))) : start.add(vec().scale(0.2));
            Vec3 om = Old.muzzle(m, start), off = m.subtract(start);
            Vec3 nm = TracerFlight.farMuzzle(off.x, off.y, off.z) ? Vec3.ZERO : off;
            same(om, new double[] {nm.x, nm.y, nm.z}, "muzzle");
            if (om == Vec3.ZERO) far++;
        }
        System.out.println("TracerFlightSameTest: " + checks + " checks; fly: 64-step limit " + limit + ", ended " + ended + ", threw " + threw
                + ", more than one step " + stepsWhole + "; stepTo trace on " + traceOn + ", off " + traceOff + "; tick at a hair from whole "
                + ticks + "; stopped at once " + stopped + ", past " + pastN + " (exactly 1e-5 " + pastEdge + ", within ulps " + pastNear
                + ", its order deciding " + pastOrder + "), far muzzle " + far + ", at 3 " + muzzle3 + "; stop points at ±0 " + zeros);
        assertTrue(limit > 100 && ended > 100 && threw > 100 && traceOn > 1000 && traceOff > 1000 && ticks > 100 && stopped > 100
                && pastN > 100 && far > 100 && pastEdge > 1000 && pastOrder > 20 && muzzle3 > 1000 && zeros > 1000, "coverage");
    }

    // a piece for the byte count: every step moves to t, nothing written down
    static final class Quiet implements TracerFlight.Flown<Object> {
        double checked, end = Double.NaN;

        @Override
        public double checked() {
            return checked;
        }

        @Override
        public double end() {
            return end;
        }

        @Override
        public void step(Object c, double t) {
            checked = t;
        }
    }

    // Old.fly's piece for the byte count, as Quiet
    static final class QuietOld extends Piece {
        QuietOld() {
            super(0, 0, 1);
        }

        @Override
        void step(double t) {
            checked = t;
        }
    }

    @Test
    void allocatesNoMore() throws Exception {
        String java = ProcessHandle.current().info().command().orElseThrow();
        Process pr = new ProcessBuilder(java, "-Xint", "-cp", System.getProperty("java.class.path"), Alloc.class.getName())
                .redirectErrorStream(true).start();
        String out = new String(pr.getInputStream().readAllBytes());
        assertEquals(0, pr.waitFor(), out);
        String[] line = out.trim().split("\n");
        String[] old = line[line.length - 2].split(" "), now = line[line.length - 1].split(" ");
        System.out.println("TracerFlightSameTest: bytes for 1000 calls each interpreted (fly, tested, tested from the eyes, stop point, "
                + "bounce, after water, after a skip, past): old " + String.join(" ", old) + ", new " + String.join(" ", now));
        for (int i = 0; i < old.length; i++) assertTrue(Long.parseLong(now[i]) <= Long.parseLong(old[i]), "stage " + i + ": " + old[i] + " -> " + now[i]);
    }

    static final class Alloc {
        public static void main(String[] args) {
            TracerFlightSameTest x = new TracerFlightSameTest();
            x.stages(0);
            x.stages(1);
            System.out.println(x.stages(0));
            System.out.println(x.stages(1));
        }
    }

    private static volatile Object sink;
    private static final double[] VEC = new double[3];

    // side 0: 3dedbd3's code; 1: Tracers' now (TracerFlight into its scratch, read into a Vec3)
    String stages(int side) {
        var bean = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
        long tid = Thread.currentThread().getId();
        int m = 1000;
        StringBuilder out = new StringBuilder();
        Vec3 start = new Vec3(1, 2, 3), v = new Vec3(4, 0.5, -3), eye = new Vec3(1, 2.1, 3), dir = new Vec3(0.3, -0.2, 0.9);
        Vec3d skip = new Vec3d(0.6, 0.0, 0.8);
        QuietOld[] po = new QuietOld[m];
        Quiet[] pn = new Quiet[m];
        for (int i = 0; i < m; i++) {
            po[i] = new QuietOld();
            pn[i] = new Quiet();
        }
        for (int stage = 0; stage < 8; stage++) {
            long b0 = bean.getThreadAllocatedBytes(tid);
            double acc = 0;
            for (int i = 0; i < m; i++) {
                double t = 0.5 + i * 0.01;
                switch (stage) {
                    case 0 -> {
                        if (side == 0) Old.fly(po[i], 3.5);
                        else TracerFlight.fly(pn[i], null, 3.5);
                    }
                    case 1, 2 -> {
                        Vec3 e = stage == 2 ? eye : null;
                        if (side == 0) sink = Old.tested(start, v, 0.05F, e, stage == 2 ? 0.5 : t + 1);
                        else {
                            TracerFlight.tested(start.x, start.y, start.z, v.x, v.y, v.z, 0.05F, e != null, e == null ? 0 : e.x, e == null ? 0 : e.y,
                                    e == null ? 0 : e.z, stage == 2 ? 0.5 : t + 1, VEC);
                            sink = new Vec3(VEC[0], VEC[1], VEC[2]);
                        }
                    }
                    case 3 -> {
                        if (side == 0) sink = Old.stopByEntity(start, dir, t, 2.0);
                        else {
                            TracerFlight.along(start.x, start.y, start.z, dir.x, dir.y, dir.z, t / 2.0, VEC);
                            sink = new Vec3(VEC[0], VEC[1], VEC[2]);
                        }
                    }
                    case 4 -> {
                        if (side == 0) sink = Old.bounce(Direction.Axis.Y, v, t);
                        else {
                            TracerFlight.bounce(Direction.Axis.Y.ordinal(), v.x, v.y, v.z, t, VEC);
                            sink = new Vec3(VEC[0], VEC[1], VEC[2]);
                        }
                    }
                    case 5, 6 -> {
                        boolean sk = stage == 6;
                        if (side == 0) {
                            // Old.waterNext's own result array aside: its Vec3s as waterNext made them
                            double at = 3, ratio = 0.5;
                            Vec3 vel = new Vec3(v.x, v.y - 0.05F * at, v.z);
                            sink = sk ? Vecs.mc(skip).scale(vel.length() * ratio) : vel.scale(ratio);
                        } else {
                            TracerFlight.afterWater(v.x, v.y, v.z, 0.05F, 3, sk, sk ? skip.x() : 0, sk ? skip.y() : 0, sk ? skip.z() : 0, 0.5, VEC);
                            sink = new Vec3(VEC[0], VEC[1], VEC[2]);
                        }
                    }
                    default -> {
                        boolean b = side == 0 ? Old.past(dir, start, v) : TracerFlight.past(dir.x, dir.y, dir.z, start.x, start.y, start.z, v.x, v.y, v.z);
                        acc += b ? 1 : 0;
                    }
                }
            }
            long b1 = bean.getThreadAllocatedBytes(tid);
            sink = acc;
            out.append(stage == 0 ? "" : " ").append(b1 - b0);
        }
        return out.toString();
    }

    int pastN, far, pastEdge, pastNear, pastOrder, muzzle3, zeros;

    double z() {
        return r.nextBoolean() ? 0.0 : -0.0;
    }
}
