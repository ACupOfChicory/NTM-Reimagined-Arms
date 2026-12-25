package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

// The first frame of an animation comes up to a tick late (ArmPoses.asksStart, start): the left hand is drawn where its
// path has it, unless the path itself begins away from where the hand was
class ArmStartTest {
    private static final Object GUN = new Object();
    private static final float[][] GRIP = {{0F, -0.3F, 0F}, {0F, 0F, 1F}, {0F, -0.3F, 0F}, {0F, 0F, 1F}};

    // an animation that began at `began`, null = none
    private static final class Clip implements GunAnimState {
        String type;
        long began, now;

        public boolean playing() {
            return type != null;
        }

        public String type() {
            return type;
        }

        public float millis() {
            return type == null ? 0F : now - began;
        }

        public long startMillis() {
            return began;
        }

        public long now() {
            return now;
        }

        public boolean previewing() {
            return false;
        }

        public boolean hasBus(String bus) {
            return false;
        }

        public int busTime(String bus) {
            return 0;
        }

        public double[] busAt(String bus, int ms) {
            return null;
        }

        public double[] busNow(String bus) {
            return null;
        }
    }

    private final Clip clip = new Clip();
    private final ArmPoses.GunRest rest = new ArmPoses.GunRest();
    private final ArmRest[] arms = {new ArmRest(), new ArmRest()};
    private GunAnimState was;

    @BeforeEach
    void set() {
        was = ArmTimeline.ANIM;
        ArmTimeline.ANIM = clip;
        Config.select("gunfeel:no_such_gun");
    }

    @AfterEach
    void back() {
        ArmTimeline.ANIM = was;
        Config.select("gunfeel:no_such_gun");
    }

    // the clip carries its magazine down and forward, from beside the gun on: never where it rests; held = it stays there
    private float held = Float.NaN;

    private Matrix4f magazine() {
        float t = Float.isNaN(held) ? ArmTimeline.animMillis() / 1000F : held;
        return new Matrix4f().translate(0.4F, -0.3F - 4F * t, 2.4F + 4F * t);
    }

    private boolean begin(boolean atRest) {
        Matrix4f gun = new Matrix4f().translate(0F, -0.4F, 1.4F);
        var shape = new ArmPoses.Shape() {
            public float fraction(float z) {
                return 0.5F;
            }

            public float[] sectionAt(float z) {
                return null;
            }
        };
        return ArmPoses.begin(new Matrix4f(), new Matrix4f(gun), new Matrix4f(gun), new Matrix4f[] {gun, gun, gun, gun}, new boolean[4], new Matrix4f(),
                rest, shape, new Matrix3f(), h -> null, (part, nth) -> magazine(), GRIP, false, 0F, atRest, false, false);
    }

    // the left hand as it is drawn and as its path has it
    private Vector3f[] frame(long now, boolean askStart) {
        clip.now = now;
        if (askStart && ArmPoses.asksStart(GUN)) {
            ArmPoses.start(false, () -> begin(false));
            assertSame(clip, ArmTimeline.ANIM);
        }
        assertTrue(begin(clip.type == null));
        var pivot = new Vector3f(6F / 16F, 12F / 16F, 0F);
        Vector3f path = null;
        for (int i = 0; i < 2; i++) {
            assertEquals(ArmPoses.DRAWN, ArmPoses.hand(i, arms[i]));
            path = ArmPoses.out.transformPosition(pivot, new Vector3f());
            ArmPoses.finish(ArmPoses.out, ArmPoses.outCrop, i == 0, false, GUN);
        }
        return new Vector3f[] {ArmPoses.out.transformPosition(pivot, new Vector3f()), path};
    }

    private void play(String type, long began) {
        clip.type = type;
        clip.began = began;
    }

    @Test
    void aHandAlreadyOnItsWayIsDrawnThere() {
        Config.armLeftPath = "RELOAD 0:grip 100:Magazine@0,0,0/1,0,0 900:grip";
        frame(990, true);
        play("RELOAD", 1000);
        for (long t = 1045; t < 1300; t += 15) {
            Vector3f[] at = frame(t, true);
            assertTrue(at[0].distance(at[1]) < 1e-4F, "at " + t + " off its path by " + at[0].distance(at[1]));
        }
    }

    @Test
    void withoutTheStartItWouldLag() {
        Config.armLeftPath = "RELOAD 0:grip 100:Magazine@0,0,0/1,0,0 900:grip";
        frame(990, false);
        play("RELOAD", 1000);
        Vector3f[] at = frame(1045, false);
        assertTrue(at[0].distance(at[1]) > 0.1F, "" + at[0].distance(at[1]));
    }

    @Test
    void aPathGoneOnFromAPartOutOfItsRest() {
        // the hand has come to the part where the next clip begins with it, away from the gun
        Config.armLeftPath = "RELOAD 0:grip 1:Magazine@0,0,0/1,0,0; RELOAD_END 0:Magazine@0,0,0/1,0,0 100:grip";
        frame(2490, true);
        play("RELOAD", 2500);
        held = 0F;
        for (long t = 2500; t < 2995; t += 15) frame(t, true);
        held = Float.NaN;
        play("RELOAD_END", 3000);
        for (long t = 3045; t < 3300; t += 15) {
            Vector3f[] at = frame(t, true);
            assertTrue(at[0].distance(at[1]) < 1e-4F, "at " + t + " off its path by " + at[0].distance(at[1]));
        }
    }

    @Test
    void aPathThatBeginsElsewhereIsCaughtUp() {
        Config.armLeftPath = "RELOAD 0:Magazine@0,0,0/1,0,0 900:grip";
        Vector3f was = frame(990, true)[0];
        play("RELOAD", 1000);
        Vector3f[] at = frame(1045, true);
        assertTrue(at[0].distance(was) < at[1].distance(was) * 0.3F, "no jump");
        at = frame(1100, true);
        at = frame(1201, true);
        assertTrue(at[0].distance(at[1]) < 1e-4F, "there 200 ms after the animation began");
    }

    @Test
    void askedOnceAndOnlyOfALateFrame() {
        clip.now = 990;
        frame(990, true);
        play("RELOAD", 1000);
        clip.now = 1000;
        assertFalse(ArmPoses.asksStart(GUN), "on time: the frame is its own start");
        clip.now = 1045;
        assertTrue(ArmPoses.asksStart(GUN));
        frame(1045, true);
        clip.now = 1050;
        assertFalse(ArmPoses.asksStart(GUN));
    }
}
