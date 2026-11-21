package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.SplittableRandom;

import org.junit.jupiter.api.Test;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

// Core's muzzle turn (AiGunnerBase.turn) is the game's Vec3.xRot(pitch).yRot(yaw) bit for bit, at the edge angles and
// any turn of a mob; the crouching eye core takes (Stance.CROUCH_EYE) is AiPose.CROUCH_SIZE's.
class AiGunnerMuzzleTest {
    private static void same(double x, double y, double z, float xRot, float yRot) {
        float pitch = (float) Math.toRadians(-xRot), yaw = (float) Math.toRadians(-yRot);
        Vec3 game = new Vec3(x, y, z).xRot(pitch).yRot(yaw);
        double[] out = new double[3];
        AiGunnerBase.turn(x, y, z, pitch, yaw, out);
        String at = x + " " + y + " " + z + " at " + xRot + " " + yRot;
        assertEquals(Double.doubleToRawLongBits(game.x), Double.doubleToRawLongBits(out[0]), () -> "x " + at);
        assertEquals(Double.doubleToRawLongBits(game.y), Double.doubleToRawLongBits(out[1]), () -> "y " + at);
        assertEquals(Double.doubleToRawLongBits(game.z), Double.doubleToRawLongBits(out[2]), () -> "z " + at);
    }

    @Test
    void theTurnAtTheEdgeAngles() {
        float[] edges = {0F, -0F, 90F, -90F, 180F, -180F, 45F, -45F, 135F, -135F, 270F, -270F, 360F, 89.99F, -89.99F, 179.99F, -179.99F};
        for (float p : edges) for (float y : edges) same(0.05, -0.0625, 0.75, p, y);
        // and Mth's own sine at the edge angles, as core reads them
        for (float a : edges) {
            float r = (float) Math.toRadians(-a);
            assertEquals(Float.floatToRawIntBits(Mth.sin(r)), Float.floatToRawIntBits(acup.gunfeel.GameMath.sin(r)), () -> "sin " + a);
            assertEquals(Float.floatToRawIntBits(Mth.cos(r)), Float.floatToRawIntBits(acup.gunfeel.GameMath.cos(r)), () -> "cos " + a);
        }
    }

    @Test
    void theTurnOfAnyMob() {
        SplittableRandom r = new SplittableRandom(20261122);
        for (int i = 0; i < 300_000; i++) {
            float xRot = (float) r.nextDouble(-90, 90), yRot = (float) r.nextDouble(-540, 540);
            same(r.nextDouble(-1, 1), r.nextDouble(-1, 1), r.nextDouble(-1, 2), xRot, yRot);
        }
        for (int p = -9000; p <= 9000; p += 25) for (int y = -18000; y <= 18000; y += 125) same(0.1, -0.08, 0.6, p / 100F, y / 100F);
    }

    @Test
    void theCrouchingEyeIsAiPoses() {
        assertEquals(Float.floatToRawIntBits(AiPose.CROUCH_SIZE.eyeHeight()), Float.floatToRawIntBits(Stance.CROUCH_EYE));
        double game = AiPose.CROUCH_SIZE.eyeHeight() - AiGunnerBase.MUZZLE_DROP, core = Stance.CROUCH_EYE - AiGunnerBase.MUZZLE_DROP;
        assertEquals(Double.doubleToRawLongBits(game), Double.doubleToRawLongBits(core));
    }
}
