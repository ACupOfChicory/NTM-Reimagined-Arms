package acup.gunfeel.ai;

import net.minecraft.world.phys.Vec3;

/**
 * Where an AI mob's body is when it leans out (notes/ai/pose-contract.md): one formula for the server (the eye
 * Senses looks from, the point NTM's bullet leaves, the fallback head and shoulder box) and the client (the parts
 * of the model in setupAnim), so the shot leaves where the gun is drawn.
 *
 * <p>A lean steps the hips aside by {@link #LEAN_SHIFT} × the lean, then tips everything above the hips around the
 * body's forward line by {@link #LEAN_DEG} × the lean; + is to the mob's right. The hips are where HumanoidModel has
 * the legs' pivot: 12 px above the feet, 4 px back crouching (26.2's crouch moves the legs back, not down: javap of
 * HumanoidModel.setupAnim). Common code only, no client classes.
 */
public final class AiPoseGeometry {
    private static final AiLeanBase.Vec3Maker<Vec3> VECTOR = Vec3::new;
    /** the stands: core's answers against the former code's (AiCheck), else null */
    static @org.jspecify.annotations.Nullable AiN03Alike alike;

    /** how far the body tips at a full lean, degrees */
    public static final float LEAN_DEG = AiLeanBase.LEAN_DEG;
    /** how far the hips step aside at a full lean, blocks */
    public static final double LEAN_SHIFT = AiLeanBase.LEAN_SHIFT;
    /** ticks from one lean to the next */
    public static final float LEAN_TICKS = AiLeanBase.LEAN_TICKS;
    /** HumanoidModel's feet are 1.501 blocks below the model's origin (LivingEntityRenderer) */
    static final double MODEL_FEET = AiLeanBase.MODEL_FEET;
    /** the legs' pivot, model pixels: standing, and in vanilla's crouch */
    static final double HIP_PX = AiLeanBase.HIP_PX, CROUCH_HIP_PX = AiLeanBase.CROUCH_HIP_PX;

    /** blind fire's arms, their pivot and the grip (AiPoseGeometryBase) */
    public static final float BLIND_ARM_X = AiPoseGeometryBase.BLIND_ARM_X, BLIND_ARM_Y = AiPoseGeometryBase.BLIND_ARM_Y;
    public static final float ARM_PIVOT_X = AiPoseGeometryBase.ARM_PIVOT_X, ARM_PIVOT_Y = AiPoseGeometryBase.ARM_PIVOT_Y,
            CROUCH_ARM_DROP_PX = AiPoseGeometryBase.CROUCH_ARM_DROP_PX;
    static final double GRIP_OUT_PX = AiPoseGeometryBase.GRIP_OUT_PX, GRIP_DOWN_PX = AiPoseGeometryBase.GRIP_DOWN_PX,
            GRIP_FRONT_PX = AiPoseGeometryBase.GRIP_FRONT_PX;

    private AiPoseGeometry() {
    }

    /** The lean now, −1 (left) .. 1 (right): from prevLean to lean in {@link #LEAN_TICKS} ticks after leanTick. */
    public static float leanFrac(AiPose s, long now, float partial) {
        return AiLeanBase.leanFrac(s.prevLean(), s.lean(), s.leanTick(), now, partial);
    }

    /** The hips above the feet, blocks, and how far they are behind the feet (crouching). */
    static double hipUp(byte stance) {
        return AiLeanBase.hipUp(stance);
    }

    /**
     * A point of the upright body, given in the mob's own frame (right, up, forward; blocks from its feet), where it
     * is with the body leaned by {@code frac}, in the world's axes (an offset from the mob's position). Points below
     * the hips (the legs) only step aside; points above also tip.
     */
    public static Vec3 leanPoint(double right, double up, double forward, byte stance, float frac, float yBodyRot) {
        return AiLeanBase.leanPoint(right, up, forward, stance, frac, yBodyRot, VECTOR);
    }

    /** The eye, an offset from the mob's position: {@code eyeHeight} is the mob's unleaned eye (getEyeHeight). */
    public static Vec3 eyeOffset(byte stance, float frac, float yBodyRot, double eyeHeight) {
        return AiLeanBase.eyeOffset(stance, frac, yBodyRot, eyeHeight, VECTOR);
    }

    /**
     * Where a mob firing blind over cover ({@link AiPose#BLIND}) has its gun, as the model draws it once the arms are
     * up: the hand holding it, high over its head (1.81 blocks crouching, against 1.27 for its eye), moved with the
     * lean. An offset from the mob's position, as {@link #eyeOffset}. Not the barrel's end: each gun's model is
     * its own, the grip is where every gun is. The drawn hand also breathes (up to ~4 cm, standing still) and kicks
     * back with each shot (up to 0.14 blocks, for a moment): this is the pose they move around.
     *
     * @param leftHanded the mob's main hand is its left (Mob.isLeftHanded): the gun is in the left hand
     */
    public static Vec3 blindMuzzle(byte stance, float frac, float yBodyRot, boolean leftHanded) {
        if (alike == null) return AiPoseGeometryBase.blindMuzzle(stance, frac, yBodyRot, leftHanded, VECTOR);
        Vec3 answer = AiPoseGeometryBase.blindMuzzle(stance, frac, yBodyRot, leftHanded, VECTOR);
        alike.blindMuzzle(stance, frac, yBodyRot, leftHanded, answer);
        return answer;
    }

    /** The mob's frame (right, up, forward) to the world's axes for a body turned yBodyRot (Minecraft yaw). */
    static Vec3 toWorld(double right, double up, double forward, float yBodyRot) {
        return AiLeanBase.toWorld(right, up, forward, yBodyRot, VECTOR);
    }

    /** The lean in the model's own terms, for setupAnim (AiPoseGeometryBase) */
    public static float modelRollRad(float frac) {
        return AiPoseGeometryBase.modelRollRad(frac);
    }

    /** ... and every part moves this far along model X (model +X is the mob's left), pixels. */
    public static float modelShiftPx(float frac) {
        return AiPoseGeometryBase.modelShiftPx(frac);
    }

    /** The hips' pivot in model pixels (y down), where the upper parts turn around. */
    public static float modelHipY(byte stance) {
        return AiPoseGeometryBase.modelHipY(stance);
    }
}
