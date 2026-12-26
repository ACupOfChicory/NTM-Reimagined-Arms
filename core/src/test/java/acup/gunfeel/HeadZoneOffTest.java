package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

/** How far a point is from a head cut by planes: 0 in it, never less than to the nearest of its points, and near that. */
class HeadZoneOffTest {
    @Test
    void theNearestPoint() {
        // a turned box, a slanted plane off its corner
        double c = Math.cos(0.6), s = Math.sin(0.6);
        var zone = new HeadZone(new ModelBox("head", 1, 2, 3, 0.5 * c, 0, 0.5 * s, 0, 0.5, 0, -0.5 * s, 0, 0.5 * c),
                List.of(new HeadZone.Plane(0, 1, 0.5, -(2.2 + 1.7))));
        Random r = new Random(5);
        var in = new java.util.ArrayList<Vec3d>();
        while (in.size() < 4000) {
            var p = zone.box().point(r.nextDouble(), r.nextDouble(), r.nextDouble());
            if (zone.contains(p.x(), p.y(), p.z())) in.add(p);
        }
        for (var p : in) assertEquals(0, zone.off(p));
        for (int i = 0; i < 500; i++) {
            var p = new Vec3d(r.nextDouble() * 3, 1 + r.nextDouble() * 3, 2 + r.nextDouble() * 3);
            double least = in.stream().mapToDouble(p::distanceTo).min().orElseThrow(), off = zone.off(p);
            assertTrue(off > least - 0.08 && off < least * 1.25 + 0.01, p + ": " + off + " of " + least);
        }
    }
}
