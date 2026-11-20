package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/**
 * The owner's complaints about the stream, against the stream itself: no drop jumps from one frame to the next (still
 * or swung, at a new slice, when the fire stops), none missing at the muzzle, a solid stream up to a wall or a mob
 * however near, two shooters two streams.
 */
class FireStreamJitterTest {
    static final FireBulletFlight NAPALM = FireStreamPhysicsTest.NAPALM, GAS = FireStreamPhysicsTest.GAS;

    // a run: fps, swung (±30° once a second) or still, firing for 'firing' s of 'seconds'; a wall (or a mob) at 'wall'
    // blocks (0: none); returns {drops seen in two frames, jumps, the muzzle's gap's 95th percentile (s 1..firing), drops a block
    // before the wall (mean, from 1 s)}
    static double[] run(FireBulletFlight f, int fuel, int fps, boolean swung, double firing, double seconds, double wall, boolean mob) {
        var sim = new FireStreamDrops(11);
        double dt = 1.0 / fps;
        Map<Long, Vec3> last = new HashMap<>();
        Map<Long, Vec3> now = new HashMap<>();
        Map<Long, Double> speed = new HashMap<>();
        double[] out = new double[4];
        double[] gap = {Double.MAX_VALUE};
        double before = 0, frames = 0;
        java.util.List<Double> gaps = new java.util.ArrayList<>();
        for (int i = 0; i < seconds * fps; i++) {
            double t = (i + 1) * dt, yaw = swung ? Math.toRadians(30) * Math.sin(2 * Math.PI * t) : 0;
            Vec3 dir = new Vec3(Math.sin(yaw), 0, Math.cos(yaw)), muzzle = new Vec3(0.28, 1.3, 0);
            sim.source(1, fuel, false, f, muzzle, dir, t <= firing);
            now.clear();
            gap[0] = Double.MAX_VALUE;
            int[] near = {0};
            sim.frame(dt, new FireStreamDrops.World() {
                public FireStreamDrops.Hit hit(Vec3 a, Vec3 b, int owner) {
                    if (wall <= 0 || b.z < wall) return null;
                    return new FireStreamDrops.Hit(a.lerp(b, (wall - a.z) / (b.z - a.z)), mob ? null : Direction.NORTH);
                }
                public boolean wet(Vec3 a, Vec3 b, int fl) { return false; }
                public void puff(int fl, Vec3 at, int count, Vec3 v, float day) { }
                public void drop(FireStreamDrops.Drop d) {
                    now.put(d.id, d.position);
                    speed.put(d.id, Math.max(d.previousSpeed, d.velocity.length()));
                    gap[0] = Math.min(gap[0], d.position.distanceTo(muzzle));
                    if (wall > 0 && d.position.z < wall) near[0]++;
                }
            });
            for (var e : now.entrySet()) {
                Vec3 p = last.get(e.getKey());
                if (p == null) continue;
                out[0]++;
                // its own way this frame, the cone's widening, a swung muzzle's turn at the youngest
                if (e.getValue().distanceTo(p) > speed.get(e.getKey()) * dt + 0.05) out[1]++;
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
        for (int fps : new int[] {30, 60, 144, 260}) for (boolean swung : new boolean[] {false, true}) {
            for (Object[] fuel : new Object[][] {{NAPALM, FireStreamDrops.NAPALM}, {GAS, FireStreamDrops.GAS}, {NAPALM, FireStreamDrops.DIESEL}}) {
                double[] r = run((FireBulletFlight) fuel[0], (int) fuel[1], fps, swung, 2, 3, 0, false);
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
        Map<Long, Vec3> last = new HashMap<>();
        int[] jumps = {0}, seen = {0};
        for (int i = 0; i < 120; i++) {
            double t = (i + 1) / 60.0;
            // fires a second, then turns away fast
            Vec3 dir = t <= 1 ? new Vec3(0, 0, 1) : new Vec3(1, 0, 0);
            sim.source(1, FireStreamDrops.NAPALM, false, NAPALM, Vec3.ZERO, dir, t <= 1);
            Map<Long, Vec3> now = new HashMap<>();
            sim.frame(1 / 60.0, new FireStreamDrops.World() {
                public FireStreamDrops.Hit hit(Vec3 a, Vec3 b, int owner) { return null; }
                public boolean wet(Vec3 a, Vec3 b, int f) { return false; }
                public void puff(int f, Vec3 at, int count, Vec3 v, float day) { }
                public void drop(FireStreamDrops.Drop d) {
                    now.put(d.id, d.position);
                    Vec3 p = last.get(d.id);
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
        Map<Integer, Vec3> nearest = new HashMap<>();
        for (int i = 0; i < 60; i++) {
            sim.source(1, FireStreamDrops.GAS, false, GAS, new Vec3(-2, 1, 0), new Vec3(0, 0, 1), true);
            sim.source(2, FireStreamDrops.GAS, false, GAS, new Vec3(2, 1, 0), new Vec3(0, 0, 1), true);
            sim.frame(1 / 60.0, new FireStreamDrops.World() {
                public FireStreamDrops.Hit hit(Vec3 a, Vec3 b, int owner) { return null; }
                public boolean wet(Vec3 a, Vec3 b, int f) { return false; }
                public void puff(int f, Vec3 at, int count, Vec3 v, float day) { }
                public void drop(FireStreamDrops.Drop d) {
                    assertEquals(d.owner == 1 ? -2 : 2, d.origin.x, 1e-9);
                    nearest.merge(d.owner, d.position, (a, b) -> a.z < b.z ? a : b);
                }
            });
        }
        assertEquals(2, nearest.size());
        assertTrue(nearest.get(1).x < -1.5 && nearest.get(2).x > 1.5);
    }
}
