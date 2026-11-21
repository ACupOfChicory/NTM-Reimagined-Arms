package acup.gunfeel.ai;

/**
 * The rest of where an AI mob's body is when it leans out (AiLeanBase holds the lean itself): the gun's hand when it
 * fires blind over cover, and the lean in the model's own terms for setupAnim (notes/ai/pose-contract.md).
 */
public final class AiPoseGeometryBase {
    /** blind fire's arms (BotPoser): both straight up over the head, each turned in toward the middle by this */
    public static final float BLIND_ARM_X = (float) (-Math.PI + 0.2), BLIND_ARM_Y = 0.1F;
    /** the arms' pivot (HumanoidModel), and how far vanilla's crouch lowers it, model pixels */
    public static final float ARM_PIVOT_X = 5F, ARM_PIVOT_Y = 2F, CROUCH_ARM_DROP_PX = 3.2F;
    /**
     * Where the item in a hand sits, in the arm's own pixels: ItemInHandLayer (26.2) turns X −90°, Y 180° from the arm
     * and moves (±1, 2, −10)/16, so the grip is 10 px down the arm, 2 px in front, 1 px to the outside (right arm)
     */
    public static final double GRIP_OUT_PX = 1.0, GRIP_DOWN_PX = 10.0, GRIP_FRONT_PX = 2.0;

    private AiPoseGeometryBase() {
    }

    /**
     * Where a mob firing blind over cover has its gun, as the model draws it once the arms are up: the hand holding it,
     * high over its head (1.81 blocks crouching, against 1.27 for its eye), moved with the lean. An offset from the
     * mob's position, as AiLeanBase.eyeOffset. Not the barrel's end: each gun's model is its own, the grip is where
     * every gun is.
     *
     * @param leftHanded the mob's main hand is its left (Mob.isLeftHanded): the gun is in the left hand
     */
    public static <T> T blindMuzzle(byte stance, float frac, float yBodyRot, boolean leftHanded, AiLeanBase.Vec3Maker<T> maker) {
        // the right arm in model pixels (x to the mob's left, y down, z back); the left one is its mirror
        double side = leftHanded ? -1 : 1;
        double ax = BLIND_ARM_X, ay = -BLIND_ARM_Y * side;
        double gx = -GRIP_OUT_PX * side, gy = GRIP_DOWN_PX, gz = -GRIP_FRONT_PX;
        // ModelPart: the arm's pivot, then Rz (none) Ry Rx on the point
        double y1 = gy * Math.cos(ax) - gz * Math.sin(ax), z1 = gy * Math.sin(ax) + gz * Math.cos(ax);
        double x2 = gx * Math.cos(ay) + z1 * Math.sin(ay), z2 = -gx * Math.sin(ay) + z1 * Math.cos(ay);
        double px = -ARM_PIVOT_X * side + x2;
        double py = ARM_PIVOT_Y + (stance == Stance.CROUCH ? CROUCH_ARM_DROP_PX : 0) + y1;
        return AiLeanBase.leanPoint(-px / 16.0, AiLeanBase.MODEL_FEET - py / 16.0, -z2 / 16.0, stance, frac, yBodyRot, maker);
    }

    /** The lean in the model's own terms, for setupAnim: the parts above the hips turn by this around model Z. */
    public static float modelRollRad(float frac) {
        return (float) Math.toRadians(-frac * AiLeanBase.LEAN_DEG);
    }

    /** ... and every part moves this far along model X (model +X is the mob's left), pixels. */
    public static float modelShiftPx(float frac) {
        return (float) (-frac * AiLeanBase.LEAN_SHIFT * 16.0);
    }

    /** The hips' pivot in model pixels (y down), where the upper parts turn around. */
    public static float modelHipY(byte stance) {
        return (float) (stance == Stance.CROUCH ? AiLeanBase.CROUCH_HIP_PX : AiLeanBase.HIP_PX);
    }
}
