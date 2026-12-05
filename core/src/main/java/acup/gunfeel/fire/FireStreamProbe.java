package acup.gunfeel.fire;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The stand's probe of the stream: the game calls it only under ParticleStandHooks.ON; its sums need no world (the
 * blocks its tongues meet the version's, {@link Capture#obstacles}).
 */
public final class FireStreamProbe {
    public record Position(double x, double y, double z) {
        double distance(Position p) { return Math.sqrt(sq(x - p.x) + sq(y - p.y) + sq(z - p.z)); }
    }
    public record Id(long bullet, int cube, boolean ahead) { }
    public record Cube(Id id, Position position, double speed0, double speed1, double age, int owner) { }
    public record Frame(long number, double time, double dt, Position muzzle, Position axis, double length,
            boolean newBullet, List<Cube> cubes, List<Position> tongues) { }
    public record Metrics(long shared, long teleports, double gap, double cv, double l1,
            int core, double corePerBlock, double tonguesPerBlock) { }
    public record Summary(int frames, double teleportPercent, double newBulletTeleportPercent,
            double gapMean, double gapP95, double gapMax, double cv, double l1,
            double core, double corePerBlock, double tonguesPerBlock, double dropsPerSecond, double tonguesPerSecond,
            double endLength, double width5, double width10) {
        public String tsv() {
            return String.format(Locale.ROOT, "%d\t%.6f\t%.6f\t%.6f\t%.6f\t%.6f\t%.6f\t%.6f\t%.6f\t%.6f\t%.6f\t%.6f\t%.6f\t%.6f\t%.6f\t%.6f",
                    frames, teleportPercent, newBulletTeleportPercent, gapMean, gapP95, gapMax, cv, l1, core, corePerBlock, tonguesPerBlock,
                    dropsPerSecond, tonguesPerSecond, endLength, width5, width10);
        }
    }
    public static final String HEADER = "scene\tvariant\tframes\tteleport_pct\tnew_bullet_teleport_pct\tmuzzle_mean\tmuzzle_p95\tmuzzle_max\tcv_mean\tl1_mean\tcore_mean\tcore_per_block\ttongues_per_block\tdrops_per_s\ttongues_per_s\tend_length\tcone_sd_5\tcone_sd_10\tcheck\tvalue\tresult";
    public static Capture capture;
    public static final int[] FOLLOW_AT = {5, 10, 20};

    private FireStreamProbe() { }
    private static double sq(double a) { return a * a; }

    /** The density along the axis: bins of a quarter block (up to 8 blocks), whatever the spread across. */
    public static double[] profile(Frame f) {
        double[] bins = new double[Math.max(1, (int) Math.ceil(Math.min(8, f.length) * 4))];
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
            if (c.age <= now.dt + 1e-8) gap = Math.min(gap, c.position.distance(now.muzzle));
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
        private boolean fresh, pendingFresh, inFrame;
        private long emitted, emittedTongues, ended;
        private double endLength;
        // Transverse moments in each drop's birth frame; a sweeping nozzle does not widen its cone artificially.
        private final double[][] widths = new double[2][6];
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
            fresh = pendingFresh;
            pendingFresh = false;
            inFrame = true;
        }
        private void realtime(double firstDt, float clock) {
            long now = System.nanoTime();
            begin(wallTime == 0 ? firstDt : (now - wallTime) / 1e9);
            wallTime = now;
            simulationDt = (float) firstDt;
            simulationClock = clock;
        }
        public void bullet(long id) {
            if (!seen.add(id)) return;
            if (inFrame) fresh = true; else pendingFresh = true;
        }
        public void cube(long id, int j, boolean ahead, double x, double y, double z, double v0, double v1) {
            cubes.add(new Cube(new Id(id, j, ahead), new Position(x, y, z), v0, v1, 0, -1));
        }
        void drop(FireStreamDrops.Drop d) {
            cubes.add(new Cube(new Id(d.id, 0, false), new Position(d.position.x(), d.position.y(), d.position.z()),
                    d.previousSpeed, d.velocity.length(), d.age, d.owner));
            var offset = d.position.subtract(d.origin);
            double along = offset.dot(d.axis);
            var right = new acup.gunfeel.Vec3d(d.axis.z(), 0, -d.axis.x()).normalize();
            var up = right.cross(d.axis);
            for (int i = 0; i < 2; i++) if (Math.abs(along - (i == 0 ? 5 : 10)) <= 0.25) {
                double x = offset.dot(right), y = offset.dot(up);
                double[] w = widths[i];
                w[0]++; w[1] += x; w[2] += y; w[3] += x * x; w[4] += y * y;
            }
        }
        void ended(FireStreamDrops.Drop d) { ended++; endLength += d.position.distanceTo(d.origin); }
        // the bullets against the stream's line near 5, 10 and 20 blocks out: {count, across sum, up sum, |offset| sum}
        private final double[][] follow = new double[3][4];
        void follow(double along, double side, double up) {
            for (int i = 0; i < 3; i++) if (Math.abs(along - FOLLOW_AT[i]) <= 1) {
                double[] f = follow[i];
                f[0]++; f[1] += side; f[2] += up; f[3] += Math.sqrt(side * side + up * up);
            }
        }
        /** The bullets near {@code FOLLOW_AT[i]} blocks out: {count, mean across, mean up, mean distance} from the line. */
        public double[] follow(int i) {
            double[] f = follow[i];
            return f[0] == 0 ? new double[] {0, Double.NaN, Double.NaN, Double.NaN} : new double[] {f[0], f[1] / f[0], f[2] / f[0], f[3] / f[0]};
        }
        public void rates(long drops, long tongues) { emitted += drops; emittedTongues += tongues; }
        private double width(int i) {
            double[] w = widths[i];
            return w[0] == 0 ? Double.NaN : Math.sqrt(Math.max(0, (w[3] + w[4]) / w[0] - sq(w[1] / w[0]) - sq(w[2] / w[0])));
        }
        public void tongue(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float seed) {
            tongue(x, y, z, vx, vy, vz, life, floor, ramp, seed, 1F);
        }
        public void tongue(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float seed, float timeScale) {
            if (tongueSim.spawn(x, y, z, vx, vy, vz, life, floor, ramp, seed, 1F, 0F, 0F)) {
                tongueSim.stream[tongueSim.count - 1] = true;
                tongueSim.timeScale[tongueSim.count - 1] = timeScale;
            }
        }
        public void obstacles(FireCubes.Walls walls) { tongueSim.obstacles = walls; }
        public void end() {
            inFrame = false;
            // the same pure simulation as CpuCubes': the tongues alive counted, not only this frame's births
            tongueSim.step(simulationDt, simulationClock);
            for (int i = 0; i < tongueSim.count; i++) tongues.add(new Position(tongueSim.ax + tongueSim.x[i], tongueSim.ay + tongueSim.y[i], tongueSim.az + tongueSim.z[i]));
            frames.add(new Frame(frames.size(), time, dt, muzzle, axis, length, fresh, List.copyOf(cubes), List.copyOf(tongues)));
        }
        public Summary summary() {
            long shared = 0, teleports = 0, freshShared = 0, freshTeleports = 0;
            double gap = 0, max = 0, cv = 0, l1 = 0, core = 0, inside = 0, tongues = 0;
            List<Double> gaps = new ArrayList<>();
            Frame prev = null;
            for (int i = 0; i < frames.size(); i++) {
                Frame f = frames.get(i);
                Metrics m = measure(prev, f);
                shared += m.shared;
                teleports += m.teleports;
                if (f.newBullet) { freshShared += m.shared; freshTeleports += m.teleports; }
                // At FPS > 180, frames without a birth have no drop younger than a frame.
                // They are excluded from this conditional metric, not counted as zero distance.
                if (Double.isFinite(m.gap)) {
                    gap += m.gap;
                    gaps.add(m.gap);
                    max = Math.max(max, m.gap);
                }
                cv += m.cv;
                l1 += m.l1;
                core += m.core;
                inside += m.corePerBlock;
                tongues += m.tonguesPerBlock;
                prev = f;
            }
            gaps.sort(Double::compare);
            int n = frames.size();
            return new Summary(n, shared == 0 ? 0 : 100.0 * teleports / shared, freshShared == 0 ? 0 : 100.0 * freshTeleports / freshShared,
                    gaps.isEmpty() ? Double.NaN : gap / gaps.size(), gaps.isEmpty() ? Double.NaN : gaps.get((int) Math.ceil(gaps.size() * 0.95) - 1),
                    gaps.isEmpty() ? Double.NaN : max, n == 0 ? 0 : cv / n,
                    n < 2 ? 0 : l1 / (n - 1), n == 0 ? 0 : core / n, n == 0 ? 0 : inside / n, n == 0 ? 0 : tongues / n,
                    time == 0 ? 0 : emitted / time, time == 0 ? 0 : emittedTongues / time, ended == 0 ? Double.NaN : endLength / ended, width(0), width(1));
        }
    }
    public static void begin(double dt, float clock) { if (capture != null) capture.realtime(dt, clock); }
    public static void bullet(long id) { if (capture != null) capture.bullet(id); }
    static void drop(FireStreamDrops.Drop d) { if (capture != null) capture.drop(d); }
    static void ended(FireStreamDrops.Drop d) { if (capture != null) capture.ended(d); }
    static void follow(double along, double side, double up) { if (capture != null) capture.follow(along, side, up); }
    static void rates(long drops, long tongues) { if (capture != null) capture.rates(drops, tongues); }
    public static void end() { if (capture != null) capture.end(); }
    public static void cube(long id, int j, boolean ahead, double x, double y, double z, double v0, double v1) {
        if (capture != null) capture.cube(id, j, ahead, x, y, z, v0, v1);
    }
    public static void tongue(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float seed, float timeScale) {
        if (capture != null) capture.tongue(x, y, z, vx, vy, vz, life, floor, ramp, seed, timeScale);
    }
}
