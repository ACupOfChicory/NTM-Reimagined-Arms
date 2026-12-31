package acup.ntmarms.smoke.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;

import org.junit.jupiter.api.Test;

import acup.ntmarms.smoke.SmokeCloud;
import acup.ntmarms.smoke.SmokeGrid;
import acup.ntmarms.smoke.SmokeKind;

/** The slices as 26.2 kept them by itself (SmokeSlices.gather and build, word for word but for the vectors) and as core does. */
class SmokeSliceSetSameTest {
    private static final class Cloud extends SmokeCloud {
        Cloud(int id, SmokeKind kind, long seed, int x, int y, int z) {
            super(id, new SmokeGrid(kind, seed, 1F, 0.2F, 1F, 0F, 0F), x, y, z, 0L, 1F, 0.2F, 1F);
            grid.scan((i, j, k) -> j < grid.oy());
            grid.place();
        }
    }

    private record Vec(double x, double y, double z) {
        double distanceToSqr(Vec o) {
            double dx = o.x - x, dy = o.y - y, dz = o.z - z;
            return dx * dx + dy * dy + dz * dz;
        }
    }

    // the world's light, changing with time: a cloud keeps what it looked up until it looks again
    private int time;

    private float light(int x, int y, int z) {
        return (Math.floorMod(x * 31 + y * 17 + z * 7 + time / 40, 16)) / 15F;
    }

    private final class Old {
        final Map<Integer, Built> BUILT = new HashMap<>();
        static final int RELIGHT = 100;

        record Built(Cloud cloud, int age, int axis, long stamp, Vec eye, SmokeShade shade, float[] corners, int[] colours, float[] shades, int count, int[] cover) {
            boolean seenElsewhere(Vec cam) {
                double far = Math.max(4, SmokeCopies.distance(cloud, cam.x, cam.y, cam.z));
                return cam.distanceToSqr(eye) * 900 > far * far;
            }
        }

        List<Built> gather(List<Cloud> near, Vec cam, Vec look) {
            if (near.isEmpty()) {
                if (!BUILT.isEmpty()) BUILT.clear();
                return List.of();
            }
            java.util.Set<Integer> keep = new java.util.HashSet<>();
            List<Built> draw = new ArrayList<>();
            for (Cloud c : near) {
                keep.add(c.id);
                Built b = BUILT.get(c.id);
                int axis = SmokeSliceMesh.axis(c.grid, c.baseX(), c.baseY(), c.baseZ(), cam.x, cam.y, cam.z, look.x, look.y, look.z, b == null ? -1 : b.axis);
                int age = c.grid.age();
                if (b == null || b.cloud != c || b.axis != axis || b.age / RELIGHT != age / RELIGHT) {
                    b = build(c, axis, cam, b != null && b.cloud == c && b.age / RELIGHT == age / RELIGHT ? b.shade : null);
                    BUILT.put(c.id, b);
                } else if (b.age != age) {
                    long stamp = c.grid.contentHash();
                    b = stamp == b.stamp && !b.seenElsewhere(cam) ? new Built(c, age, b.axis, stamp, b.eye, b.shade, b.corners, b.colours, b.shades, b.count, b.cover) : build(c, axis, cam, b.shade);
                    BUILT.put(c.id, b);
                }
                if (b.count > 0) draw.add(b);
            }
            BUILT.keySet().retainAll(keep);
            return draw;
        }

        Built build(Cloud c, int axis, Vec eye, SmokeShade had) {
            SmokeGrid g = c.grid;
            SmokeShade shade = had;
            if (shade == null) shade = new SmokeShade(c.baseX(), c.baseY(), c.baseZ(), (x, y, z) -> light(c.baseX() + x, c.baseY() + y, c.baseZ() + z));
            SmokeSliceMesh.Mesh m = SmokeSliceMesh.build(g, axis, c.kind().rgb(), shade, eye.x - c.baseX(), eye.y - c.baseY(), eye.z - c.baseZ());
            return new Built(c, g.age(), axis, g.contentHash(), eye, shade, m.corners(), m.colours(), m.shades(), m.count(),
                    SmokeSliceCover.quads(m, axis, eye.x - c.baseX(), eye.y - c.baseY(), eye.z - c.baseZ()));
        }
    }

    @Test
    void sameQuads() {
        SplittableRandom dice = new SplittableRandom(5);
        Old old = new Old();
        SmokeSliceSet now = new SmokeSliceSet(this::light);
        List<Cloud> all = new ArrayList<>();
        Map<Integer, Object[]> last = new HashMap<>();
        int drawn = 0, kept = 0, id = 0;
        double x = 0, y = 70, z = 0;
        for (int frame = 0; frame < 700; frame++) {
            // some frames share a tick; the eye stands for a while, walks, and now and then is somewhere else
            boolean tick = frame % 3 != 0;
            if (tick) {
                time++;
                for (Cloud c : all) c.grid.step();
            }
            if (frame % 90 == 0 && all.size() < 5) all.add(new Cloud(id++, id % 2 == 0 ? SmokeKind.WP : SmokeKind.SMOKE, dice.nextLong(), dice.nextInt(-20, 20), 68, dice.nextInt(-20, 20)));
            // another cloud under the same number
            if (frame == 400) all.set(1, new Cloud(all.get(1).id, SmokeKind.SMOKE, 9L, 5, 68, 5));
            if (frame % 200 > 120) x += 0.3;
            if (frame % 150 == 149) z = dice.nextDouble(-40, 40);
            List<Cloud> near = new ArrayList<>(all);
            if (frame % 170 > 150) near.remove(0);
            if (frame == 650) near.clear();
            Vec look = new Vec(Math.cos(frame / 50.0), 0, Math.sin(frame / 50.0));
            List<Old.Built> a = old.gather(near, new Vec(x, y, z), look);
            List<SmokeSliceSet.Built> b = now.gather(near, x, y, z, look.x, look.y, look.z);
            assertEquals(a.size(), b.size(), "frame " + frame);
            for (int i = 0; i < a.size(); i++) {
                Old.Built o = a.get(i);
                SmokeSliceSet.Built n = b.get(i);
                String what = "frame " + frame + ", cloud " + i;
                assertSame(o.cloud, n.cloud(), what);
                assertEquals(o.axis, n.axis(), what);
                assertEquals(o.count, n.mesh().count(), what);
                drawn++;
                // kept as it was by both, or built anew by both
                Object[] was = last.put(o.cloud.id, new Object[] {o.corners, n.mesh()});
                boolean same = was != null && was[1] == n.mesh();
                assertEquals(was != null && was[0] == o.corners, same, what + ": kept");
                if (same) {
                    kept++;
                    continue;
                }
                assertArrayEquals(o.corners, n.mesh().corners(), what);
                assertArrayEquals(o.colours, n.mesh().colours(), what);
                assertArrayEquals(o.shades, n.mesh().shades(), what);
                assertArrayEquals(o.cover, n.cover(), what);
            }
        }
        // built as seldom as before: neither every frame nor once
        assertTrue(drawn > 1000 && kept > 100 && drawn - kept > 100, "drawn " + drawn + ", of them kept as they were " + kept);
    }
}
