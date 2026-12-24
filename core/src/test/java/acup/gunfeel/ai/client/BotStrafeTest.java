package acup.gunfeel.ai.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import acup.gunfeel.Config;
import acup.gunfeel.GameMath;
import acup.gunfeel.ai.AiPoseBase;

/**
 * The legs going aside, back and crouched each way (Config.botStrafe), played as the game plays them: the animator
 * given a mob's steps, the poser its frame. Measured on the pose drawn: what a foot down slides over the floor, the
 * steps a second, the jerk of the legs' boxes, the head and the arms left where they aim.
 */
class BotStrafeTest {
    private static final float WALK = 0.19F, CREEP = 0.093F, STOOP = 0.24F;
    private static final int MOB = 11;
    private String strafe;

    @BeforeEach
    void own() {
        strafe = Config.botStrafe;
        BotAnimatorBase.clips(BotClips::get);
        BotGaitOverride.source(BotGaits::own);
        BotGaitOverride.BY_ENTITY = BotGaitOverride.OWN;
    }

    @AfterEach
    void back() {
        Config.botStrafe = strafe;
        BotGaitOverride.source(id -> null);
    }

    /** where a mob goes at a time, ticks: the way from its body, degrees (+ to its right), and how fast, blocks a tick */
    interface Way {
        float[] at(double tick);
    }

    static BotBones.Parts parts() {
        return new BotBones.Parts(new BotBones(), new BotBones(), bone(-5F, 2F), bone(5F, 2F), bone(-1.9F, 12F), bone(1.9F, 12F),
                bone(0F, 4F), bone(0F, 4F), bone(0F, 6F), bone(0F, 6F));
    }

    private static BotBones bone(float x, float y) {
        return new BotBones(x, y, 0F, 0F, 0F, 0F, 1F, 1F, 1F);
    }

    /** a frame's leg: the ankle over the floor in the world (px), its lowest corner under the model's origin, its boxes' turns */
    private record Leg(float x, float z, float low, Matrix3f thigh, Matrix3f shin) {
    }

    private static Leg leg(BotBones thigh, BotBones shin, double x, double z) {
        Quaternionf a = new Quaternionf().rotationZYX(thigh.zRot, thigh.yRot, thigh.xRot), b = new Quaternionf(a).mul(new Quaternionf().rotationZYX(shin.zRot, shin.yRot, shin.xRot));
        Vector3f knee = a.transform(new Vector3f(shin.x, shin.y, shin.z)).add(thigh.x, thigh.y, thigh.z), ankle = b.transform(new Vector3f(0F, 6F, 0F)).add(knee);
        float low = -Float.MAX_VALUE;
        for (int c = 0; c < 8; c++) {
            Vector3f v = new Vector3f((c & 1) * 4F - 2F, (c >> 1 & 1) * 6F, (c >> 2) * 4F - 2F);
            low = Math.max(low, Math.max(a.transform(new Vector3f(v)).y + thigh.y, b.transform(new Vector3f(v)).y + knee.y));
        }
        // the body faces +z: the model's x (its left) the world's x, its back the world's -z
        return new Leg((float) (x * 16.0 + ankle.x), (float) (z * 16.0 - ankle.z), low, new Matrix3f().rotation(a), new Matrix3f().rotation(b));
    }

    /** what a run through a way shows */
    private static final class Shown {
        final List<Float> slides = new ArrayList<>();
        float jerk, under = -Float.MAX_VALUE, steer, trunk, head, arm, steps, apart, lowest = Float.MAX_VALUE;

        float slide() {
            if (slides.isEmpty()) return 0F;
            Collections.sort(slides);
            return slides.get(slides.size() / 2);
        }

        @Override
        public String toString() {
            return String.format(java.util.Locale.ROOT, "slide %.0f mm (most %.0f), %.1f steps/s, jerk %.1f, legs turned %.0f, trunk %.0f, under the floor %.2f",
                    slide(), slides.isEmpty() ? 0F : slides.get(slides.size() - 1), steps, jerk, Math.toDegrees(steer), Math.toDegrees(trunk), under);
        }
    }

    /** plays ticks {@code from} to {@code to} of the way at {@code hz} frames a second (from tick 0 on), the gun up */
    private static Shown play(String mode, Way way, float crouch, int from, int to, int hz) {
        Config.botStrafe = mode;
        BotAnimatorBase a = new BotAnimatorBase();
        Shown out = new Shown();
        double x = 0, z = 0;
        float[] arms = { 0F, 1F, 0F, 0F, 0F }, run = new float[2];
        Leg[] was = new Leg[2];
        Vector3f[] spin = new Vector3f[4];
        float walked = Float.NaN;
        int each = hz / 20;
        for (int i = 0; i < to * each; i++) {
            double t = i / (double) each;
            float[] w = way.at(Math.floor(t));
            double h = Math.toRadians(w[0]), dx = -Math.sin(h) * w[1], dz = Math.cos(h) * w[1];
            a.crouch = crouch;
            a.move(dx, dz, 0F, t, BotGaitOverride.of(MOB), (long) Math.floor(t));
            BotBones.Parts p = parts();
            BotPoserCore.apply(p, new BotAnimatorBase.Frame(crouch, 0F, arms, null, new BotAnimatorBase.Act[0], new BotAnimatorBase.Hit[0], 0F, MOB,
                    a.speed, a.heading, -1F, a.walk, a.walkPos, 1F, 0F, 0F, 0F, 0F, null, a.gait, null, new BotAnimatorBase.Moving[0], a.steer),
                    0F, a.walk, a.walkPos);
            Leg[] legs = { leg(p.rightLeg(), p.rightShin(), x, z), leg(p.leftLeg(), p.leftShin(), x, z) };
            x += dx / each;
            z += dz / each;
            Vector3f[] now = new Vector3f[4];
            if (was[0] != null) for (int k = 0; k < 4; k++) {
                Matrix3f m = k < 2 ? legs[k].thigh : legs[k - 2].shin, o = k < 2 ? was[k].thigh : was[k - 2].shin;
                Quaternionf q = new Quaternionf().setFromNormalized(new Matrix3f(m).mul(new Matrix3f(o).transpose()));
                if (q.w < 0F) q.mul(-1F);
                float s = (float) Math.sqrt(Math.max(0F, 1F - q.w * q.w)), an = 2F * (float) Math.acos(Math.min(1F, q.w));
                now[k] = new Vector3f(q.x, q.y, q.z).mul(s > 1e-6F ? an / s : 2F);
            }
            if (t >= from) {
                if (Float.isNaN(walked)) walked = a.walkPos;
                out.steps = (a.walkPos - walked) / BotPoserBase.CYCLE * 2F * 20F / Math.max(1e-3F, (float) (t - from));
                out.steer = a.steer;
                out.trunk = p.body().yRot;
                Vector3f end = new Quaternionf().rotationZYX(p.body().zRot, p.body().yRot, p.body().xRot).transform(new Vector3f(0F, 12F, 0F));
                out.apart = Math.max(out.apart, (float) Math.hypot(end.x + p.body().x - (p.rightLeg().x + p.leftLeg().x) / 2F,
                        end.z + p.body().z - (p.rightLeg().z + p.leftLeg().z) / 2F));
                out.head = Math.max(out.head, Math.abs(p.head().yRot) + Math.abs(p.head().x) + Math.abs(p.head().z));
                out.arm = Math.max(out.arm, Math.abs(p.rightArm().yRot + 0.1F) + Math.abs(p.rightArm().x + 5F));
                out.lowest = Math.min(out.lowest, Math.max(legs[0].low, legs[1].low));
                for (int k = 0; k < 2; k++) {
                    out.under = Math.max(out.under, legs[k].low - 24F);
                    boolean down = was[k] != null && legs[k].low >= 24F - 0.16F && was[k].low >= 24F - 0.16F;
                    if (down) run[k] += (float) Math.hypot(legs[k].x - was[k].x, legs[k].z - was[k].z) * 62.5F;
                    else if (run[k] > 0F) {
                        out.slides.add(run[k]);
                        run[k] = 0F;
                    }
                }
                // degrees a frame a frame at 60
                for (int k = 0; k < 4; k++) if (spin[k] != null && now[k] != null)
                    out.jerk = Math.max(out.jerk, (float) Math.toDegrees(new Vector3f(now[k]).sub(spin[k]).length()) * hz * hz / 3600F);
            }
            spin = now;
            was = legs;
        }
        return out;
    }

    private static Way steady(float heading, float speed) {
        return t -> new float[] { heading, speed };
    }

    private static String at(String mode, float heading, float speed, Shown s) {
        return mode + " at " + heading + " degrees, " + speed + " a tick: " + s;
    }

    @Test
    void aFootDownStandsEachWay() {
        for (String mode : new String[] { "turned", "aside" })
            for (float h : new float[] { 0F, 90F, -90F, 180F }) {
                for (float speed : new float[] { WALK, 0.27F }) {
                    Shown s = play(mode, steady(h, speed), 0F, 40, 70, 240);
                    assertTrue(s.slide() < 30F && s.under < 0.25F, at(mode, h, speed, s));
                    // people running at 3.8 m/s take some 2.9 steps a second; aside they step shorter
                    assertTrue(s.steps > 2.5F && s.steps < 7F, at(mode, h, speed, s));
                }
            }
    }

    @Test
    void crouchedAFootDownStandsEachWay() {
        // the two ways of a mob crouched on the move, the same with either
        for (float h : new float[] { 0F, 90F, -90F, 180F })
            for (float speed : new float[] { CREEP, STOOP }) {
                Shown s = play("turned", steady(h, speed), 1F, 40, 70, 240);
                assertTrue(s.slide() < 30F && s.under < 0.1F, at("crouched", h, speed, s));
                assertEquals(0F, s.steer, 1e-6F, "crouched the legs step aside by clips of their own");
            }
    }

    @Test
    void betweenTwoWaysAFootDownNearlyStands() {
        for (String mode : new String[] { "turned", "aside" })
            for (float h : new float[] { 45F, -45F, 135F }) {
                Shown s = play(mode, steady(h, WALK), 0F, 40, 70, 240);
                assertTrue(s.slide() < 90F && s.under < 0.25F, at(mode, h, WALK, s));
            }
        Shown low = play("turned", steady(45F, CREEP), 1F, 40, 80, 240);
        assertTrue(low.slide() < 160F, at("crouched", 45F, CREEP, low));
    }

    @Test
    void itsLegsTurnTheWayItGoesAndFartherRoundRunBackwards() {
        for (float h = -90F; h <= 90F; h += 30F) assertEquals(h, Math.toDegrees(BotAnimatorBase.steerTo((float) Math.toRadians(h), false)), 1e-3F);
        assertEquals(-45F, Math.toDegrees(BotAnimatorBase.steerTo((float) Math.toRadians(135F), true)), 1e-3F);
        assertEquals(45F, Math.toDegrees(BotAnimatorBase.steerTo((float) Math.toRadians(-135F), true)), 1e-3F);
        // never past the most, either way round, whatever the way does
        for (int by : new int[] { 4, 17, 90, 170 })
            for (int t = 40; t < 100; t += 20) {
                Shown s = play("turned", k -> new float[] { (float) (k * by % 360), WALK }, 0F, t, t + 1, 60);
                assertTrue(Math.abs(s.steer) <= BotAnimatorBase.STEER_MOST + 1e-4F, by + " a tick: " + Math.toDegrees(s.steer));
            }
        // between the two limits it goes on as it was: ahead come from ahead, backwards come from behind
        Shown ahead = play("turned", k -> new float[] { k < 40 ? 60F : 100F, WALK }, 0F, 80, 81, 60),
                back = play("turned", k -> new float[] { k < 40 ? 180F : 100F, WALK }, 0F, 80, 81, 60);
        assertEquals(90F, Math.toDegrees(ahead.steer), 1F);
        assertEquals(-80F, Math.toDegrees(back.steer), 1F);
        // slow with the gun up it steps aside
        assertEquals(0F, play("turned", steady(90F, CREEP), 0F, 40, 41, 60).steer, 1e-3F);
    }

    @Test
    void theHeadAndTheGunStayOnTheTarget() {
        for (String mode : Config.STRAFES)
            for (float h : new float[] { 0F, 60F, 90F, 180F }) {
                Shown s = play(mode, steady(h, WALK), 0F, 40, 60, 60);
                assertEquals(0F, s.head, 1e-6F, mode + " at " + h + ": the head");
                assertTrue(s.arm < 1e-4F, mode + " at " + h + ": the gun's arm " + s.arm);
                assertTrue(s.apart < 0.05F, mode + " at " + h + ": the hips off the trunk's end, px " + s.apart);
            }
        assertEquals(BotPoserCore.STEER_TRUNK * 90F, Math.toDegrees(play("turned", steady(90F, WALK), 0F, 40, 60, 60).trunk), 0.5F);
    }

    @Test
    void changingSidesIsNoRougherThanItWas() {
        Way sides = t -> new float[] { t % 40 < 20 ? 90F : -90F, WALK }, back = t -> new float[] { t % 40 < 20 ? 90F : 180F, WALK };
        for (Way w : new Way[] { sides, back }) {
            Shown old = play("old", w, 0F, 30, 110, 60);
            for (String mode : new String[] { "turned", "aside" }) {
                Shown s = play(mode, w, 0F, 30, 110, 60);
                assertTrue(s.jerk < old.jerk && s.slide() < old.slide() / 4F, mode + ": " + s + "; it was " + old);
            }
        }
    }

    @Test
    void unlessAskedForItIsAsItWas() {
        Config.botStrafe = "old";
        BotGaitOverride o = BotGaits.own(MOB);
        assertFalse(o.everyWay());
        assertEquals(0F, play("old", steady(90F, WALK), 0F, 40, 41, 60).steer);
        Config.botStrafe = "aside";
        BotGaitOverride every = BotGaits.own(MOB);
        assertTrue(every.everyWay() && every.low() != null);
        // the same mob runs ahead as it did
        assertEquals(o.walk(), every.walk());
        assertEquals(o.sprint(), every.sprint());
    }
}
