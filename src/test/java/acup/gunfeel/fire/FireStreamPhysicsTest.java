package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import acup.gunfeel.ammo.FlamerArc;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

class FireStreamPhysicsTest {
    @Test void positionsMatchDemoEulerFormulaIncludingGasCurl() throws Exception {
        List<String> rows = new ArrayList<>(List.of("fuel\tfps\ttime\tposition_error\tresult"));
        for (int fuel = 0; fuel < 4; fuel++) for (int fps : new int[] {60, 144, 260}) {
            var sim = new FireStreamDrops(1); sim.wander = false;
            Vec3 origin = new Vec3(-2.15, 1.2, 0), velocity = new Vec3(20 * Math.cos(Math.toRadians(5)), 20 * Math.sin(Math.toRadians(5)), 0.05);
            var d = new FireStreamDrops.Drop(1, 1, fuel, origin, velocity, velocity.normalize(), 20);
            double dt = 1.0 / fps;
            for (int n = 1; n <= fps * 2; n++) {
                sim.integrate(d, dt);
                // Sum of semi-implicit Euler: pN = p0 + N*v0*dt + a*dt²*N*(N+1)/2.
                double ay = fuel == FireStream.GAS ? 0 : -8;
                double dy = ay * dt * dt * n * (n + 1) / 2;
                if (fuel == FireStream.GAS) {
                    // The demo applies +9 after age > .12, including that frame's position step.
                    double age = 0;
                    int curled = 0;
                    for (int k = 1; k <= n; k++) { age += dt; if (age > 0.12) curled++; }
                    dy = 9 * dt * dt * curled * (curled + 1) / 2;
                }
                Vec3 expected = origin.add(velocity.scale(n * dt)).add(0, dy, 0);
                double error = d.position.distanceTo(expected);
                assertTrue(error < 1e-10, "fuel=" + fuel + " fps=" + fps + " n=" + n + " error=" + error);
                if (n == fps / 2 || n == fps || n == fps * 2)
                    rows.add(String.format(Locale.ROOT, "%d\t%d\t%.9f\t%.12g\tOK", fuel, fps, n * dt, error));
            }
        }
        Path out = Path.of("notes/stream-jitter"); Files.createDirectories(out); Files.write(out.resolve("drops-physics.tsv"), rows);
    }

    @Test void demoLifeDieAndTongueRatesAreFuelSpecific() {
        assertArrayEquals(new double[] {1.2, 0, 0.25, 0.25}, FireStreamDrops.DIE);
        assertArrayEquals(new double[] {26, 34, 7, 7}, FireStreamDrops.FLAMES);
        assertArrayEquals(new double[] {5, 0.5, 10, 10}, FireStreamDrops.LIFE);
        var sim = new FireStreamDrops(4);
        var e = sim.source(1, 1, Vec3.ZERO, new Vec3(1, 0, 0), 20, true);
        sim.frame(0.05, FireStreamJitterTest.AIR); e.firing = false;
        for (int i = 0; i < 11; i++) sim.frame(0.05, FireStreamJitterTest.AIR);
        assertTrue(sim.drops.isEmpty());
    }

    @Test void gasKeepsDemoDensityAndWidthAlongThePathAtNtmSpeed() throws Exception {
        double speed = FlamerArc.GAS_SPEED * 20;
        assertEquals(50, speed);
        assertEquals(450, FireStreamDrops.rate(FireStream.GAS, speed));
        assertEquals(9, FireStreamDrops.rate(FireStream.GAS, speed) / speed);
        var fast = new FireStreamDrops.Drop(1, 1, FireStream.GAS, Vec3.ZERO, new Vec3(speed, 0, 0));
        assertEquals(0.2, fast.life, 1e-12);
        assertEquals(10, fast.life * speed, 1e-12);
        // Each drop sheds 1.7 tongues per block, irrespective of its speed.
        assertEquals(1.7, FireStreamDrops.FLAMES[FireStream.GAS] * fast.timeScale / speed, 1e-12);
        List<String> rows = new ArrayList<>(List.of("fps\tblock\tdemo_drops_per_block\tgas_drops_per_block\tdemo_width_sd\tgas_width_sd"));
        for (int fps : new int[] {60, 144, 260}) {
            double[][] demo = gasProfile(20, fps, 1), gas = gasProfile(speed, fps, 1);
            // Equal spatial steps also compare the cone's random walk and the curl, not just the launch spread.
            double[][] scaled = gasProfile(speed, fps, speed / 20);
            for (int bin = 0; bin < 10; bin++) {
                assertEquals(9, gas[bin][0], 0.25, "density at block " + bin);
                assertEquals(demo[bin][0], gas[bin][0], 0.25, "same-frame-rate density at block " + bin);
                assertEquals(demo[bin][1], gas[bin][1], 0.08, "same-frame-rate width at block " + bin);
                assertEquals(demo[bin][0], scaled[bin][0], 0.12, "spatial density at block " + bin);
                assertEquals(demo[bin][1], scaled[bin][1], 0.02, "spatial width at block " + bin);
                rows.add(String.format(Locale.ROOT, "%d\t%d\t%.6f\t%.6f\t%.6f\t%.6f", fps, bin, demo[bin][0], gas[bin][0], demo[bin][1], gas[bin][1]));
            }
        }
        Path out = Path.of("notes/stream-jitter"); Files.createDirectories(out); Files.write(out.resolve("gas-profile.tsv"), rows);
        // Non-gas fuels retain their original rate and life even for faster weapons.
        for (int fuel : new int[] {0, 2, 3}) {
            var d = new FireStreamDrops.Drop(1, 1, fuel, Vec3.ZERO, new Vec3(speed, 0, 0));
            assertEquals(180, FireStreamDrops.rate(fuel, speed));
            assertEquals(FireStreamDrops.LIFE[fuel], d.life);
        }
    }

    private static double[][] gasProfile(double speed, int fps, double clock) {
        var sim = new FireStreamDrops(0x5EED);
        sim.source(1, FireStream.GAS, Vec3.ZERO, new Vec3(1, 0, 0), speed, true);
        double[][] sums = new double[10][5];
        double duration = 0;
        // Warm up past a full drop lifetime, then average six seconds' spatial profiles.
        for (int frame = 0; frame < fps * 7; frame++) {
            // Avoid sampling the same phase of the birth lattice at integer frame rates.
            double dt = (1 + 0.15 * Math.sin(frame * Math.sqrt(2))) / (fps * clock);
            sim.frame(dt, FireStreamJitterTest.AIR);
            if (frame < fps) continue;
            duration += dt;
            for (var d : sim.drops) {
                int bin = (int) Math.floor(d.position.x);
                if (bin < 0 || bin >= 10) continue;
                double[] s = sums[bin];
                s[0] += dt; s[1] += d.position.y * dt; s[2] += d.position.z * dt;
                s[3] += d.position.y * d.position.y * dt; s[4] += d.position.z * d.position.z * dt;
            }
        }
        double[][] result = new double[10][2];
        for (int bin = 0; bin < 10; bin++) {
            double[] s = sums[bin];
            result[bin][0] = s[0] / duration;
            result[bin][1] = Math.sqrt(Math.max(0, (s[3] + s[4]) / s[0] - Math.pow(s[1] / s[0], 2) - Math.pow(s[2] / s[0], 2)));
        }
        return result;
    }

    @Test void gasCurlStartsAtTheSameDistanceAndHasTheDemoShape() {
        Vec3 direction = new Vec3(Math.cos(Math.toRadians(5)), Math.sin(Math.toRadians(5)), 0);
        var demo = new FireStreamDrops(1); demo.wander = false;
        var gas = new FireStreamDrops(1); gas.wander = false;
        var a = new FireStreamDrops.Drop(1, 1, FireStream.GAS, Vec3.ZERO, direction.scale(20), direction, 20);
        var b = new FireStreamDrops.Drop(1, 1, FireStream.GAS, Vec3.ZERO, direction.scale(50), direction, 50);
        for (int step = 1; step <= 5000; step++) {
            demo.integrate(a, 0.0001);
            gas.integrate(b, 0.00004);
            assertEquals(a.position.x, b.position.x, 1e-10);
            assertEquals(a.position.y, b.position.y, 0.001);
            if (step < 1200) assertEquals(direction.y * 50, b.velocity.y, 1e-10, "no curl before 2.4 blocks");
        }
        assertEquals(10 * direction.x, b.position.x, 1e-10);
        assertEquals(10 * direction.y + 9 * 0.38 * 0.38 / 2, b.position.y, 0.001);
    }

    @Test void sweptHitEndsDropAndUsesDemoWallAndFloorPuffs() {
        for (Direction face : new Direction[] {Direction.NORTH, Direction.UP}) for (int fuel : new int[] {0, 1, 2, 3}) {
            var sim = new FireStreamDrops(6);
            sim.wander = false;
            var d = new FireStreamDrops.Drop(1, 5, fuel, Vec3.ZERO, new Vec3(0, 0, 20));
            sim.drops.add(d);
            int[] count = {0}, ended = {0};
            sim.frame(0.05, new FireStreamDrops.World() {
                public FireStreamDrops.Hit hit(Vec3 from, Vec3 to, int owner) {
                    assertEquals(Vec3.ZERO, from); assertEquals(5, owner);
                    assertTrue(to.z >= 1);
                    return new FireStreamDrops.Hit(from.lerp(to, 0.5), face);
                }
                public boolean wet(Vec3 from, Vec3 to, int f) { return false; }
                public void puff(FireStreamDrops.Drop drop, Vec3 at, int n, Vec3 v) { count[0] += n; }
                public void ended(FireStreamDrops.Drop drop, FireStreamDrops.Hit hit) { ended[0]++; }
            });
            assertEquals(face == Direction.UP ? fuel >= 2 ? 3 : 2 : 5, count[0]);
            assertEquals(1, ended[0]); assertTrue(sim.drops.isEmpty());
        }
    }

    @Test void waterOrRainKillsBeforeDrawingAnotherDrop() {
        var sim = new FireStreamDrops(7);
        sim.drops.add(new FireStreamDrops.Drop(1, 1, 2, Vec3.ZERO, new Vec3(0, 0, 20)));
        sim.frame(0.05, new FireStreamDrops.World() {
            public FireStreamDrops.Hit hit(Vec3 a, Vec3 b, int owner) { return null; }
            public boolean wet(Vec3 a, Vec3 b, int fuel) { return true; }
            public void puff(FireStreamDrops.Drop d, Vec3 at, int n, Vec3 v) { fail("no fire left in water"); }
        });
        assertTrue(sim.drops.isEmpty());
    }
}
