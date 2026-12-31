package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.*;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

// armSlide: a hand whose arm does not reach the grip slides along the gun. With armStretch 0 the arm at rest is just as long
// as it may be, so a hair is enough to start the slide: it starts on the grip and never jumps to the surface beside it
class ArmSlideTest {
    private static final Vector3f GRIP = new Vector3f(-.21F, -.82F, 1.54F), DOWN = new Vector3f(0F, -1F, 0F);
    // the gun's surface: 0.05 above the grip, from the stock (0) to the muzzle (1); the grip is at a half
    private static final float[][] SURFACE = {{-.21F, -.77F, .54F}, {-.21F, -.77F, 2.54F}};

    // where the hand is on the gun as the gun goes this far away from the shoulder
    private static Vector3f hand(ArmRest rest, float away, float[][] path) {
        var body = new Matrix4f().translate(0F, 0F, away);
        var grip = body.transformPosition(new Vector3f(GRIP));
        Matrix4f m = ArmMath.pose(true, false, grip, path, .5F, body, DOWN, grip, false, new Quaternionf(), 0F, rest);
        return m.transformPosition(new Vector3f(-6F / 16F, 12F / 16F, 0F)).sub(0F, 0F, away);
    }

    private static ArmRest rest() {
        var r = new ArmRest();
        ArmMath.restArm(r, true, false, GRIP, DOWN, GRIP, new Vector3f(), Config.armDirRight, Config.armReachRight, 1F, true, 1F);
        assertTrue(r.valid);
        return r;
    }

    @Test
    void theSlideStartsOnTheGrip() {
        float stretch = Config.armStretch;
        try {
            Config.select("ntmarms:no_such_gun");
            Config.armStretch = 0F;
            assertTrue(Config.armSlide);
            var rest = rest();
            Vector3f at = hand(rest, 0F, null), was = at;
            assertTrue(hand(rest, .0005F, SURFACE).distance(at) < .004F, "a hair off its reach: " + hand(rest, .0005F, SURFACE).distance(at));
            float most = 0F;
            for (float away = -.02F; away <= .3F; away += .001F) {
                Vector3f now = hand(rest, away, SURFACE);
                if (away > -.02F) most = Math.max(most, now.distance(was));
                was = now;
            }
            assertTrue(most < .01F, "in one step of 0.001 the hand went " + most);
            assertTrue(was.distance(at) > .1F, "and it does slide: " + was.distance(at));
        } finally {
            Config.armStretch = stretch;
            Config.select("ntmarms:no_such_gun");
        }
    }

    @Test
    void theTriggerHandStaysOnTheGripInAShot() {
        for (String shot : new String[] {"CYCLE", "CYCLE_EMPTY", "CYCLE_DRY", "ALT_CYCLE"}) {
            assertFalse(ArmPoses.slides(true, shot), shot);
            assertTrue(ArmPoses.slides(false, shot), shot);
        }
        for (String other : new String[] {"RELOAD", "INSPECT", "EQUIP", "JAMMED", null}) assertTrue(ArmPoses.slides(true, other), "" + other);
    }
}
