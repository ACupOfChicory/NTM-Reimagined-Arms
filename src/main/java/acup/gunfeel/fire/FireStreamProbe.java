package acup.gunfeel.fire;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Зонд стенда. Из игры вызывается только под ParticleStandHooks.ON; расчёты не требуют мира. */
public final class FireStreamProbe {
    public record Position(double x, double y, double z) {
        double distance(Position p) { return Math.sqrt(sq(x - p.x) + sq(y - p.y) + sq(z - p.z)); }
    }
    public record Id(long bullet, int cube, boolean ahead) { }
    public record Cube(Id id, Position position, double speed0, double speed1) { }
    public record Frame(long number, double time, double dt, Position muzzle, Position axis, double length,
            boolean newBullet, List<Cube> cubes, List<Position> tongues) { }
    public record Metrics(long shared, long teleports, double gap, double cv, double l1,
            int core, double corePerBlock, double tonguesPerBlock) { }
    public record Summary(int frames, double teleportPercent, double newBulletTeleportPercent,
            double gapMean, double gapP95, double gapMax, double cv, double l1,
            double core, double corePerBlock, double tonguesPerBlock) {
        public String tsv() {
            return String.format(Locale.ROOT, "%d\t%.6f\t%.6f\t%.6f\t%.6f\t%.6f\t%.6f\t%.6f\t%.6f\t%.6f\t%.6f",
                    frames, teleportPercent, newBulletTeleportPercent, gapMean, gapP95, gapMax, cv, l1, core, corePerBlock, tonguesPerBlock);
        }
    }
    public static final String HEADER = "scene\tvariant\tframes\tteleport_pct\tnew_bullet_teleport_pct\tmuzzle_mean\tmuzzle_p95\tmuzzle_max\tcv_mean\tl1_mean\tcore_mean\tcore_per_block\ttongues_per_block";
    public static Capture capture;

    private FireStreamProbe() { }
    private static double sq(double a) { return a * a; }

    /** Плотность вдоль оси: 32 корзины по четверти блока, независимо от поперечного разброса. */
    public static double[] profile(Frame f) {
        double[] bins = new double[32];
        for (Cube c : f.cubes) {
            double on = along(c.position, f);
            int i = (int) Math.floor(on * 4);
            if (i >= 0 && i < bins.length) bins[i]++;
        }
        return bins;
    }
    private static double along(Position p, Frame f) {
        return (p.x - f.muzzle.x) * f.axis.x + (p.y - f.muzzle.y) * f.axis.y + (p.z - f.muzzle.z) * f.axis.z;
    }
    private static boolean inCylinder(Position p, Frame f) {
        double on = along(p, f);
        return on >= 0 && on <= f.length && sq(p.distance(f.muzzle)) - on * on <= 0.25 + 1e-9;
    }
    public static Metrics measure(Frame before, Frame now) {
        long shared = 0, teleports = 0;
        if (before != null && before.number + 1 == now.number) {
            Map<Id, Cube> old = new HashMap<>();
            for (Cube c : before.cubes) old.put(c.id, c);
            for (Cube c : now.cubes) {
                Cube p = old.get(c.id);
                if (p == null) continue;
                shared++;
                double speed = Math.max(Math.max(p.speed0, p.speed1), Math.max(c.speed0, c.speed1));
                if (c.position.distance(p.position) > speed * (now.time - before.time) + 0.05 + 1e-7) teleports++;
            }
        }
        double gap = Double.POSITIVE_INFINITY;
        int inside = 0, tongues = 0;
        for (Cube c : now.cubes) {
            gap = Math.min(gap, c.position.distance(now.muzzle));
            if (inCylinder(c.position, now)) inside++;
        }
        for (Position p : now.tongues) if (inCylinder(p, now)) tongues++;
        double[] bins = profile(now);
        double sum = 0, variance = 0;
        for (double b : bins) sum += b;
        double mean = sum / bins.length;
        for (double b : bins) variance += sq(b - mean);
        double cv = mean == 0 ? 0 : Math.sqrt(variance / bins.length) / mean;
        double l1 = 0;
        if (before != null && before.number + 1 == now.number) {
            double[] old = profile(before);
            double oldSum = 0;
            for (double b : old) oldSum += b;
            for (int i = 0; i < bins.length; i++) l1 += Math.abs((sum == 0 ? 0 : bins[i] / sum) - (oldSum == 0 ? 0 : old[i] / oldSum));
        }
        return new Metrics(shared, teleports, gap, cv, l1, now.cubes.size(), inside / now.length, tongues / now.length);
    }

    public static final class Capture {
        public final List<Frame> frames = new ArrayList<>();
        private final Set<Long> seen = new HashSet<>();
        private final List<Cube> cubes = new ArrayList<>();
        private final List<Position> tongues = new ArrayList<>();
        private final FireCubes tongueSim = new FireCubes(32768);
        private Position muzzle = new Position(0, 0, 0), axis = new Position(0, 0, 1);
        private double length = 8, time, dt;
        private float simulationDt, simulationClock;
        private long wallTime;
        private boolean fresh;
        public void geometry(double x, double y, double z, double vx, double vy, double vz, double length) {
            muzzle = new Position(x, y, z);
            double n = Math.sqrt(vx * vx + vy * vy + vz * vz);
            axis = n < 1e-9 ? new Position(0, 0, 1) : new Position(vx / n, vy / n, vz / n);
            this.length = Math.max(0.001, length);
        }
        public void begin(double dt) {
            this.dt = dt;
            time += dt;
            simulationDt = (float) dt;
            simulationClock = (float) time;
            cubes.clear();
            tongues.clear();
            fresh = false;
        }
        private void realtime(double firstDt, float clock) {
            long now = System.nanoTime();
            begin(wallTime == 0 ? firstDt : (now - wallTime) / 1e9);
            wallTime = now;
            simulationDt = (float) firstDt;
            simulationClock = clock;
        }
        public void bullet(long id) { if (seen.add(id)) fresh = true; }
        public void cube(long id, int j, boolean ahead, double x, double y, double z, double v0, double v1) {
            cubes.add(new Cube(new Id(id, j, ahead), new Position(x, y, z), v0, v1));
        }
        public void tongue(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float seed) {
            tongueSim.spawn(x, y, z, vx, vy, vz, life, floor, ramp, seed, 1F, 0F, 0F);
        }
        public void end() {
            // Та же чистая симуляция, что в CpuCubes: считаем живые языки, а не только рождения этого кадра.
            tongueSim.step(simulationDt, simulationClock);
            for (int i = 0; i < tongueSim.count; i++) tongues.add(new Position(tongueSim.ax + tongueSim.x[i], tongueSim.ay + tongueSim.y[i], tongueSim.az + tongueSim.z[i]));
            frames.add(new Frame(frames.size(), time, dt, muzzle, axis, length, fresh, List.copyOf(cubes), List.copyOf(tongues)));
        }
        public Summary summary() {
            long shared = 0, teleports = 0, freshShared = 0, freshTeleports = 0;
            double gap = 0, max = 0, cv = 0, l1 = 0, core = 0, inside = 0, tongues = 0;
            double[] gaps = new double[frames.size()];
            Frame prev = null;
            for (int i = 0; i < frames.size(); i++) {
                Frame f = frames.get(i);
                Metrics m = measure(prev, f);
                shared += m.shared;
                teleports += m.teleports;
                if (f.newBullet) { freshShared += m.shared; freshTeleports += m.teleports; }
                gap += m.gap;
                gaps[i] = m.gap;
                max = Math.max(max, m.gap);
                cv += m.cv;
                l1 += m.l1;
                core += m.core;
                inside += m.corePerBlock;
                tongues += m.tonguesPerBlock;
                prev = f;
            }
            java.util.Arrays.sort(gaps);
            int n = frames.size();
            return new Summary(n, shared == 0 ? 0 : 100.0 * teleports / shared, freshShared == 0 ? 0 : 100.0 * freshTeleports / freshShared,
                    n == 0 ? 0 : gap / n, n == 0 ? 0 : gaps[(int) Math.ceil(n * 0.95) - 1], max, n == 0 ? 0 : cv / n,
                    n < 2 ? 0 : l1 / (n - 1), n == 0 ? 0 : core / n, n == 0 ? 0 : inside / n, n == 0 ? 0 : tongues / n);
        }
    }
    public static void begin(double dt, float clock) { if (capture != null) capture.realtime(dt, clock); }
    public static void bullet(long id) { if (capture != null) capture.bullet(id); }
    public static void end() { if (capture != null) capture.end(); }
    public static void cube(long id, int j, boolean ahead, double x, double y, double z, double v0, double v1) {
        if (capture != null) capture.cube(id, j, ahead, x, y, z, v0, v1);
    }
    public static void tongue(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float seed) {
        if (capture != null) capture.tongue(x, y, z, vx, vy, vz, life, floor, ramp, seed);
    }
}
