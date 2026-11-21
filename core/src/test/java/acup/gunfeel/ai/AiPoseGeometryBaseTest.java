package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

// The blind hand and the model's lean off the game (AiPoseGeometryBase): numbers taken from the 26.2 code.
class AiPoseGeometryBaseTest {
    private static final AiLeanBase.Vec3Maker<double[]> ARRAY = (x, y, z) -> new double[] {x, y, z};

    @Test
    void theBlindHandIsHighOverTheHeadMirroredLeftAndLowerCrouching() {
        double[] r = AiPoseGeometryBase.blindMuzzle(Stance.STAND, 0F, 0F, false, ARRAY);
        double[] l = AiPoseGeometryBase.blindMuzzle(Stance.STAND, 0F, 0F, true, ARRAY);
        double[] c = AiPoseGeometryBase.blindMuzzle(Stance.CROUCH, 0F, 0F, false, ARRAY);
        // over its head; its main hand to its right (yaw 0: right is -x); its mirror on the left
        assertEquals(2.013, r[1], 0.001);
        assertEquals(-r[0], l[0], 1e-12);
        assertEquals(r[1], l[1], 1e-12);
        assertEquals(r[2], l[2], 1e-12);
        assertEquals(AiPoseGeometryBase.CROUCH_ARM_DROP_PX / 16.0, r[1] - c[1], 1e-6);
    }

    @Test
    void theBlindHandLeanedAndTurnedAsThe262CodeHadIt() {
        // leaned half right, turned 30 degrees: the former AiPoseGeometry.blindMuzzle's numbers
        double[] r = AiPoseGeometryBase.blindMuzzle(Stance.STAND, 0.5F, 30F, false, ARRAY);
        assertEquals(-0.6654785335233281, r[0], 1e-12);
        assertEquals(1.9023905375666976, r[1], 1e-12);
        assertEquals(-0.37510214541957976, r[2], 1e-12);
        double[] l = AiPoseGeometryBase.blindMuzzle(Stance.STAND, 0.5F, 30F, true, ARRAY);
        assertEquals(-0.03216390598186967, l[0], 1e-12);
        assertEquals(2.0645133483827536, l[1], 1e-12);
        assertEquals(-0.009457774726791275, l[2], 1e-12);
    }

    @Test
    void theModelsLean() {
        assertEquals((float) Math.toRadians(-0.5F * 25F), AiPoseGeometryBase.modelRollRad(0.5F));
        assertEquals(-2F, AiPoseGeometryBase.modelShiftPx(0.5F));
        assertEquals(12F, AiPoseGeometryBase.modelHipY(Stance.CROUCH));
        assertEquals(12F, AiPoseGeometryBase.modelHipY(Stance.STAND));
    }
}
