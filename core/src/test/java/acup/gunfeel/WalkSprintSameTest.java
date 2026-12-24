package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sun.management.ThreadMXBean;

/**
 * WalkSprintBase against WalkSprint of main 48a7109 (WalkSprintOld): the walk's and the run's weights, the steps, the
 * frame's poses and the PoseStack's calls, frame by frame on random runs of the player's reads, bit for bit. The new
 * side is 26.2's WalkSprint.apply as it now calls core (the game's reads given in the same order).
 */
class WalkSprintSameTest {
    private final float walkSway = Config.walkSway, sprintPose = Config.sprintPose;

    @BeforeEach
    void clock() {
        New.clock();
    }

    @AfterEach
    void restore() {
        GunClock.use(null);
        Config.walkSway = walkSway;
        Config.sprintPose = sprintPose;
    }

    /** 26.2's WalkSprint.apply past this change, the game's reads given by in; the wall's state as there. */
    static final class New {
        // the mod's clock as the frame reads it (the old side was given System.nanoTime's value)
        private static long time;
        final WalkSprintBase.Walker walker = new WalkSprintBase.Walker();
        final WalkSprintBase.Frames clock = new WalkSprintBase.Frames();
        final WallMove move = new WallMove();
        float wall, wallLow, wallPitch, sprintShare;
        float dt, js, jumpL, down, wallBack;
        boolean still;
        WalkSprintOld.Pose a;

        static void clock() {
            GunClock.use(() -> time);
        }

        void apply(WalkSprintOld.In in, List<float[]> ops) {
            time = in.now();
            float dt = clock.next(move);
            this.dt = dt;
            float aiming = in.aiming();
            boolean busy = in.busy();
            boolean ground = in.ground();
            boolean moving = in.moving();
            boolean running = in.running();
            float dist = in.dist();
            walker.ground(ground, dist);
            float jump = Config.walkSway > 0F ? in.jump() : 0F;
            boolean firing = in.firing();
            walker.weights(dt, aiming, busy, ground, moving, running, firing, in.flying());
            boolean givesWay = in.givesWay();
            float wallTo = givesWay ? 0F : in.wallTo();
            move.step(wallTo, dt, firing, aiming, in.wallIn(), in.wallOut(), in.lower());
            if (!in.measured()) {
                walker.rest();
                move.rest();
            }
            wall = move.wall;
            wallLow = move.wallLow;
            float length = in.length();
            float wallBack = move.wallBack(in.backBy() * WalkSprintBase.ease(wall), aiming);
            this.wallBack = wallBack;
            float pitchTo = in.measured() && !givesWay ? in.pitchTo() : 0F;
            move.pitch(pitchTo, in.maxPitch(), dt, in.wallIn(), in.wallOut());
            wallPitch = move.wallPitch;
            float js = WalkSprintBase.jumpSway(in.measured(), jump);
            this.js = js;
            still = walker.still(wall, wallPitch, js);
            if (still) {
                sprintShare = 0F;
                return;
            }
            boolean pistol = in.pistol();
            walker.frame(WalkSprintOld.others(wall), pistol, aiming);
            sprintShare = walker.ss;
            WalkSprintBase.Pose w = walker.w, s = walker.s;
            WalkSprintOld.Pose a = WalkSprintOld.wallPose(wallPitch, WalkSprintBase.ease(wallLow), wallBack);
            this.a = a;
            float down = pistol && in.fullDrop() ? 1F : WalkSprintBase.DROP;
            this.down = down;
            float jumpL = WalkSprintBase.Walker.jumpL(pistol, js);
            this.jumpL = jumpL;
            walker.shift(down, jumpL, a.z(), length);
            ops.add(new float[] {'T', walker.x, walker.y, walker.z});
            turn(ops, a.pitch(), a.yaw(), a.roll());
            turn(ops, s.pitch(), s.yaw(), s.roll());
            turn(ops, w.pitch(), w.yaw(), w.roll());
        }

        private static void turn(List<float[]> ops, float pitch, float yaw, float roll) {
            if (pitch == 0F && yaw == 0F && roll == 0F) return;
            ops.add(new float[] {'R', roll, yaw, pitch});
        }
    }

    /** A run of frames: the player stands, walks, runs, jumps, flies, aims, shoots, comes to a wall, respawns. */
    static final class Run {
        final SplittableRandom r;
        long now;
        float dist, aiming, wallTo, pitchTo, backBy, length;
        boolean ground = true, moving, running, flying, busy, firing, measured = true, pistol, fullDrop, givesWay;
        final float wallIn, wallOut, lower, maxPitch;

        Run(long seed) {
            r = new SplittableRandom(seed);
            now = r.nextInt(4) == 0 ? 0L : 1L + r.nextLong(1L << 40);
            dist = r.nextInt(5) == 0 ? 0F : (float) r.nextDouble(-50, 5000);
            length = (float) r.nextDouble(0.5, 30);
            backBy = (float) r.nextDouble(-0.5, 0.5);
            wallIn = (float) r.nextDouble(0.05, 0.4);
            wallOut = (float) r.nextDouble(0.05, 0.4);
            lower = (float) r.nextDouble(0.05, 0.4);
            maxPitch = (float) r.nextDouble(10, 90);
        }

        float some(float lo, float hi) {
            return (float) r.nextDouble(lo, hi);
        }

        /** The next frame's reads; a state holds for a while, as a player's does. */
        WalkSprintOld.In next() {
            int k = r.nextInt(100);
            // the frame's time: a usual frame, a long one, the same nanosecond, a gap past 200 ms
            now += k < 70 ? r.nextLong(4_000_000L, 40_000_000L) : k < 80 ? r.nextLong(40_000_000L, 150_000_000L)
                    : k < 85 ? 0L : k < 90 ? r.nextLong(200_000_001L, 2_000_000_000L) : r.nextLong(1_000_000L, 4_000_000L);
            if (r.nextInt(30) == 0) moving = !moving;
            if (r.nextInt(40) == 0) running = !running;
            if (r.nextInt(50) == 0) ground = !ground;
            if (r.nextInt(flying ? 30 : 90) == 0) flying = !flying;
            // an NTM animation and a fire key come for a moment
            if (r.nextInt(busy ? 10 : 90) == 0) busy = !busy;
            if (r.nextInt(firing ? 10 : 90) == 0) firing = !firing;
            if (r.nextInt(80) == 0) measured = !measured;
            if (r.nextInt(60) == 0) pistol = !pistol;
            if (r.nextInt(60) == 0) fullDrop = !fullDrop;
            if (r.nextInt(30) == 0) givesWay = !givesWay;
            if (r.nextInt(20) == 0) aiming = switch (r.nextInt(7)) {
                case 0 -> 0F;
                case 1 -> 1F;
                case 2 -> 0.05F;
                case 3 -> some(-0.2F, 1.3F);
                case 4, 5 -> 0F;
                default -> some(0F, 0.05F);
            };
            if (r.nextInt(40) == 0) wallTo = r.nextBoolean() ? 0F : some(0F, 1.2F);
            if (r.nextInt(40) == 0) pitchTo = r.nextBoolean() ? 0F : some(-5F, 60F);
            // vanilla's walk distance: still, steps, a jump of 2 or more (a new world), not a number
            int d = r.nextInt(100);
            if (moving || running) dist += d < 90 ? some(0F, 0.4F) : d < 93 ? some(2F, 40F) : d < 95 ? -some(0F, 3F) : 0F;
            else if (d < 5) dist += some(0F, 1e-5F);
            if (r.nextInt(400) == 0) dist = r.nextBoolean() ? Float.NaN : Float.POSITIVE_INFINITY;
            else if (!Float.isFinite(dist)) dist = some(0F, 100F);
            int j = r.nextInt(20);
            float jump = j < 12 ? 0F : j < 18 ? some(-2.2F, 0.3F) : j == 18 ? Float.NaN : some(-1e-6F, 1e-6F);
            return new WalkSprintOld.In(now, aiming, busy, ground, moving, running, dist, jump, firing, flying, givesWay,
                    wallTo, measured, backBy, pitchTo, pistol, fullDrop, length, wallIn, wallOut, lower, maxPitch);
        }
    }

    static void same(String what, float a, float b) {
        assertEquals(Float.floatToRawIntBits(a), Float.floatToRawIntBits(b), () -> what + ": " + a + " / " + b);
    }

    static void same(String what, WalkSprintOld.Pose a, float pitch, float yaw, float roll, float x, float y, float z) {
        same(what + " pitch", a.pitch(), pitch);
        same(what + " yaw", a.yaw(), yaw);
        same(what + " roll", a.roll(), roll);
        same(what + " x", a.x(), x);
        same(what + " y", a.y(), y);
        same(what + " z", a.z(), z);
    }

    @Test
    void sameFrames() {
        float[] sways = {1F, 0F, 0.5F, 1.7F}, poses = {1F, 0F, 0.3F, 2F};
        int frames = 0, moved = 0, walked = 0, ran = 0, flown = 0, shots = 0, players = 0, ops = 0;
        for (int run = 0; run < 400; run++) {
            Run in = new Run(run * 7919L + 13L);
            Config.walkSway = sways[run % sways.length];
            Config.sprintPose = poses[(run / sways.length) % poses.length];
            WalkSprintOld old = new WalkSprintOld();
            New now = new New();
            int n = 200 + in.r.nextInt(1800);
            for (int f = 0; f < n; f++) {
                String at = "run " + run + " frame " + f;
                if (in.r.nextInt(150) == 0) {
                    old.shot = true;
                    now.walker.shot = true;
                    shots++;
                }
                if (in.r.nextInt(700) == 0) {
                    old.newPlayer();
                    now.walker.newPlayer();
                    players++;
                }
                WalkSprintOld.In read = in.next();
                List<float[]> a = new ArrayList<>(), b = new ArrayList<>();
                old.apply(read, a);
                now.apply(read, b);
                frames++;
                WalkSprintBase.Walker w = now.walker;
                same(at + " dt", old.dt, now.dt);
                same(at + " walk", old.walk, w.walk);
                same(at + " sprint", old.sprint, w.sprint);
                same(at + " calm", old.calm, w.calm);
                same(at + " fly", old.fly, w.fly);
                same(at + " sprintHeld", old.sprintHeld, w.sprintHeld);
                same(at + " groundDist", old.groundDist, w.groundDist);
                same(at + " lastDist", old.lastDist, w.lastDist);
                same(at + " walkFrom", old.walkFrom, w.walkFrom);
                same(at + " sprintFrom", old.sprintFrom, w.sprintFrom);
                same(at + " restDist", old.restDist, w.restDist);
                assertEquals(old.lastGround, w.lastGround, at + " lastGround");
                assertEquals(old.shot, w.shot, at + " shot");
                same(at + " wall", old.wall, now.wall);
                same(at + " wallLow", old.wallLow, now.wallLow);
                same(at + " wallPitch", old.wallPitch, now.wallPitch);
                same(at + " wallBack", old.wallBack, now.wallBack);
                same(at + " js", old.js, now.js);
                same(at + " sprintShare", old.sprintShare, now.sprintShare);
                assertEquals(old.still, now.still, at + " still");
                assertEquals(a.size(), b.size(), at + " calls");
                for (int i = 0; i < a.size(); i++) {
                    for (int k = 0; k < 4; k++) same(at + " call " + i + "." + k, a.get(i)[k], b.get(i)[k]);
                }
                ops += a.size();
                if (!old.still) {
                    moved++;
                    same(at + " uw", old.uw, w.uw);
                    same(at + " us", old.us, w.us);
                    same(at + " ws", old.ws, w.ws);
                    same(at + " ss", old.ss, w.ss);
                    same(at + " down", old.down, now.down);
                    same(at + " jumpL", old.jumpL, now.jumpL);
                    same(at + " walkPose", old.w, w.w.pitch(), w.w.yaw(), w.w.roll(), w.w.x(), w.w.y(), w.w.z());
                    same(at + " sprintPose", old.s, w.s.pitch(), w.s.yaw(), w.s.roll(), w.s.x(), w.s.y(), w.s.z());
                    if (old.ws > 0F) walked++;
                    if (old.ss > 0F) ran++;
                    if (old.ss > 0F && old.fly > 0F && old.fly < 1F) flown++;
                }
            }
        }
        System.out.println("WalkSprintSameTest: frames " + frames + ", moved " + moved + ", walked " + walked + ", ran "
                + ran + ", flying in or out " + flown + ", shots " + shots + ", new players " + players + ", PoseStack calls " + ops);
        assertTrue(frames > 300_000, "frames " + frames);
        assertTrue(walked > 40_000, "walked " + walked);
        assertTrue(ran > 30_000, "ran " + ran);
        assertTrue(flown > 3_000, "flown " + flown);
        assertTrue(shots > 1_000 && players > 200, shots + " shots, " + players + " players");
    }

    /** No jump of the walk where the clock has one: frames stopped for a while (a pause), another world's time. */
    @Test
    void clockJumps() {
        long[] now = {5_000_000_000L};
        GunClock.use(() -> now[0]);
        WalkSprintBase.Frames frames = new WalkSprintBase.Frames();
        WallMove wall = new WallMove();
        assertEquals(0F, frames.next(wall), "the first frame");
        now[0] += 16_000_000L;
        assertEquals(0.016F, frames.next(wall));
        wall.wall = wall.wallLow = 1F;
        wall.wallPitch = 40F;
        // the same time read twice, then the frames of a pause: they go on as ever
        assertEquals(0F, frames.next(wall));
        now[0] += 150_000_000L;
        assertEquals(0.1F, frames.next(wall));
        assertEquals(1F, wall.wall);
        // back, as in a world younger than the last
        now[0] = 40_000_000L;
        assertEquals(0F, frames.next(wall));
        assertEquals(1F, wall.wall);
        now[0] += 16_000_000L;
        assertEquals(0.016F, frames.next(wall));
        // an hour without a frame
        now[0] += 3_600_000_000_000L;
        assertEquals(0.1F, frames.next(wall));
        assertEquals(0F, wall.wall);
        assertEquals(0F, wall.wallLow);
        assertEquals(0F, wall.wallPitch);
        now[0] += 16_000_000L;
        assertEquals(0.016F, frames.next(wall));
    }

    /** Which measures are taken (the gun's length and middle), at the bounds and around them. */
    @Test
    void sameMeasurable() {
        SplittableRandom r = new SplittableRandom(17L);
        float[] lens = {Float.NaN, Float.POSITIVE_INFINITY, -1F, 0F, 1e-3F, Math.nextDown(1e-3F), 30.42F, 31F, 99F, 100F,
                Math.nextUp(100F), 1e4F};
        float[] mids = {0F, 30F, 49.9F, 50F, Math.nextUp(50F), 80F, Float.NaN, Float.POSITIVE_INFINITY};
        int taken = 0, not = 0;
        for (int i = 0; i < 20_000; i++) {
            float len = i < 2_000 ? lens[i % lens.length] : (float) r.nextDouble(-1, 120);
            float m = i < 2_000 ? mids[(i / lens.length) % mids.length] : (float) r.nextDouble(0, 60);
            org.joml.Vector3f mid = switch (i % 3) {
                case 0 -> new org.joml.Vector3f(m, 0F, 0F);
                case 1 -> new org.joml.Vector3f(0F, -m, 0F);
                default -> new org.joml.Vector3f(m * 0.6F, m * 0.8F, 0F);
            };
            boolean old = WalkSprintOld.measurable(len, mid), now = WalkSprintBase.measurable(len, mid);
            assertEquals(old, now, len + " " + mid);
            if (now) taken++;
            else not++;
        }
        assertTrue(taken > 5_000 && not > 5_000, taken + " taken, " + not + " not");
    }

    private static final ThreadMXBean BEAN = (ThreadMXBean) ManagementFactory.getThreadMXBean();

    /**
     * What a frame allocates: no more than before (the poses' records and fromVector's matrices, as main had them).
     * Counted in a JVM of its own, interpreted (-Xint): with the JIT, under the full test's load, the rounds counted
     * what the compiler made at the time (1510184 old, 1637144 new in delta-92; 1401800 both alone).
     */
    @Test
    void sameAllocations() throws Exception {
        String jvm = ProcessHandle.current().info().command().orElseThrow();
        Process pr = new ProcessBuilder(jvm, "-Xint", "-cp", System.getProperty("java.class.path"), Alloc.class.getName())
                .redirectErrorStream(true).start();
        String out = new String(pr.getInputStream().readAllBytes());
        assertEquals(0, pr.waitFor(), out);
        System.out.print(out);
        String[] line = out.trim().split("\\n");
        long[] last = java.util.Arrays.stream(line[line.length - 1].split(" ")).mapToLong(Long::parseLong).toArray();
        long oldBytes = last[0], newBytes = last[1], steps = last[2];
        // the test's own ops arrays are made alike by both; the third round is warm
        assertTrue(newBytes <= oldBytes, "new " + newBytes + " > old " + oldBytes);
        assertEquals(0L, steps);
    }

    static final class Alloc {
        public static void main(String[] args) {
            long[] r = measure();
            System.out.println(r[0] + " " + r[1] + " " + r[2]);
        }
    }

    /** the third round's bytes old and new, and the walker's steps' bytes */
    static long[] measure() {
        New.clock();
        Config.walkSway = 1F;
        Config.sprintPose = 1F;
        long thread = Thread.currentThread().threadId();
        Run in = new Run(5L);
        WalkSprintOld.In[] reads = new WalkSprintOld.In[20_000];
        for (int i = 0; i < reads.length; i++) reads[i] = in.next();
        List<float[]> sink = new ArrayList<>() {
            @Override
            public boolean add(float[] f) {
                return true;
            }
        };
        long[] oldBytes = new long[3], newBytes = new long[3];
        for (int round = 0; round < 3; round++) {
            WalkSprintOld old = new WalkSprintOld();
            long start = BEAN.getThreadAllocatedBytes(thread);
            for (WalkSprintOld.In r : reads) old.apply(r, sink);
            oldBytes[round] = BEAN.getThreadAllocatedBytes(thread) - start;
            New now = new New();
            start = BEAN.getThreadAllocatedBytes(thread);
            for (WalkSprintOld.In r : reads) now.apply(r, sink);
            newBytes[round] = BEAN.getThreadAllocatedBytes(thread) - start;
        }
        System.out.println("WalkSprintSameTest alloc, 20000 frames: old " + java.util.Arrays.toString(oldBytes) + ", new "
                + java.util.Arrays.toString(newBytes));
        // the walker's steps alone allocate nothing
        WalkSprintBase.Walker w = new WalkSprintBase.Walker();
        for (int i = 0; i < 50_000; i++) {
            w.ground(true, i * 0.1F);
            w.weights(0.016F, 0F, false, true, true, false, false, false);
        }
        long start = BEAN.getThreadAllocatedBytes(thread);
        float acc = 0F;
        for (int i = 0; i < 50_000; i++) {
            w.ground(i % 7 != 0, i * 0.1F);
            w.weights(0.016F, (i % 9) * 0.01F, i % 11 == 0, true, i % 3 != 0, i % 5 == 0, i % 13 == 0, i % 17 == 0);
            acc += WalkSprintBase.dt(i * 16_000_000L, i == 0 ? 0L : (i - 1) * 16_000_000L)
                    + WalkSprintBase.toward(acc, 0.5F, 0.1F, 0.2F) + WalkSprintBase.jumpSway(true, -1F);
            if (w.still(0F, 0F, 0F)) acc += 1F;
        }
        long steps = BEAN.getThreadAllocatedBytes(thread) - start;
        System.out.println("WalkSprintSameTest alloc, 50000 steps: " + steps + " (" + acc + ")");
        return new long[] {oldBytes[2], newBytes[2], steps};
    }
}
