package acup.ntmarms.smoke.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import acup.ntmarms.smoke.SmokeCloud;
import acup.ntmarms.smoke.SmokeGrid;

/**
 * The clouds a version draws as slices ({@link SmokeSliceMesh}), kept built from frame to frame. A cloud is built anew when
 * it steps, when the axis nearest to the view changes and when the eye has moved: it hides what is behind it as the
 * raymarch's does from where it is looked at. The version gives the light and draws the quads.
 */
public final class SmokeSliceSet {
    /** How lit smoke in a block of the world is, 0..1. */
    public interface Light {
        float at(int x, int y, int z);
    }

    // the light the colours were built with is looked up again this often (ticks)
    private static final int RELIGHT = 100;

    /**
     * One cloud's quads. shade: the cells' light and spots, looked up again with RELIGHT; stamp: the grid's contentHash they
     * were built from; age: the tick they were last found to still fit; eye: where they are looked at from; cover: the quads
     * that give their depth ({@link SmokeSliceCover}).
     */
    public record Built(SmokeCloud cloud, int age, int axis, long stamp, double eyeX, double eyeY, double eyeZ, SmokeShade shade, SmokeSliceMesh.Mesh mesh,
            int[] cover) {
        // the eye has moved enough to see the slices at another angle: a thirtieth of the way to the cloud
        boolean seenElsewhere(double x, double y, double z) {
            double far = Math.max(4, SmokeCopies.distance(cloud, x, y, z)), dx = x - eyeX, dy = y - eyeY, dz = z - eyeZ;
            return (dx * dx + dy * dy + dz * dz) * 900 > far * far;
        }
    }

    private final Map<Integer, Built> built = new HashMap<>();
    private final Light light;

    public SmokeSliceSet(Light light) {
        this.light = light;
    }

    /** Forgets them all. */
    public void clear() {
        built.clear();
    }

    /** These clouds' quads seen from x, y, z along the look, in the clouds' order, those without any left out; the other clouds' are forgotten. */
    public List<Built> gather(List<? extends SmokeCloud> clouds, double x, double y, double z, double lookX, double lookY, double lookZ) {
        if (clouds.isEmpty()) {
            built.clear();
            return List.of();
        }
        Set<Integer> keep = new HashSet<>();
        List<Built> draw = new ArrayList<>();
        for (SmokeCloud c : clouds) {
            keep.add(c.id);
            Built b = built.get(c.id);
            int axis = SmokeSliceMesh.axis(c.grid, c.baseX(), c.baseY(), c.baseZ(), x, y, z, lookX, lookY, lookZ, b == null ? -1 : b.axis);
            int age = c.grid.age();
            boolean lit = b != null && b.cloud == c && b.age / RELIGHT == age / RELIGHT;
            if (!lit || b.axis != axis) {
                built.put(c.id, b = build(c, axis, x, y, z, lit ? b.shade : null));
            } else if (b.age != age) {
                // a tick on: rebuilt only if a density changed or it is seen from elsewhere (a cloud holding still for its
                // 20 s before a player standing still costs nothing)
                long stamp = c.grid.contentHash();
                b = stamp == b.stamp && !b.seenElsewhere(x, y, z) ? new Built(c, age, b.axis, stamp, b.eyeX, b.eyeY, b.eyeZ, b.shade, b.mesh, b.cover)
                        : build(c, axis, x, y, z, b.shade);
                built.put(c.id, b);
            }
            if (b.mesh.count() > 0) draw.add(b);
        }
        built.keySet().retainAll(keep);
        return draw;
    }

    // lit cell by cell, as the volume
    private Built build(SmokeCloud c, int axis, double x, double y, double z, SmokeShade had) {
        SmokeGrid g = c.grid;
        int bx = c.baseX(), by = c.baseY(), bz = c.baseZ();
        SmokeShade shade = had != null ? had : new SmokeShade(bx, by, bz, (i, j, k) -> light.at(bx + i, by + j, bz + k));
        SmokeSliceMesh.Mesh m = SmokeSliceMesh.build(g, axis, c.kind().rgb(), shade, x - bx, y - by, z - bz);
        return new Built(c, g.age(), axis, g.contentHash(), x, y, z, shade, m, SmokeSliceCover.quads(m, axis, x - bx, y - by, z - bz));
    }
}
