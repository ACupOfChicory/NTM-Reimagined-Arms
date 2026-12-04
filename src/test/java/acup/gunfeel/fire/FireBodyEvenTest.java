package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import acup.gunfeel.ModelBox;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;

/**
 * A detailed body burns evenly over its outer skin (the owner 11-19: NTM's detailed mobs burnt as a fountain here and
 * there): a body, a head on it, a part within the body, and forty small parts over each other on its front.
 */
class FireBodyEvenTest {
    private static ModelBox box(String part, double x, double y, double z, double sx, double sy, double sz) {
        return new ModelBox(part, x, y, z, sx, 0, 0, 0, sy, 0, 0, 0, sz);
    }

    private static List<ModelBox> detailed() {
        List<ModelBox> l = new ArrayList<>();
        l.add(box("body", -0.3, 0.6, -0.2, 0.6, 0.8, 0.4));
        l.add(box("head", -0.25, 1.4, -0.25, 0.5, 0.5, 0.5));
        // within the body: none of its faces seen
        l.add(box("heart", -0.1, 0.9, -0.1, 0.2, 0.2, 0.2));
        // a cluster of small parts on the body's front, over each other
        for (int i = 0; i < 40; i++) l.add(box("spike", -0.05 + (i % 5) * 0.01, 1.0 + (i / 5) * 0.01, -0.25, 0.05, 0.05, 0.06));
        return l;
    }

    // the cells of an eighth of a block the points fell in: the most in one over the mean
    private static double spread(double[][] pts) {
        Long2IntOpenHashMap cells = new Long2IntOpenHashMap();
        for (double[] p : pts) cells.addTo((long) Math.floor(p[0] * 8) + 1000 << 40 | (long) Math.floor(p[1] * 8) + 1000 << 20 | (long) Math.floor(p[2] * 8) + 1000, 1);
        int[] c = cells.values().toIntArray();
        Arrays.sort(c);
        return c[c.length - 1] / (pts.length / (double) c.length);
    }

    private static boolean within(ModelBox b, double x, double y, double z) {
        return x > b.x() + 1e-4 && x < b.x() + b.ux() - 1e-4 && y > b.y() + 1e-4 && y < b.y() + b.vy() - 1e-4 && z > b.z() + 1e-4 && z < b.z() + b.wz() - 1e-4;
    }

    @Test
    void aDetailedBodyBurnsEvenlyOverItsOuterSkin() {
        List<ModelBox> boxes = detailed();
        FireBody body = FireBody.of(boxes);
        VoxelFire.Rng r = new VoxelFire.Rng(5);
        int n = 60_000;
        double[][] even = new double[n][], area = new double[n][];
        FireBody.frame(0);
        for (int i = 0; i < n; i++) {
            double[] out = new double[6];
            assertTrue(body.even(1, 0, r, out));
            even[i] = out;
            double[] a = new double[6];
            body.sample(r.next(), r.next(), r.next(), a);
            area[i] = a;
        }
        // just out of its face, no point is within another part (the heart's, the faces the head and body share)
        int inside = 0;
        for (double[] p : even) {
            double x = p[0] + p[3] * 0.02, y = p[1] + p[4] * 0.02, z = p[2] + p[5] * 0.02;
            for (ModelBox b : boxes) if (within(b, x, y, z)) {
                inside++;
                break;
            }
        }
        assertEquals(0, inside);
        double byArea = spread(area), evenly = spread(even);
        assertTrue(byArea > 6, () -> "the parts' faces by their area: " + byArea);
        assertTrue(evenly < 2.5, () -> "evenly over its skin: " + evenly + " (by area " + byArea + ")");
        FireBody.clearSkins();
    }

    @Test
    void aSkinIsMadeOneBodyAFrame() {
        FireBody a = FireBody.of(detailed()), b = FireBody.of(detailed());
        VoxelFire.Rng r = new VoxelFire.Rng(9);
        double[] out = new double[6];
        FireBody.frame(100);
        assertTrue(a.even(2, 100, r, out));
        // the second body waits for the next frame (its faces by area meanwhile)
        assertTrue(!b.even(3, 100, r, out));
        FireBody.frame(101);
        assertTrue(b.even(3, 101, r, out));
        FireBody.clearSkins();
    }
}
