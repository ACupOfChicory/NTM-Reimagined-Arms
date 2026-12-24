package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

// NTM draws the left-hander's gun in a mirrored frame (scale -1, 1, 1): it lags behind the camera to the same side of
// the screen as the right-hander's all the same.
class LeftHandSwayTest {
    // as WeaponSway puts it on the pose
    static Matrix4f put(Matrix4f pose, WeaponSwayMath.Turn t) {
        return pose.translate(t.x(), 0, 0).rotateX((float) Math.toRadians(t.pitch())).rotateY((float) Math.toRadians(t.yaw()))
                .rotateZ((float) Math.toRadians(t.roll()));
    }

    @Test
    void bothHandsLagToTheSameSide() {
        for (float pitch : new float[] {-30, 0, 12}) for (float yaw : new float[] {-220, -45, -3, 0, 3, 45, 220}) for (float aiming : new float[] {0, 0.4F, 1}) {
            WeaponSwayMath.Turn turn = WeaponSwayMath.sample(pitch, yaw, aiming);
            Matrix4f right = put(new Matrix4f(), turn.forHand(false)), left = put(new Matrix4f().scale(-1, 1, 1), turn.forHand(true));
            // the grip, the muzzle and the sight of a gun in its own frame
            for (Vector3f p : new Vector3f[] {new Vector3f(0.4F, -0.4F, 0.7F), new Vector3f(0.3F, -0.25F, 1.9F), new Vector3f(0.4F, -0.1F, 1F)}) {
                Vector3f rest = new Vector3f(-p.x, p.y, p.z);
                // the left-hander's gun, at rest the mirrored picture, moves as a right-hander's standing there would
                Vector3f want = right.transformPosition(new Vector3f(rest)), got = left.transformPosition(new Vector3f(p));
                assertTrue(want.distance(got) < 1e-5F, "pitch " + pitch + ", yaw " + yaw + ": " + want + " and " + got);
            }
        }
    }

    @Test
    void theRightHandIsAsItWas() {
        WeaponSwayMath.Turn turn = WeaponSwayMath.sample(10, 45, 0);
        assertSame(turn, turn.forHand(false));
    }
}
