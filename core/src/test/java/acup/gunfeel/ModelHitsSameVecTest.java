package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/** ModelHitsBase.same against 26.2's Vec3.equals, copied here as it is (on a stand-in with Vec3's three doubles). */
class ModelHitsSameVecTest {
    /** Vec3's fields and its equals, word for word from 26.2's net.minecraft.world.phys.Vec3. */
    record OldVec3(double x, double y, double z) {
        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }

            if (o instanceof OldVec3 vec3) {
                if (Double.compare(vec3.x, this.x) != 0) {
                    return false;
                } else {
                    return Double.compare(vec3.y, this.y) != 0 ? false : Double.compare(vec3.z, this.z) == 0;
                }
            } else {
                return false;
            }
        }

        @Override
        public int hashCode() {
            return 0;
        }
    }

    private static final double[] EDGES = {0.0, -0.0, 1.0, -1.0, Double.NaN, Double.longBitsToDouble(0x7ff8000000000001L),
            Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.MIN_VALUE, -Double.MIN_VALUE, Double.MAX_VALUE,
            0.1 + 0.2, 0.3, Math.nextUp(1.0)};

    @Test
    void sameAsVec3EqualsOnEdges() {
        int checked = 0;
        for (double ax : EDGES) for (double bx : EDGES) for (double y : new double[]{0.0, -0.0, Double.NaN}) {
            for (double bz : new double[]{0.5, -0.0, Double.NaN}) {
                var a = new Vec3d(ax, y, 0.5);
                var b = new Vec3d(bx, y, bz);
                boolean old = new OldVec3(ax, y, 0.5).equals(new OldVec3(bx, y, bz));
                assertEquals(old, ModelHitsBase.same(a, b), a + " " + b);
                assertEquals(old, a.equals(b), "the record's equals, as clip had it: " + a + " " + b);
                checked++;
            }
        }
        assertEquals(EDGES.length * EDGES.length * 9, checked);
    }

    @Test
    void sameOnTheFallbackAndSigns() {
        assertTrue(ModelHitsBase.same(ModelHitsBase.FALLBACK, new Vec3d(Double.NaN, Double.NaN, Double.NaN)));
        assertFalse(ModelHitsBase.same(new Vec3d(0.0, 0.0, 0.0), new Vec3d(-0.0, 0.0, 0.0)));
        assertTrue(ModelHitsBase.same(new Vec3d(1, 2, 3), new Vec3d(1, 2, 3)));
        assertFalse(ModelHitsBase.same(new Vec3d(1, 2, 3), new Vec3d(1, 2, Math.nextUp(3.0))));
    }
}
