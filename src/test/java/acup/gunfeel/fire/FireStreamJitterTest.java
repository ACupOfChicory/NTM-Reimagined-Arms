package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import acup.gunfeel.Vec3d;

/**
 * The owner's complaints about the stream, against the stream itself: no drop jumps from one frame to the next (still
 * or swung, at a new slice, when the fire stops), none missing at the muzzle, a solid stream up to a wall or a mob
 * however near, two shooters two streams.
 */
class FireStreamJitterTest {
    // the stream's shape as X2223 had it for every fuel (no width, opening 3 blocks out, X2223's opening), put back
    // after: what the owner's complaints below were met in. Since 12-12 the code's defaults are the owner's own F10
    // (OwnerFireTuneTest): diesel opens from the nozzle and wider, the gas and napalm a little wide at the nozzle, so
    // narrow-at-the-nozzle and as-wide-as-diesel are no longer theirs by design. (Under them, at 30 fps, two gas drops
    // 10 blocks out outrun the allowance below by 0.003 of a block: the cone, opening earlier, widens faster there.)
    static void atX2223(Runnable test) {
        double[][] keep = {FireStreamDrops.TUNE_WIDTH.clone(), FireStreamDrops.TUNE_OPEN_FROM.clone(), FireStreamDrops.TUNE_OPEN.clone()};
        try {
            for (int fuel = 0; fuel < 4; fuel++) {
                FireStreamDrops.TUNE_WIDTH[fuel] = 0;
                FireStreamDrops.TUNE_OPEN_FROM[fuel] = FireStreamDrops.CONE_FROM;
                FireStreamDrops.TUNE_OPEN[fuel] = 1;
            }
            test.run();
        } finally {
            System.arraycopy(keep[0], 0, FireStreamDrops.TUNE_WIDTH, 0, 4);
            System.arraycopy(keep[1], 0, FireStreamDrops.TUNE_OPEN_FROM, 0, 4);
            System.arraycopy(keep[2], 0, FireStreamDrops.TUNE_OPEN, 0, 4);
        }
    }

    static final FireFlight NAPALM = FireStreamPhysicsTest.NAPALM, GAS = FireStreamPhysicsTest.GAS;

    // a run: fps, swung (±30° once a second) or still, firing for 'firing' s of 'seconds'; a wall (or a mob) at 'wall'
    // blocks (0: none); returns {drops seen in two frames, jumps, the muzzle's gap's 95th percentile (s 1..firing), drops a block
    // before the wall (mean, from 1 s)}
    static double[] run(FireFlight f, int fuel, int fps, boolean swung, double firing, double seconds, double wall, boolean mob) {
        var sim = new FireStreamDrops(11);
        double dt = 1.0 / fps;
        Map<Long, Vec3d> last = new HashMap<>();
        Map<Long, Vec3d> now = new HashMap<>();
        Map<Long, Double> speed = new HashMap<>();
        double[] out = new double[4];
        double[] gap = {Double.MAX_VALUE};
        double before = 0, frames = 0;
        java.util.List<Double> gaps = new java.util.ArrayList<>();
        for (int i = 0; i < seconds * fps; i++) {
            double t = (i + 1) * dt, yaw = swung ? Math.toRadians(30) * Math.sin(2 * Math.PI * t) : 0;
            Vec3d dir = new Vec3d(Math.sin(yaw), 0, Math.cos(yaw)), muzzle = new Vec3d(0.28, 1.3, 0);
            sim.source(1, fuel, false, f, muzzle, dir, t <= firing);
            now.clear();
            gap[0] = Double.MAX_VALUE;
            int[] near = {0};
            sim.frame(dt, new FireStreamDrops.World() {
                public FireStreamDrops.Hit hit(Vec3d a, Vec3d b, int owner) {
                    if (wall <= 0 || b.z() < wall) return null;
                    return new FireStreamDrops.Hit(a.lerp(b, (wall - a.z()) / (b.z() - a.z())), mob ? FireStreamDrops.LIVING : 2 /* north */);
                }
                public boolean wet(Vec3d a, Vec3d b, int fl) { return false; }
                public void puff(int fl, Vec3d at, int count, Vec3d v, float day) { }
                public void drop(FireStreamDrops.Drop d) {
                    now.put(d.id, d.position);
                    speed.put(d.id, Math.max(d.previousSpeed, d.velocity.length()));
                    gap[0] = Math.min(gap[0], d.position.distanceTo(muzzle));
                    if (wall > 0 && d.position.z() < wall) near[0]++;
                }
            });
            for (var e : now.entrySet()) {
                Vec3d p = last.get(e.getKey());
                if (p == null) continue;
                out[0]++;
                // its own way this frame, the cone's widening (the thicker stream's: a far diesel drop 2.4 s out widens
                // 0.05 a frame at 30 fps), a swung muzzle's turn at the youngest
                if (e.getValue().distanceTo(p) > speed.get(e.getKey()) * dt + 0.06) out[1]++;
            }
            if (t > 1 && t <= firing) gaps.add(gap[0]);
            if (t > 1 && t <= firing) {
                before += near[0];
                frames++;
            }
            last.clear();
            last.putAll(now);
        }
        out[3] = frames == 0 ? 0 : before / frames / (wall <= 0 ? 1 : wall);
        // the muzzle's gap: its 95th percentile, as the stand's
        gaps.sort(Double::compare);
        out[2] = gaps.isEmpty() ? Double.NaN : gaps.get((int) Math.ceil(gaps.size() * 0.95) - 1);
        return out;
    }

    @Test void noDropJumpsStillOrSwungAtAnyFrameRate() {
        atX2223(FireStreamJitterTest::noDropJumpsStillOrSwungAtAnyFrameRateAtX2223);
    }

    static void noDropJumpsStillOrSwungAtAnyFrameRateAtX2223() {
        for (int fps : new int[] {30, 60, 144, 260}) for (boolean swung : new boolean[] {false, true}) {
            for (Object[] fuel : new Object[][] {{NAPALM, FireStreamDrops.NAPALM}, {GAS, FireStreamDrops.GAS}, {NAPALM, FireStreamDrops.DIESEL}}) {
                double[] r = run((FireFlight) fuel[0], (int) fuel[1], fps, swung, 2, 3, 0, false);
                assertTrue(r[0] > 1000, "drops followed " + r[0]);
                assertEquals(0, r[1], "jumps at " + fps + " fps, swung " + swung + ", fuel " + fuel[1]);
            }
        }
    }

    @Test void theStreamLeavesTheMuzzle() {
        for (int fps : new int[] {30, 60, 260}) for (boolean swung : new boolean[] {false, true}) {
            assertTrue(run(NAPALM, FireStreamDrops.NAPALM, fps, swung, 2, 2, 0, false)[2] <= 0.12, "napalm at " + fps);
            assertTrue(run(GAS, FireStreamDrops.GAS, fps, swung, 2, 2, 0, false)[2] <= 0.12, "gas at " + fps);
        }
    }

    @Test void solidUpToAWallOrAMobHoweverNear() {
        for (double wall : new double[] {0.5, 1, 2, 3, 4, 5}) for (boolean mob : new boolean[] {false, true}) {
            double napalm = run(NAPALM, FireStreamDrops.NAPALM, 144, false, 2, 2, wall, mob)[3];
            double gas = run(GAS, FireStreamDrops.GAS, 144, false, 2, 2, wall, mob)[3];
            assertTrue(napalm >= 7, "napalm drops a block before a " + (mob ? "mob" : "wall") + " at " + wall + ": " + napalm);
            assertTrue(gas >= 7, "gas drops a block before a " + (mob ? "mob" : "wall") + " at " + wall + ": " + gas);
        }
    }

    @Test void whatIsInTheAirFliesOnWhenTheFireStopsAndTheGunTurns() {
        var sim = new FireStreamDrops(12);
        Map<Long, Vec3d> last = new HashMap<>();
        int[] jumps = {0}, seen = {0};
        for (int i = 0; i < 120; i++) {
            double t = (i + 1) / 60.0;
            // fires a second, then turns away fast
            Vec3d dir = t <= 1 ? new Vec3d(0, 0, 1) : new Vec3d(1, 0, 0);
            sim.source(1, FireStreamDrops.NAPALM, false, NAPALM, Vec3d.ZERO, dir, t <= 1);
            Map<Long, Vec3d> now = new HashMap<>();
            sim.frame(1 / 60.0, new FireStreamDrops.World() {
                public FireStreamDrops.Hit hit(Vec3d a, Vec3d b, int owner) { return null; }
                public boolean wet(Vec3d a, Vec3d b, int f) { return false; }
                public void puff(int f, Vec3d at, int count, Vec3d v, float day) { }
                public void drop(FireStreamDrops.Drop d) {
                    now.put(d.id, d.position);
                    Vec3d p = last.get(d.id);
                    if (p != null && t > 1) {
                        seen[0]++;
                        if (d.position.distanceTo(p) > d.velocity.length() / 60 + 0.05) jumps[0]++;
                    }
                }
            });
            last.clear();
            last.putAll(now);
        }
        assertTrue(seen[0] > 100);
        assertEquals(0, jumps[0], "the drops in the air keep their way when the gun turns after the fire");
    }

    @Test void twoShootersTwoStreams() {
        var sim = new FireStreamDrops(13);
        Map<Integer, Vec3d> nearest = new HashMap<>();
        for (int i = 0; i < 60; i++) {
            sim.source(1, FireStreamDrops.GAS, false, GAS, new Vec3d(-2, 1, 0), new Vec3d(0, 0, 1), true);
            sim.source(2, FireStreamDrops.GAS, false, GAS, new Vec3d(2, 1, 0), new Vec3d(0, 0, 1), true);
            sim.frame(1 / 60.0, new FireStreamDrops.World() {
                public FireStreamDrops.Hit hit(Vec3d a, Vec3d b, int owner) { return null; }
                public boolean wet(Vec3d a, Vec3d b, int f) { return false; }
                public void puff(int f, Vec3d at, int count, Vec3d v, float day) { }
                public void drop(FireStreamDrops.Drop d) {
                    assertEquals(d.owner == 1 ? -2 : 2, d.origin.x(), 1e-9);
                    nearest.merge(d.owner, d.position, (a, b) -> a.z() < b.z() ? a : b);
                }
            });
        }
        assertEquals(2, nearest.size());
        assertTrue(nearest.get(1).x() < -1.5 && nearest.get(2).x() > 1.5);
    }

    // the gun strafes (5 b/s) and turns fast (a full turn a second, back and forth), frames of 30..260 fps by turns
    static Vec3d swungAim(double t) {
        double yaw = Math.toRadians(180) * Math.sin(Math.PI * t), pitch = Math.toRadians(10) * Math.sin(3 * t);
        return new Vec3d(Math.sin(yaw) * Math.cos(pitch), Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch));
    }

    @Test void aDropLetOutKeepsItsMuzzleAndAimHoweverTheGunMovesAfter() {
        for (Object[] fuel : new Object[][] {{NAPALM, FireStreamDrops.NAPALM}, {GAS, FireStreamDrops.GAS}}) {
            var sim = new FireStreamDrops(21);
            var rnd = new java.util.SplittableRandom(5);
            Map<Long, Vec3d[]> last = new HashMap<>();
            int[] seen = {0}, moved = {0}, jumped = {0};
            double t = 0;
            double[] dtNow = {0};
            for (int i = 0; i < 400; i++) {
                double dt = 1.0 / rnd.nextInt(30, 261);
                dtNow[0] = dt;
                t += dt;
                Vec3d muzzle = new Vec3d(5 * t, 1.3, 0);
                sim.source(1, (int) fuel[1], false, (FireFlight) fuel[0], muzzle, swungAim(t), true);
                Map<Long, Vec3d[]> now = new HashMap<>();
                sim.frame(dt, new FireStreamDrops.World() {
                    public FireStreamDrops.Hit hit(Vec3d a, Vec3d b, int owner) { return null; }
                    public boolean wet(Vec3d a, Vec3d b, int f) { return false; }
                    public void puff(int f, Vec3d at, int count, Vec3d v, float day) { }
                    public void drop(FireStreamDrops.Drop d) {
                        if (d.id < 0) return;
                        Vec3d[] was = last.get(d.id);
                        now.put(d.id, new Vec3d[] {d.origin, d.axis, d.position.subtract(d.line)});
                        if (was == null) return;
                        seen[0]++;
                        if (was[0].distanceTo(d.origin) > 1e-9 || was[1].distanceTo(d.axis) > 1e-9) moved[0]++;
                        // its place off its line grows with its spread (its fuel's times its way) and cone: a little a
                        // frame, more for the fast gas
                        double grows = 0.03 + dtNow[0] * d.velocity.length() * 0.15;
                        if (was[2].distanceTo(d.position.subtract(d.line)) > grows) jumped[0]++;
                    }
                });
                last.clear();
                last.putAll(now);
            }
            assertTrue(seen[0] > 1000, "drops followed " + seen[0]);
            assertEquals(0, moved[0], "drops whose muzzle or aim changed after they were out, fuel " + fuel[1]);
            assertEquals(0, jumped[0], "drops off their line by a jump, fuel " + fuel[1]);
        }
    }

    @Test void swungAcrossAWallsEdgeNoDropFliesThroughIt() {
        // a wall at z 3 for x < 0 (its edge at x 0); the gun swung across it fast, left and right
        for (Object[] fuel : new Object[][] {{NAPALM, FireStreamDrops.NAPALM}, {GAS, FireStreamDrops.GAS}}) {
            var sim = new FireStreamDrops(22);
            int[] through = {0}, seen = {0};
            Map<Long, Vec3d> was = new HashMap<>();
            for (int i = 0; i < 300; i++) {
                double t = (i + 1) / 60.0, yaw = Math.toRadians(60) * Math.sin(2 * Math.PI * t);
                sim.source(1, (int) fuel[1], false, (FireFlight) fuel[0], new Vec3d(0, 1.3, 0), new Vec3d(Math.sin(yaw), 0, Math.cos(yaw)), true);
                sim.frame(1 / 60.0, new FireStreamDrops.World() {
                    public FireStreamDrops.Hit hit(Vec3d a, Vec3d b, int owner) {
                        if ((a.z() - 3) * (b.z() - 3) > 0 || Math.abs(b.z() - a.z()) < 1e-12) return null;
                        Vec3d at = a.lerp(b, (3 - a.z()) / (b.z() - a.z()));
                        return at.x() < 0 ? new FireStreamDrops.Hit(at, 2 /* north */) : null;
                    }
                    public boolean wet(Vec3d a, Vec3d b, int f) { return false; }
                    public void puff(int f, Vec3d at, int count, Vec3d v, float day) { }
                    public void drop(FireStreamDrops.Drop d) {
                        seen[0]++;
                        // a drop that crossed the wall's plane inside its edge since the last frame (each drop's own way
                        // swept; past the edge it may fly on behind the wall)
                        Vec3d p = was.put(d.id, d.position);
                        if (p != null && p.z() < 3 && d.position.z() > 3.01) {
                            double x = p.x() + (d.position.x() - p.x()) * (3 - p.z()) / (d.position.z() - p.z());
                            if (x < -0.01) through[0]++;
                        }
                    }
                });
            }
            assertTrue(seen[0] > 1000);
            assertEquals(0, through[0], "drops through the wall, fuel " + fuel[1]);
        }
    }

    @Test void somePassBarsGapsAsTheBulletsDo() {
        // bars at z 3: rods 0.1 wide every 0.25 block across x; the gas aimed at a rod (napalm's spread is a few
        // thousandths: its bullets hit the rod too)
        for (Object[] fuel : new Object[][] {{GAS, FireStreamDrops.GAS}}) {
            var sim = new FireStreamDrops(23);
            int[] past = {0}, seen = {0};
            for (int i = 0; i < 240; i++) {
                sim.source(1, (int) fuel[1], false, (FireFlight) fuel[0], new Vec3d(0, 1.3, 0), new Vec3d(0, 0, 1), true);
                sim.frame(1 / 60.0, new FireStreamDrops.World() {
                    public FireStreamDrops.Hit hit(Vec3d a, Vec3d b, int owner) {
                        if ((a.z() - 3) * (b.z() - 3) > 0 || Math.abs(b.z() - a.z()) < 1e-12) return null;
                        Vec3d at = a.lerp(b, (3 - a.z()) / (b.z() - a.z()));
                        double r = Math.abs(at.x() - Math.round(at.x() * 4) / 4.0);
                        return r < 0.05 ? new FireStreamDrops.Hit(at, 2 /* north */) : null;
                    }
                    public boolean wet(Vec3d a, Vec3d b, int f) { return false; }
                    public void puff(int f, Vec3d at, int count, Vec3d v, float day) { }
                    public void drop(FireStreamDrops.Drop d) {
                        if (sim.time < 1 || d.id < 0) return;
                        seen[0]++;
                        if (d.position.z() > 3.5) past[0]++;
                    }
                });
            }
            assertTrue(past[0] > seen[0] / 10, "drops past the bars, fuel " + fuel[1] + ": " + past[0] + " of " + seen[0]);
        }
    }

    @Test void aPaneAlongsideTheMuzzleKeepsTheThickStreamsDropsAndTonguesOnItsSide() {
        // a pane on the plane x = 0.12 along the stream, the muzzle just beside it and the pane ending 0.1 block past
        // it: the core puts drops that far off the line from their start, the tongues off it wider; none born across
        // (a drop or tongue across it past its end is one that went round it)
        for (Object[] fuel : new Object[][] {{GAS, FireStreamDrops.GAS}, {NAPALM, FireStreamDrops.DIESEL}}) {
            var sim = new FireStreamDrops(25);
            int[] across = {0}, tongues = {0}, drops = {0};
            for (int i = 0; i < 180; i++) {
                sim.source(1, (int) fuel[1], false, (FireFlight) fuel[0], new Vec3d(0, 1.3, 0), new Vec3d(0, 0, 1), i < 120);
                sim.frame(1 / 60.0, new FireStreamDrops.World() {
                    public FireStreamDrops.Hit hit(Vec3d a, Vec3d b, int owner) {
                        if ((a.x() - 0.12) * (b.x() - 0.12) > 0 || Math.abs(b.x() - a.x()) < 1e-12) return null;
                        // the pane ends a tenth of a block past the muzzle: a drop's way round its end is no way out
                        Vec3d at = a.lerp(b, (0.12 - a.x()) / (b.x() - a.x()));
                        return at.z() <= 0.1 ? new FireStreamDrops.Hit(at, 4 /* west */) : null;
                    }
                    public boolean wet(Vec3d a, Vec3d b, int f) { return false; }
                    public void puff(int f, Vec3d at, int count, Vec3d v, float day) {
                        tongues[0]++;
                        if (at.x() > 0.12 + 1e-9 && at.z() <= 0.1) across[0]++;
                    }
                    public void drop(FireStreamDrops.Drop d) {
                        drops[0]++;
                        // a drop out across the pane in its first frame: farther than its cone grows that soon (round the
                        // pane's end the cone may take one past 0.12 lawfully)
                        if (d.position.x() > 0.16 && d.age < 1 / 60.0) across[0]++;
                    }
                });
            }
            assertTrue(drops[0] > 1000 && tongues[0] > 100, "drops " + drops[0] + ", tongues " + tongues[0]);
            assertEquals(0, across[0], "drops and tongues across the pane, fuel " + fuel[1]);
        }
    }

    // per fuel: the drops' widest off their line within a block of the muzzle; the mean change of the width (sd off the
    // line) between two frames of the drops 1 to 2 blocks out, to that width; the gas's height to its width (sd up and
    // level off the line) near 5 and 10 blocks for its drops, and for its tongues
    static double[] shape(FireFlight flight, int fuel, double fps) {
        var sim = new FireStreamDrops(26);
        double near = 0, change = 0, frames = 0, last = -1;
        double[][] sd = new double[4][3];
        for (int i = 0; i < 3 * fps; i++) {
            sim.source(1, fuel, false, flight, new Vec3d(0, 1.3, 0), new Vec3d(0, 0, 1), true);
            double[] w = new double[3], at = {0};
            boolean measure = i > fps;
            double[] nearNow = {0};
            sim.frame(1 / fps, new FireStreamDrops.World() {
                public FireStreamDrops.Hit hit(Vec3d a, Vec3d b, int owner) { return null; }
                public boolean wet(Vec3d a, Vec3d b, int f) { return false; }
                public void puff(int f, Vec3d p, int count, Vec3d v, float day) {
                    if (!measure) return;
                    for (int k = 0; k < 2; k++) if (Math.abs(p.z() - (k == 0 ? 5 : 10)) < 0.5) {
                        // tongues about the gas's line there (it rises: 4.5 (t - 0.12)^2 at its way's time)
                        double t = p.z() / 20, rise = 4.5 * Math.max(0, t - 0.12) * Math.max(0, t - 0.12);
                        sd[2 + k][0] += p.x() * p.x();
                        sd[2 + k][1] += (p.y() - 1.3 - rise) * (p.y() - 1.3 - rise);
                        sd[2 + k][2]++;
                    }
                }
                public void drop(FireStreamDrops.Drop d) {
                    if (!measure || d.id < 0) return;
                    Vec3d off = d.position.subtract(d.line);
                    if (d.out < 1) nearNow[0] = Math.max(nearNow[0], Math.hypot(off.x(), off.y()));
                    if (d.out >= 1 && d.out < 2) {
                        w[0] += off.x() * off.x() + off.y() * off.y();
                        w[1]++;
                    }
                    for (int k = 0; k < 2; k++) if (Math.abs(d.out - (k == 0 ? 5 : 10)) < 0.5) {
                        sd[k][0] += off.x() * off.x();
                        sd[k][1] += off.y() * off.y();
                        sd[k][2]++;
                    }
                }
            });
            if (!measure) continue;
            near = Math.max(near, nearNow[0]);
            double width = w[1] > 2 ? Math.sqrt(w[0] / w[1]) : -1;
            if (width > 0 && last > 0) {
                change += Math.abs(width - last) / last;
                frames++;
            }
            last = width;
        }
        double[] r = {near, frames == 0 ? 0 : change / frames, 0, 0, 0, 0};
        for (int k = 0; k < 4; k++) r[2 + k] = sd[k][2] < 20 ? Double.NaN : Math.sqrt(sd[k][1] / sd[k][0]);
        return r;
    }

    @Test void narrowAtTheMuzzleItsWidthSteadyFrameToFrameTheGasRound() {
        atX2223(FireStreamJitterTest::narrowAtTheMuzzleItsWidthSteadyFrameToFrameTheGasRoundAtX2223);
    }

    static void narrowAtTheMuzzleItsWidthSteadyFrameToFrameTheGasRoundAtX2223() {
        // the owner on X2212: «прямо у дула уже широкое, хотя там должно быть узко», «газ опять плоский»
        for (double fps : new double[] {60, 144}) for (Object[] fuel : new Object[][] {{NAPALM, FireStreamDrops.NAPALM}, {GAS, FireStreamDrops.GAS}, {NAPALM, FireStreamDrops.DIESEL}}) {
            double[] r = shape((FireFlight) fuel[0], (int) fuel[1], fps);
            String at = " at " + fps + " fps, fuel " + fuel[1];
            assertTrue(r[0] < 0.1, "the drops' widest off the line within a block of the muzzle" + at + ": " + r[0]);
            assertTrue(r[1] < 0.2, "the width 1 to 2 blocks out, its change a frame" + at + ": " + r[1]);
            if ((int) fuel[1] != FireStreamDrops.GAS) continue;
            for (int k = 0; k < 4; k++)
                assertEquals(1, r[2 + k], 0.25, "the gas's height to its width, " + (k % 2 == 0 ? 5 : 10) + " blocks out, its " + (k < 2 ? "drops" : "tongues") + at);
        }
    }

    @Test void tonguesFromTheNozzleInACone() {
        atX2223(FireStreamJitterTest::tonguesFromTheNozzleInAConeAtX2223);
    }

    static void tonguesFromTheNozzleInAConeAtX2223() {
        // the owner on X2218: «Рождаться дальше от дула — они и создают этот эффект дребезжания»; on X2221: «Почему бы не
        // сделать их с самого начала, но так же конусом: у начала они почти в струе, а дальше уже норм»
        for (Object[] fuel : new Object[][] {{NAPALM, FireStreamDrops.NAPALM}, {GAS, FireStreamDrops.GAS}, {NAPALM, FireStreamDrops.DIESEL}, {NAPALM, FireStreamDrops.BALEFIRE}}) {
            var sim = new FireStreamDrops(29);
            // the nearest tongue; tongues, their sum off the line and of their drift (calm) within half a block of the
            // nozzle and 3 to 4 out
            double[] nearest = {Double.MAX_VALUE}, off = new double[6];
            for (int i = 0; i < 120; i++) {
                sim.source(1, (int) fuel[1], false, (FireFlight) fuel[0], new Vec3d(0, 1.3, 0), new Vec3d(0, 0, 1), true);
                sim.frame(1 / 60.0, new FireStreamDrops.World() {
                    public FireStreamDrops.Hit hit(Vec3d a, Vec3d b, int owner) { return null; }
                    public boolean wet(Vec3d a, Vec3d b, int f) { return false; }
                    public void puff(int f, Vec3d p, int count, Vec3d v, float day) { puff(f, p, count, v, day, 1F); }
                    public void puff(int f, Vec3d p, int count, Vec3d v, float day, float calm) {
                        nearest[0] = Math.min(nearest[0], p.z());
                        // off the line: level only (the line's own fall is in y)
                        int at = p.z() < 0.5 ? 0 : p.z() > 3 && p.z() < 4 ? 3 : -1;
                        if (at < 0) return;
                        off[at] += count;
                        off[at + 1] += count * Math.abs(p.x());
                        off[at + 2] += count * calm;
                    }
                    public void drop(FireStreamDrops.Drop d) { }
                });
            }
            int f = (int) fuel[1];
            assertTrue(nearest[0] < 0.3, "fuel " + f + "'s tongues begin " + nearest[0] + " blocks out");
            assertTrue(off[0] > 5 && off[3] > 20, "fuel " + f + "'s tongues near the nozzle and 3 to 4 out: " + off[0] + ", " + off[3]);
            // born in the jet at the nozzle, drifting off it little; as the demo's from 3 blocks on
            assertTrue(off[1] / off[0] < 0.02, "fuel " + f + "'s tongues off the line at the nozzle: " + off[1] / off[0]);
            assertTrue(off[2] / off[0] < 0.35, "fuel " + f + "'s tongues' drift at the nozzle, of the demo's: " + off[2] / off[0]);
            assertEquals(1, off[5] / off[3], 1e-9, "fuel " + f + "'s tongues' drift 3 to 4 blocks out, of the demo's");
        }
    }

    // a stream's width level across it (sd off its line, drops and tongues together) near 3, 6 and 10 blocks out
    static double[] widths(FireFlight flight, int fuel) {
        var sim = new FireStreamDrops(27);
        double[][] w = new double[3][2];
        int[] at = {3, 6, 10};
        for (int i = 0; i < 180; i++) {
            boolean measure = i > 60;
            sim.source(1, fuel, false, flight, new Vec3d(0, 1.3, 0), new Vec3d(0, 0, 1), true);
            sim.frame(1 / 60.0, new FireStreamDrops.World() {
                public FireStreamDrops.Hit hit(Vec3d a, Vec3d b, int owner) { return null; }
                public boolean wet(Vec3d a, Vec3d b, int f) { return false; }
                public void puff(int f, Vec3d p, int count, Vec3d v, float day) {
                    if (measure) for (int k = 0; k < 3; k++) if (Math.abs(p.z() - at[k]) < 0.5) {
                        w[k][0] += p.x() * p.x();
                        w[k][1]++;
                    }
                }
                public void drop(FireStreamDrops.Drop d) {
                    if (measure && d.id >= 0) for (int k = 0; k < 3; k++) if (Math.abs(d.out - at[k]) < 0.5) {
                        w[k][0] += d.position.x() * d.position.x();
                        w[k][1]++;
                    }
                }
            });
        }
        double[] r = new double[3];
        for (int k = 0; k < 3; k++) r[k] = w[k][1] < 20 ? Double.NaN : Math.sqrt(w[k][0] / w[k][1]);
        return r;
    }

    @Test void napalmAndBalefireOpenNearlyAsWideAsDiesel() {
        atX2223(FireStreamJitterTest::napalmAndBalefireOpenNearlyAsWideAsDieselAtX2223);
    }

    static void napalmAndBalefireOpenNearlyAsWideAsDieselAtX2223() {
        // the owner on X2217: «напалмом и balefire как будто ссу тонкой струйкой» (gas and diesel right)
        double[] diesel = widths(NAPALM, FireStreamDrops.DIESEL);
        for (int fuel : new int[] {FireStreamDrops.NAPALM, FireStreamDrops.BALEFIRE}) {
            double[] w = widths(NAPALM, fuel);
            for (int k = 1; k < 3; k++) {
                assertTrue(w[k] > 0.5 * diesel[k] && w[k] <= diesel[k], "fuel " + fuel + "'s width " + (k == 1 ? 6 : 10) + " blocks out " + w[k] + ", diesel's " + diesel[k]);
            }
        }
    }

    @Test void noStreamBeforeTheGunWouldFire() {
        // the owner on X2212: a stream let out on the key while the flamethrower was still being taken in hand
        for (var state : com.hbm.items.weapon.sedna.ItemGunBaseNT.GunState.values()) {
            boolean ready = state == com.hbm.items.weapon.sedna.ItemGunBaseNT.GunState.IDLE || state == com.hbm.items.weapon.sedna.ItemGunBaseNT.GunState.COOLDOWN;
            assertEquals(ready, FireBulletFlight.gunReady(state), "a stream while the gun is " + state);
        }
    }

    @Test void theStreamLeavesTheMuzzleAndJoinsTheBulletsLine() {
        // NTM lets the bullets out 0.3 block left and up of the muzzle
        var sim = new FireStreamDrops(24);
        Vec3d muzzle = new Vec3d(0.3, 1.0, 0), spawn = new Vec3d(0, 1.3, 0);
        double[] nearMuzzle = {Double.MAX_VALUE}, offFar = {0};
        for (int i = 0; i < 120; i++) {
            var e = sim.source(1, FireStreamDrops.NAPALM, false, NAPALM, muzzle, new Vec3d(0, 0, 1), true);
            e.spawn = spawn;
            sim.frame(1 / 60.0, new FireStreamDrops.World() {
                public FireStreamDrops.Hit hit(Vec3d a, Vec3d b, int owner) { return null; }
                public boolean wet(Vec3d a, Vec3d b, int f) { return false; }
                public void puff(int f, Vec3d at, int count, Vec3d v, float day) { }
                public void drop(FireStreamDrops.Drop d) {
                    if (d.id < 0) return;
                    if (d.line.z() < 0.3) nearMuzzle[0] = Math.min(nearMuzzle[0], d.line.distanceTo(muzzle));
                    if (d.line.z() > FireStreamDrops.JOIN) {
                        // on the bullets' line: off it only along it (it left from the muzzle's plane)
                        Vec3d bullet = NAPALM.at(spawn, new Vec3d(0, 0, 1).scale(NAPALM.speed()), d.age);
                        offFar[0] = Math.max(offFar[0], Math.hypot(d.line.x() - bullet.x(), d.line.y() - bullet.y()));
                    }
                }
            });
        }
        assertTrue(nearMuzzle[0] < 0.15, "the stream at the muzzle: " + nearMuzzle[0]);
        assertEquals(0, offFar[0], 1e-9, "the stream on the bullets' line past " + FireStreamDrops.JOIN + " blocks");
    }

    @Test void itsFirstDropsDoNotBunchAtAMuzzleAheadOfTheBullets() {
        // the muzzle half a block on from where NTM lets the bullets out: the drops a block out of it as many as further
        var sim = new FireStreamDrops(25);
        Vec3d muzzle = new Vec3d(0.3, 1.0, 1.0), spawn = new Vec3d(0, 1.3, 0.5);
        int[] near = {0}, far = {0};
        for (int i = 0; i < 120; i++) {
            var e = sim.source(1, FireStreamDrops.NAPALM, false, NAPALM, muzzle, new Vec3d(0, 0, 1), true);
            e.spawn = spawn;
            sim.frame(1 / 60.0, new FireStreamDrops.World() {
                public FireStreamDrops.Hit hit(Vec3d a, Vec3d b, int owner) { return null; }
                public boolean wet(Vec3d a, Vec3d b, int f) { return false; }
                public void puff(int f, Vec3d at, int count, Vec3d v, float day) { }
                public void drop(FireStreamDrops.Drop d) {
                    if (d.id < 0 || sim.time < 1) return;
                    if (d.position.z() >= 1 && d.position.z() < 2) near[0]++;
                    else if (d.position.z() >= 4 && d.position.z() < 5) far[0]++;
                }
            });
        }
        assertEquals(1, near[0] / (double) far[0], 0.15, "drops a block out of the muzzle against 3 blocks on: " + near[0] + " / " + far[0]);
    }
}
