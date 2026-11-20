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

/** Production particles under delayed remote packets and a swinging nozzle, without a renderer. */
class FireStreamJitterTest {
    static final FireStreamDrops.World AIR = new FireStreamDrops.World() {
        public FireStreamDrops.Hit hit(Vec3 a, Vec3 b, int owner) { return null; }
        public boolean wet(Vec3 a, Vec3 b, int fuel) { return false; }
        public void puff(FireStreamDrops.Drop d, Vec3 at, int count, Vec3 v) { }
    };
    private static Vec3 dir(double t, boolean swing) {
        double yaw = swing ? Math.toRadians(30) * Math.sin(2 * Math.PI * t) : 0;
        return new Vec3(Math.sin(yaw), 0, Math.cos(yaw));
    }
    private static Vec3 muzzle(double t, boolean swing) {
        Vec3 d = dir(t, swing);
        return d.add(-0.28 * d.z, 0, 0.28 * d.x);
    }
    private record Result(FireStreamProbe.Summary summary, long teleports, long shared, int hits) { }
    private static Result simulate(int fuel, int fps, int lag, boolean swing, double distance, boolean mob) {
        var sim = new FireStreamDrops(0x5EED);
        var c = new FireStreamProbe.Capture();
        double speed = fuel == FireStream.GAS ? FlamerArc.GAS_SPEED * 20 : 20;
        int[] hits = {0};
        FireStreamDrops.World world = new FireStreamDrops.World() {
            public FireStreamDrops.Hit hit(Vec3 a, Vec3 b, int owner) {
                double z = 1 + distance;
                if (a.z < z && b.z >= z) {
                    hits[0]++;
                    return new FireStreamDrops.Hit(a.lerp(b, (z - a.z) / (b.z - a.z)), mob ? null : Direction.NORTH);
                }
                return null;
            }
            public boolean wet(Vec3 a, Vec3 b, int kind) { return false; }
            public void puff(FireStreamDrops.Drop d, Vec3 at, int count, Vec3 v) { }
            public void ended(FireStreamDrops.Drop d, FireStreamDrops.Hit h) { c.ended(d); }
        };
        int packet = 0;
        long teleports = 0, shared = 0;
        FireStreamProbe.Frame previous = null;
        for (int frame = 0; frame < fps * 3; frame++) {
            double t = frame / (double) fps;
            boolean sample = t >= 1;
            if (sample) c.begin(1.0 / fps);
            // A packet becomes visible 1 or 2 ticks after firing; lag=0 alternates those delays.
            while (packet / 20.0 + (lag == 0 ? 1 + packet % 2 : lag) / 20.0 <= t + 1e-9) {
                double fired = packet++ / 20.0;
                sim.packet(7, fuel, muzzle(t, swing), dir(fired, swing), speed);
                if (sample) c.bullet(packet);
            }
            var e = sim.emitters.get(7);
            if (e != null) e.muzzle = muzzle(t, swing);
            long born = sim.emitted, tongues = sim.tongues;
            sim.frame(1.0 / fps, world);
            if (!sample) continue;
            Vec3 m = muzzle(t, swing), d = dir(t, swing);
            c.geometry(m.x, m.y, m.z, d.x, d.y, d.z, Double.isFinite(distance) ? distance : 8);
            c.rates(sim.emitted - born, sim.tongues - tongues);
            sim.drops.forEach(c::drop);
            c.end();
            var now = c.frames.getLast();
            var metrics = FireStreamProbe.measure(previous, now);
            teleports += metrics.teleports(); shared += metrics.shared(); previous = now;
        }
        return new Result(c.summary(), teleports, shared, hits[0]);
    }
    private static String row(int fuel, int fps, int lag, boolean swing, String target, Result r) {
        return String.format(Locale.ROOT, "%s\t%d\t%d\t%s\t%s\t%d\t%d\t%s", fuel == FireStream.GAS ? "gas" : "napalm",
                fps, lag, swing, target, r.teleports, r.shared, r.summary.tsv());
    }
    @Test void packetsAndSwingNeverRelocateDrops() throws Exception {
        List<String> rows = new ArrayList<>(List.of("fuel\tfps\tlag_ticks\tswing\ttarget\tteleports\tshared\t" +
                FireStreamProbe.HEADER.substring(FireStreamProbe.HEADER.indexOf("frames"), FireStreamProbe.HEADER.indexOf("\tcheck"))));
        List<String> failures = new ArrayList<>();
        for (int fuel : new int[] {FireStream.GAS, FireStream.NAPALM}) for (int fps : new int[] {60, 144, 260}) {
            for (int lag : new int[] {0, 1, 2}) for (boolean swing : new boolean[] {false, true}) {
                Result r = simulate(fuel, fps, lag, swing, Double.POSITIVE_INFINITY, false);
                rows.add(row(fuel, fps, lag, swing, "air", r));
                if (r.teleports != 0 || r.shared == 0 || r.summary.gapP95() > (fuel == FireStream.GAS ? 0.30 : 0.13)
                        || Math.abs(r.summary.dropsPerSecond() - 180) > 1) failures.add(rows.getLast());
            }
            for (double distance : new double[] {0.5, 1, 2, 3, 4, 5, -1}) {
                Result r = simulate(fuel, fps, 2, false, distance < 0 ? 1 : distance, distance < 0);
                rows.add(row(fuel, fps, 2, false, distance < 0 ? "mob1" : "wall" + distance, r));
                double expected = 180 / (fuel == FireStream.GAS ? FlamerArc.GAS_SPEED * 20 : 20);
                if (r.teleports != 0 || r.hits == 0 || r.summary.corePerBlock() < expected * 0.7) failures.add(rows.getLast());
            }
        }
        Path out = Path.of("notes/stream-jitter"); Files.createDirectories(out);
        Files.write(out.resolve("drops-network.tsv"), rows);
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }
    @Test void inputStartsImmediatelyAndReleaseDoesNotStopFlyingDrops() {
        var sim = new FireStreamDrops(1);
        var source = sim.source(1, 2, Vec3.ZERO, new Vec3(0, 0, 1), 20, true);
        sim.frame(1.0 / 60, AIR);
        assertEquals(3, sim.emitted);
        var oldest = sim.drops.getFirst();
        double z = oldest.position.z;
        source.firing = false;
        sim.frame(1.0 / 60, AIR);
        assertEquals(3, sim.emitted);
        assertTrue(oldest.position.z > z);
        assertEquals(1, oldest.id);
    }
    @Test void twoShootersKeepDifferentMuzzlesAndIdentities() {
        var sim = new FireStreamDrops(2);
        sim.packet(1, 2, new Vec3(-2, 0, 0), new Vec3(0, 0, 1), 20);
        sim.packet(2, 2, new Vec3(2, 0, 0), new Vec3(0, 0, 1), 20);
        sim.frame(0.05, AIR);
        assertEquals(18, sim.drops.size());
        assertEquals(18, sim.drops.stream().map(d -> d.id).distinct().count());
        assertEquals(9, sim.emitters.get(1).emitted);
        assertEquals(9, sim.emitters.get(2).emitted);
        assertTrue(sim.drops.stream().filter(d -> d.owner == 1).allMatch(d -> d.origin.x == -2));
        assertTrue(sim.drops.stream().filter(d -> d.owner == 2).allMatch(d -> d.origin.x == 2));
        var oldest = sim.drops.getFirst();
        Vec3 p = oldest.position;
        sim.packet(1, 1, new Vec3(100, 0, 0), new Vec3(1, 0, 0), 50);
        sim.frame(0.01, AIR);
        assertEquals(2, oldest.fuel);
        assertTrue(oldest.position.distanceTo(p) < 0.3);
    }
    @Test void probeUsesAdjacentPersistentIdsAndVelocityBound() {
        var c = new FireStreamProbe.Capture();
        c.geometry(0, 0, 0, 0, 0, 1, 1);
        c.begin(0.1); c.cube(1, 0, false, 0, 0, 0, 1, 2); c.end();
        c.begin(0.1); c.cube(1, 0, false, 0, 0, 0.25, 1, 2); c.end();
        assertEquals(0, FireStreamProbe.measure(c.frames.get(0), c.frames.get(1)).teleports());
        c.begin(0.1); c.cube(1, 0, false, 0, 0, 0.51, 1, 2); c.end();
        assertEquals(1, FireStreamProbe.measure(c.frames.get(1), c.frames.get(2)).teleports());
        assertEquals(0, FireStreamProbe.measure(c.frames.get(0), c.frames.get(2)).shared());
    }
}
