package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

/** A casing's matrix puts a point of the model where ParticleSpentCasing.renderParticle's GL calls do. */
class CasingInstancesTest {
    // glTranslate, glScale(0.05), glRotate(180 - yaw, y), glRotate(-pitch, x), glScale(casing's): the last one first
    private static double[] gl(double x, double y, double z, double yaw, double pitch, double[] s, double[] p) {
        double a = Math.toRadians(-pitch), b = Math.toRadians(180 - yaw);
        double px = p[0] * s[0], py = p[1] * s[1], pz = p[2] * s[2];
        double y1 = py * Math.cos(a) - pz * Math.sin(a), z1 = py * Math.sin(a) + pz * Math.cos(a);
        double x2 = px * Math.cos(b) + z1 * Math.sin(b), z2 = -px * Math.sin(b) + z1 * Math.cos(b);
        return new double[] {x + 0.05 * x2, y + 0.05 * y1, z + 0.05 * z2};
    }

    @Test
    void thePoseIsNtms() {
        for (float yaw : new float[] {0, 37, 180, -125}) for (float pitch : new float[] {0, 20, -80, 270}) {
            Vector3f got = CasingInstances.pose(new Matrix4f(), 1, -2, 3, yaw, pitch, 1.5F, 1.5F, 2F).transformPosition(new Vector3f(0.4F, -0.7F, 1.1F));
            double[] want = gl(1, -2, 3, yaw, pitch, new double[] {1.5, 1.5, 2}, new double[] {0.4, -0.7, 1.1});
            assertEquals(want[0], got.x, 1e-5);
            assertEquals(want[1], got.y, 1e-5);
            assertEquals(want[2], got.z, 1e-5);
        }
    }
}
