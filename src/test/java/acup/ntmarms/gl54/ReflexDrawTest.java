package acup.ntmarms.gl54;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import acup.ntmarms.Vec3d;

// Where the aim marker lands on the pane: the ray from the eye with the hand's slopes crossing the pane's plane.
class ReflexMarksTest {
    // a pane 2 wide and 1 high, upright, in the plane z = -3 of the hand's space, its corner (u = 0, v = 0) at (-1, -0.5, -3);
    // identity pose: the model's space is the view's
    static Gl54Reflex pane() {
        double[][] corners = {{-1, -0.5, -3}, {1, -0.5, -3}, {1, 0.5, -3}, {-1, 0.5, -3}};
        double[][] uv = {{0, 0}, {1, 0}, {1, 1}, {0, 1}};
        return new Gl54Reflex(true, corners, uv, new double[] {-1, -0.5, -3}, new double[] {1, 0, 0}, 2.0, new double[] {0, 1, 0}, 1.0,
                new double[] {0, 0, 1}, new double[] {0, 0, 0});
    }

    @Test
    void theSlopeOfZeroLandsWhereTheViewAxisCrossesThePane() {
        double[] at = ReflexMarks.markerAt(pane(), new Matrix4f(), 0, 0);
        assertNotNull(at);
        assertEquals(1.0, at[0], 1e-6);
        assertEquals(0.5, at[1], 1e-6);
    }

    @Test
    void aSlopeMovesItByTheSlopeTimesTheDepth() {
        // 0.1 to the side and 0.2 up over a depth of 3: 0.3 and 0.6 on the pane
        double[] at = ReflexMarks.markerAt(pane(), new Matrix4f(), 0.1, 0.2);
        assertEquals(1.0 + 0.3, at[0], 1e-5);
        assertEquals(0.5 + 0.6, at[1], 1e-5);
    }

    @Test
    void theSameWorldDirectionLandsWhereTheGunIsNotAndTurningTheViewSlidesItTheOtherWay() {
        // the world direction is fixed; when the view turns by an angle d to the left the direction's slope grows by about tan(d)
        double before = ReflexMarks.markerAt(pane(), new Matrix4f(), Math.tan(Math.toRadians(2)), 0)[0];
        double after = ReflexMarks.markerAt(pane(), new Matrix4f(), Math.tan(Math.toRadians(7)), 0)[0];
        assertEquals(3.0 * (Math.tan(Math.toRadians(7)) - Math.tan(Math.toRadians(2))), after - before, 1e-5);
    }

    @Test
    void aPaneSeenEdgeOnIsNone() {
        Gl54Reflex edge = new Gl54Reflex(true, new double[0][], new double[0][], new double[] {0, 0, -3}, new double[] {1, 0, 0}, 1.0, new double[] {0, 0, 1}, 1.0,
                new double[] {0, 1, 0}, new double[] {0, 0, 0});
        // normal along y, the ray runs flat: parallel
        assertNull(ReflexMarks.markerAt(edge, new Matrix4f(), 0.5, 0));
    }

    @Test
    void aPaneBehindTheEyeIsNone() {
        Gl54Reflex behind = new Gl54Reflex(true, new double[0][], new double[0][], new double[] {0, 0, 3}, new double[] {1, 0, 0}, 1.0, new double[] {0, 1, 0}, 1.0,
                new double[] {0, 0, 1}, new double[] {0, 0, 0});
        assertNull(ReflexMarks.markerAt(behind, new Matrix4f(), 0, 0));
    }

    private static final class Points implements ReflexMarks.Probe {
        final Map<String, Object> seen = new HashMap<>();

        @Override
        public void point(String name, Vector3f view) {
            seen.put(name, new Vector3f(view));
        }

        @Override
        public void numbers(String name, float... values) {
            seen.put(name, values);
        }
    }

    // every quad has its four corners, all of them on the pane, in the pane's plane
    private static int written(ReflexMarks marks) {
        int[] n = {0};
        marks.write((x, y, z, argb) -> {
            assertEquals(-3F, z, 1e-5F);
            assertTrue(Math.abs(x) <= 1.02F && Math.abs(y) <= 0.52F, x + " " + y);
            n[0]++;
        });
        assertEquals(marks.corners(), n[0]);
        assertEquals(0, n[0] % 4);
        return n[0];
    }

    private static ReflexMarks.Hints hints(float range, Vec3d target) {
        return new ReflexMarks.Hints(range, 0, target, new Vec3d(0, 0, 0), new Quaternionf(), 0L);
    }

    @Test
    void fromTheHipThereIsOnlyTheDot() {
        Points at = new Points();
        int dot = written(new ReflexMarks(pane(), new Matrix4f(), 70F, 70F, null, at));
        assertTrue(dot > 4);
        assertEquals(0F, ((Vector3f) at.seen.get("dot")).x, 1e-6F);
        assertFalse(at.seen.containsKey("marker"));
        // aimed with nothing found: the dashes come to it, no ring
        assertTrue(written(new ReflexMarks(pane(), new Matrix4f(), 70F, 70F, hints(Float.NaN, null), at)) > dot);
        assertFalse(at.seen.containsKey("marker"));
    }

    @Test
    void theRingStandsAboveTheDotForAPointAhead() {
        Points at = new Points();
        written(new ReflexMarks(pane(), new Matrix4f(), 70F, 70F, hints(40F, new Vec3d(0, 0, -40)), at));
        Vector3f ring = (Vector3f) at.seen.get("marker");
        assertEquals(0F, ring.x, 1e-3F);
        assertTrue(ring.y > 0F, "the barrel is raised for the drop: " + ring);
        assertEquals(1F, ((float[]) at.seen.get("aim"))[2]);
    }
}
