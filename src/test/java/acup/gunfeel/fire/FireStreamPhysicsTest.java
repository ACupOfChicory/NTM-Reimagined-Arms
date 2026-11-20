package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

class FireStreamPhysicsTest {
    @Test void positionsMatchDemoEulerFormulaIncludingGasCurl() throws Exception {
        List<String> rows = new ArrayList<>(List.of("fuel\tfps\ttime\tposition_error\tresult"));
        for (int fuel = 0; fuel < 4; fuel++) for (int fps : new int[] {60, 144, 260}) {
            var sim = new FireStreamDrops(1); sim.wander = false;
            Vec3 origin = new Vec3(-2.15, 1.2, 0), velocity = new Vec3(20 * Math.cos(Math.toRadians(5)), 20 * Math.sin(Math.toRadians(5)), 0.05);
            var d = new FireStreamDrops.Drop(1, 1, fuel, origin, velocity);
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
