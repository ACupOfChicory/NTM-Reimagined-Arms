package acup.gunfeel.ai.client;

import acup.gunfeel.GameMath;
import acup.gunfeel.ai.AiPoseBase;
import acup.gunfeel.ai.client.BotBones.Parts;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * The bots' pose on a biped whose arms and legs are one box each (a zombie, a skeleton, a piglin, another mod's mob):
 * only NTM's own two are cut at the elbow and the knee (BotModel). The pose is worked out as theirs, on forearms and
 * shins that are not drawn ({@link #bent}), and each limb is then put straight ({@link #straighten}):
 * <ul>
 * <li>the arm with the gun takes its forearm's turn, so the muzzle points where theirs does;</li>
 * <li>the left hand goes to the gun, as far along it as a straight arm meets it, or, off the gun (a signal, a door, a
 * magazine), to where their hand is;</li>
 * <li>a leg goes from the hip to where their ankle is, a kneel coming out as a lunge.</li>
 * </ul>
 * A limb whose pose has no bend comes out as it was.
 */
final class BotStraight {
    private BotStraight() {
    }

    /** the elbow and the knee, px from the limb's pivot: where BotModel cuts */
    private static final float ELBOW_X = 1F, ELBOW_Y = 4F, KNEE_Y = 6F;
    /** the hand on the arm (across from its pivot, down), where the item layer holds; the sole's middle on the leg */
    private static final float HAND_X = 1F, HAND_Y = 10F, SOLE_Y = 12F;
    private static final float REACH_SQ = HAND_X * HAND_X + HAND_Y * HAND_Y;
    /** the left hand this near the gun's line is on it; this much farther it is off it, px */
    static final float ON_GUN = 4F, OFF_GUN = 5F;
    /** the left hand moved along the gun this far at most, px: back to the grip, on to the muzzle */
    static final float SLIDE_BACK = 3F, SLIDE_ON = 6F;
    /** a straight foot goes this far into the floor before its hip is lifted, and the hip this far at most, px */
    static final float SINK = 0.75F, LIFT_MOST = 3F;

    /** the parts with forearms and shins of their own, to be posed; the arms, the legs, the head and the body are the same bones */
    static Parts bent(Parts p) {
        return new Parts(p.head(), p.body(), p.rightArm(), p.leftArm(), p.rightLeg(), p.leftLeg(), joint(-ELBOW_X, ELBOW_Y),
                joint(ELBOW_X, ELBOW_Y), joint(0F, KNEE_Y), joint(0F, KNEE_Y));
    }

    private static BotBones joint(float x, float y) {
        return new BotBones(x, y, 0F, 0F, 0F, 0F, 1F, 1F, 1F);
    }

    /** whether no limb of it is cut */
    static boolean whole(Parts p) {
        return p.rightForearm() == null && p.leftForearm() == null && p.rightShin() == null && p.leftShin() == null;
    }

    /**
     * The posed parts' limbs straight.
     *
     * @param carry the rifle through a throw recorded from a person: it goes on with the straight hand that has it
     */
    static void straighten(Parts p, BotAnimatorBase.Frame f, float swim, BotPoserCore.@Nullable Carry carry) {
        BotBones ra = p.rightArm(), la = p.leftArm(), rf = p.rightForearm(), lf = p.leftForearm();
        Matrix4f m = new Matrix4f();
        Vector3f inRight = new Vector3f(-HAND_X, HAND_Y, 0F), inLeft = new Vector3f(HAND_X, HAND_Y, 0F);
        Matrix4f rifle = carry != null && carry.w > 0F ? BotPoserCore.carried(p, carry, new Matrix4f()) : null;
        float left = rifle != null ? carry.k : 0F;

        // where the bent arms have the hands, and the gun's line down the right forearm
        BotPoserCore.hand(ra, rf, m);
        Vector3f rightWas = m.transformPosition(new Vector3f(inRight));
        Quaternionf gunTurn = m.getNormalizedRotation(new Quaternionf());
        Vector3f line = gunTurn.transform(new Vector3f(0F, 1F, 0F));
        Vector3f leftWas = BotPoserCore.hand(la, lf, m).transformPosition(new Vector3f(inLeft));

        // the right arm: with the gun, the forearm's turn; with none, to where the hand is
        float gun = (1F - GameMath.clamp(f.arm(AiPoseBase.NO_GUN), 0F, 1F)) * (1F - left);
        if (bent(rf)) {
            Quaternionf free = toward(ra, inRight, rightWas);
            turn(ra, free.slerp(near(gunTurn, free), gun));
        }
        Vector3f rightNow = point(ra, inRight);

        // the left hand: with the gun as the right hand moved it, then along it to the straight arm's reach
        Vector3f moved = new Vector3f(rightNow).sub(rightWas);
        float on = gun * onGun(rightWas, line, leftWas);
        if (bent(lf) || on * moved.lengthSquared() > 1e-8F) {
            Vector3f to = new Vector3f(leftWas).fma(on, moved);
            Vector3f way = turnOf(ra).transform(new Vector3f(0F, 1F, 0F));
            to.fma(on * slide(new Vector3f(to).sub(la.x, la.y, la.z), way), way);
            turn(la, toward(la, inLeft, to));
        }

        if (rifle != null) {
            Vector3f by = point(la, inLeft).sub(leftWas).mul(left).fma(1F - left, moved);
            carry.placed = new Matrix4f().translation(by).mul(rifle);
        }

        float upright = 1F - GameMath.clamp(swim, 0F, 1F);
        leg(p.rightLeg(), p.rightShin(), upright, m);
        leg(p.leftLeg(), p.leftShin(), upright, m);
    }

    private static boolean bent(BotBones lower) {
        return lower.xRot != 0F || lower.yRot != 0F || lower.zRot != 0F;
    }

    /** how much of the left hand is on the gun: by its distance from the gun's line, from behind the grip on */
    private static float onGun(Vector3f grip, Vector3f line, Vector3f hand) {
        Vector3f from = new Vector3f(hand).sub(grip);
        float along = Math.max(-SLIDE_BACK, from.dot(line));
        return 1F - BotAnimatorBase.smooth((from.fma(-along, line).length() - ON_GUN) / OFF_GUN);
    }

    /**
     * how far along the gun ({@code way}) from {@code to} (from the shoulder) a straight arm's hand meets it: the
     * meeting on the muzzle's side, which is {@code to} itself while the arm has no bend; out of its reach, the
     * gun's nearest point
     */
    private static float slide(Vector3f to, Vector3f way) {
        float b = to.dot(way), d = b * b - (to.lengthSquared() - REACH_SQ);
        return GameMath.clamp(-b + (d > 0F ? (float) Math.sqrt(d) : 0F), -SLIDE_BACK, SLIDE_ON);
    }

    /** a leg from its hip to where its shin has the ankle, the hip lifted if the straight foot would go into the floor */
    private static void leg(BotBones thigh, BotBones shin, float upright, Matrix4f m) {
        if (!bent(shin)) return;
        Vector3f sole = new Vector3f(0F, SOLE_Y, 0F);
        Vector3f was = BotPoserCore.hand(thigh, shin, m).transformPosition(new Vector3f(sole));
        float floor = BotPoserCore.limb(thigh, shin, -2F, 0F, m);
        turn(thigh, toward(thigh, sole, was));
        float under = BotPoserCore.limb(thigh, null, -2F, 0F, m) - floor - SINK;
        if (under > 0F) thigh.y -= Math.min(under, LIFT_MOST) * upright;
    }

    /** the bone's turn, taken by the shortest way to where its own point {@code in} looks at {@code to} (the model's) */
    private static Quaternionf toward(BotBones bone, Vector3f in, Vector3f to) {
        Quaternionf q = turnOf(bone);
        Vector3f way = new Vector3f(to).sub(bone.x, bone.y, bone.z);
        if (way.lengthSquared() < 1F) return q;
        return new Quaternionf().rotationTo(q.transform(new Vector3f(in)), way).mul(q);
    }

    private static Quaternionf near(Quaternionf q, Quaternionf to) {
        return q.dot(to) < 0F ? new Quaternionf(-q.x, -q.y, -q.z, -q.w) : q;
    }

    private static Quaternionf turnOf(BotBones bone) {
        return new Quaternionf().rotationZYX(bone.zRot, bone.yRot, bone.xRot);
    }

    private static Vector3f point(BotBones bone, Vector3f in) {
        return turnOf(bone).transform(new Vector3f(in)).add(bone.x, bone.y, bone.z);
    }

    private static void turn(BotBones bone, Quaternionf q) {
        BotPoserCore.setNear(bone, q.normalize(), bone.xRot, bone.yRot, bone.zRot);
    }
}
