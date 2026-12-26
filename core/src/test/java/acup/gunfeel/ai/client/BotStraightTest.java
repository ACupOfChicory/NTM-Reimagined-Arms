package acup.gunfeel.ai.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Locale;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import acup.gunfeel.ai.AiPoseBase;

/**
 * The pose on a biped with straight limbs against the same pose with elbows and knees: the gun points the same way, the
 * left hand is on it where theirs is, the feet stay out of the floor, and nothing jumps that does not jump on theirs.
 */
class BotStraightTest {
    private static final String[] ARMS = { "hold", "aim", "blind", "no gun", "stack" };
    private static final byte[] ACTS = { AiPoseBase.NONE, AiPoseBase.RELOAD, AiPoseBase.THROW, AiPoseBase.SIGNAL_POINT, AiPoseBase.DOOR };

    @BeforeEach
    void clips() {
        BotAnimatorBase.clips(BotClips::get);
        BotGaitOverride.source(id -> null);
    }

    private static BotBones bone(float x, float y) {
        return new BotBones(x, y, 0F, 0F, 0F, 0F, 1F, 1F, 1F);
    }

    /** vanilla's biped, its limbs whole */
    static BotBones.Parts whole() {
        return new BotBones.Parts(new BotBones(), new BotBones(), bone(-5F, 2F), bone(5F, 2F), bone(-1.9F, 12F), bone(1.9F, 12F),
                null, null, null, null);
    }

    private static BotAnimatorBase.Frame frame(float crouch, float lean, float[] arms, byte act, float u, float walk, float pos) {
        BotAnimatorBase.Act a = act == AiPoseBase.NONE ? null : new BotAnimatorBase.Act(act, u, 1F, u * 40F);
        return new BotAnimatorBase.Frame(crouch, lean, arms, a, BotAnimatorBase.NO_ACTS, BotAnimatorBase.NO_HITS, 0F, 11, walk, 0F, -1F, walk, pos,
                1F, 0F, 0F, 0F, 0F, null, 0F, null, BotAnimatorBase.NO_MOVES);
    }

    /** the head and the arms turned as vanilla's setupAnim leaves them before the pose */
    private static BotBones.Parts look(BotBones.Parts p, float yaw, float pitch) {
        p.head().yRot = yaw;
        p.head().xRot = pitch;
        return p;
    }

    private static final Vector3f DOWN = new Vector3f(0F, 1F, 0F);

    private static Matrix4f arm(BotBones upper, @Nullable BotBones lower) {
        if (lower != null) return BotPoserCore.hand(upper, lower, new Matrix4f());
        return new Matrix4f().translation(upper.x, upper.y, upper.z).rotateZYX(upper.zRot, upper.yRot, upper.xRot);
    }

    private static float angle(Vector3f a, Vector3f b) {
        return (float) Math.toDegrees(a.angle(b));
    }

    /** px from the line through a point */
    private static float off(Vector3f p, Vector3f at, Vector3f way) {
        Vector3f d = new Vector3f(p).sub(at);
        return d.fma(-d.dot(way), way).length();
    }

    private static float[] arms(int k) {
        float[] a = new float[5];
        a[k] = 1F;
        return a;
    }

    /** the pose with straight limbs, and with NTM's own bends */
    private record Two(BotBones.Parts straight, BotBones.Parts bent, float gun, float hand, float wasHand) {
    }

    private static Two two(BotAnimatorBase.Frame f, float swim, float yaw, float pitch) {
        BotBones.Parts s = look(whole(), yaw, pitch), b = look(BotStrafeTest.parts(), yaw, pitch);
        b.rightForearm().x = -1F;
        b.leftForearm().x = 1F;
        BotPoseCacheBase.apply(s, f, swim, f.walk(), f.walkPos(), new BotPoserCore.Carry());
        BotPoserCore.apply(b, f, swim, f.walk(), f.walkPos(), new BotPoserCore.Carry());
        Matrix4f rs = arm(s.rightArm(), null), rb = arm(b.rightArm(), b.rightForearm());
        Vector3f ws = rs.transformDirection(new Vector3f(DOWN)).normalize(), wb = rb.transformDirection(new Vector3f(DOWN)).normalize();
        Vector3f in = new Vector3f(-1F, 10F, 0F), left = new Vector3f(1F, 10F, 0F);
        return new Two(s, b, angle(ws, wb),
                off(arm(s.leftArm(), null).transformPosition(new Vector3f(left)), rs.transformPosition(new Vector3f(in)), ws),
                off(arm(b.leftArm(), b.leftForearm()).transformPosition(new Vector3f(left)), rb.transformPosition(new Vector3f(in)), wb));
    }

    @Test
    void aLimbWithNoBendIsLeftAsItIs() {
        BotBones.Parts p = BotStraight.bent(whole());
        float k = 0.1F;
        for (BotBones b : new BotBones[] { p.rightArm(), p.leftArm(), p.rightLeg(), p.leftLeg() }) {
            b.xRot = -1F + (k += 0.2F);
            b.yRot = k;
            b.zRot = -k / 3F;
        }
        float[] was = BotPoseCacheBase.read(p);
        BotStraight.straighten(p, frame(0F, 0F, arms(AiPoseBase.NO_GUN), AiPoseBase.NONE, 0F, 0F, 0F), 0F, null);
        assertArrayEquals(was, BotPoseCacheBase.read(p), 1e-4F);
    }

    /** the angles a turn is put on a part by are that turn, whichever JOML the game comes with */
    @Test
    void aTurnsAnglesAreThatTurn() {
        for (float x = -3F; x <= 3F; x += 0.5F) for (float y = -1.5F; y <= 1.5F; y += 0.25F) for (float z = -3F; z <= 3F; z += 0.5F) {
            Quaternionf q = new Quaternionf().rotationZYX(z, y, x);
            Vector3f e = BotPoserCore.angles(q, new Vector3f());
            assertTrue(Math.abs(q.dot(new Quaternionf().rotationZYX(e.z, e.y, e.x))) > 0.99999F, x + " " + y + " " + z + " came out " + e);
        }
    }

    @Test
    void theGunPointsAsTheirsAndTheLeftHandIsOnIt() {
        StringBuilder all = new StringBuilder();
        for (int k = 0; k < 5; k++) {
            if (k == AiPoseBase.NO_GUN) continue;
            for (float swim : new float[] { 0F, 1F }) for (float crouch : new float[] { 0F, 1F }) for (float lean : new float[] { -1F, 0F, 1F }) {
                if (swim > 0F && crouch > 0F) continue;
                for (float pitch : new float[] { -0.6F, 0F, 0.6F }) {
                    Two t = two(frame(crouch, lean, arms(k), AiPoseBase.NONE, 0F, 0F, 0F), swim, 0.2F, pitch);
                    String at = String.format(Locale.ROOT, "%s swim %.0f crouch %.0f lean %.0f pitch %.1f: gun off by %.1f deg, left hand %.1f px off it (theirs %.1f)%n",
                            ARMS[k], swim, crouch, lean, pitch, t.gun, t.hand, t.wasHand);
                    if (pitch == 0F && lean == 0F) all.append(at);
                    assertTrue(t.gun < 1F, at);
                    if (t.wasHand < BotStraight.ON_GUN) assertTrue(t.hand < 3F, at);
                }
            }
        }
        System.out.print(all);
    }

    @Test
    void theFeetStayOutOfTheFloor() {
        float worst = -9F;
        String where = "";
        for (float crouch = 0F; crouch <= 1F; crouch += 0.1F) for (float walk : new float[] { 0F, 0.5F, 1F }) for (float pos = 0F; pos < 20F; pos += 0.37F) {
            Two t = two(frame(crouch, 0F, arms(AiPoseBase.HOLD), AiPoseBase.NONE, 0F, walk, pos), 0F, 0F, 0F);
            Matrix4f m = new Matrix4f();
            float s = Math.max(BotPoserCore.limb(t.straight.rightLeg(), null, -2F, 0F, m), BotPoserCore.limb(t.straight.leftLeg(), null, -2F, 0F, m));
            float b = Math.max(BotPoserCore.limb(t.bent.rightLeg(), t.bent.rightShin(), -2F, 0F, m), BotPoserCore.limb(t.bent.leftLeg(), t.bent.leftShin(), -2F, 0F, m));
            if (s - Math.max(b, 24F) > worst) {
                worst = s - Math.max(b, 24F);
                where = String.format(Locale.ROOT, "crouch %.1f walk %.1f at %.2f: %.2f px into the floor", crouch, walk, pos, worst);
            }
        }
        System.out.println(where);
        assertTrue(worst < 2F, where);
    }

    /** the most a hand or a foot moves between two frames, px, straight and theirs: over every action, the crouch and the lying down */
    @Test
    void nothingJumps() {
        for (int k = 0; k < 5; k++) for (byte act : ACTS) {
            jumps(ARMS[k] + ", action " + act, k, act, 0);
        }
        for (int k = 0; k < 5; k++) {
            jumps(ARMS[k] + ", crouching", k, AiPoseBase.NONE, 1);
            jumps(ARMS[k] + ", lying down", k, AiPoseBase.NONE, 2);
        }
    }

    private static void jumps(String name, int k, byte act, int what) {
        int n = 800;
        float[] was = null, wasB = null;
        float most = 0F, theirs = 0F, at = 0F;
        for (int i = 0; i <= n; i++) {
            float u = i / (float) n;
            BotAnimatorBase.Frame f = frame(what == 1 ? u : 0F, 0F, arms(k), act, u, 0F, 0F);
            Two t = two(f, what == 2 ? u : 0F, 0.1F, 0.1F);
            float[] s = ends(t.straight), b = ends(t.bent);
            if (was != null) {
                float d = step(s, was);
                theirs = Math.max(theirs, step(b, wasB));
                if (d > most) {
                    most = d;
                    at = u;
                }
            }
            was = s;
            wasB = b;
        }
        assertTrue(most < Math.max(0.6F, theirs * 4F), String.format(Locale.ROOT, "%s: %.2f px in one of %d steps at %.3f, theirs %.2f", name, most, n, at, theirs));
    }

    private static float[] ends(BotBones.Parts p) {
        float[] v = new float[12];
        BotBones[][] limbs = { { p.rightArm(), p.rightForearm() }, { p.leftArm(), p.leftForearm() }, { p.rightLeg(), p.rightShin() }, { p.leftLeg(), p.leftShin() } };
        for (int i = 0; i < 4; i++) {
            Vector3f e = arm(limbs[i][0], limbs[i][1]).transformPosition(new Vector3f(0F, i < 2 ? 10F : 12F, 0F));
            v[i * 3] = e.x;
            v[i * 3 + 1] = e.y;
            v[i * 3 + 2] = e.z;
        }
        return v;
    }

    private static float step(float[] a, float[] b) {
        float most = 0F;
        for (int i = 0; i < 12; i += 3) most = Math.max(most, Vector3f.distance(a[i], a[i + 1], a[i + 2], b[i], b[i + 1], b[i + 2]));
        return most;
    }
}
