package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Matrix3f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

// Where the run takes a long gun on the screen: x over the depth, its edge at 1.245 (16:9, a field of view of 70).
class RunPlaceTest {
    private static final float EDGE = 1.245F;

    // the leftmost the muzzle and the middle go over the run's cycle; the gun's middle at rest and its length, as measured
    private static float[] left(float length, float x, float y, float z) {
        Vector3f mid = new Vector3f(x, y, z), front = new Vector3f(x, y, z - length / 2F), pivot = new Vector3f();
        float run = WalkSprintBase.runLength(length, WalkSprintBase.runMiddle(mid, front, pivot));
        float muzzle = Float.MAX_VALUE, middle = Float.MAX_VALUE;
        for (float u = 0F; u < 1F; u += 0.02F) {
            var w = new WalkSprintBase.Walker();
            w.w = new WalkSprintBase.Pose(0F, 0F, 0F, 0F, 0F, 0F);
            w.s = WalkSprintBase.sprint(u, 0F, false, 1F);
            w.shift(WalkSprintBase.DROP, 0F, 0F, length, run);
            Matrix3f turn = new Matrix3f().rotateZ((float) Math.toRadians(w.s.roll())).rotateY((float) Math.toRadians(w.s.yaw())).rotateX((float) Math.toRadians(w.s.pitch()));
            Vector3f m = front.sub(pivot, new Vector3f()).mul(turn).add(pivot).add(w.x, w.y, w.z);
            assertTrue(m.z < 0F, "the muzzle stays before the eye");
            muzzle = Math.min(muzzle, m.x / -m.z);
            middle = Math.min(middle, (pivot.x + w.x) / -(pivot.z + w.z));
        }
        return new float[] {muzzle, middle};
    }

    @Test
    void noGunGoesOffTheLeftEdge() {
        // the carbine, the Fat Man, the G3, the Tesla Cannon, the Stinger, the Fliegerfaust
        float[][] guns = {{8.06F, 0.72F, -0.77F, -1.37F}, {7.87F, 0.72F, -0.9F, -1.24F}, {9.38F, 0.6F, -0.9F, -2.53F}, {12F, 1.1F, -0.3F, -2.42F},
                {30.42F, 1.2F, -1.9F, 1.56F}, {22.27F, 1.4F, -1.7F, 1.46F}};
        for (float[] g : guns) {
            float[] l = left(g[0], g[1], g[2], g[3]);
            assertTrue(l[0] > -0.9F * EDGE, g[0] + " long: its muzzle at " + l[0]);
            assertTrue(l[1] > -0.35F, g[0] + " long: its middle at " + l[1]);
        }
    }

    @Test
    void aGunWellBeforeTheEyeRunsByItsWholeLength() {
        // the SPAS-12 and the GL-54
        for (float[] g : new float[][] {{5.5F, 0.6F, -0.7F, -2.83F}, {4.2F, 1.05F, -1F, -2.33F}}) {
            Vector3f mid = new Vector3f(g[1], g[2], g[3]), at = WalkSprintBase.runMiddle(mid, new Vector3f(g[1], g[2], g[3] - g[0] / 2F), new Vector3f());
            assertEquals(mid, at);
            assertEquals(g[0], WalkSprintBase.runLength(g[0], at));
        }
    }
}
