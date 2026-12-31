package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.*;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class ArmCatchTest {
    private static final Object GUN = new Object();
    private static final Vector3f HAND = new Vector3f(0.375F, 0.75F, 0F);
    private final ArmCatch c = new ArmCatch();

    private static Matrix4f body(float x) {
        return new Matrix4f().translate(x, 0F, 1F);
    }

    // the left arm with its hand at x, turned about the line of sight, this thick
    private static Matrix4f arm(float x, float degrees, float s) {
        return new Matrix4f().translate(x, 0F, 1F).rotateZ((float) Math.toRadians(degrees)).scale(s).translate(new Vector3f(HAND).negate());
    }

    private Matrix4f draw(String playing, long now, float bodyX, Matrix4f arm, boolean grips) {
        return c.draw(GUN, playing, now, now, body(bodyX), arm, null, 12, false, false, grips);
    }

    private static float hand(Matrix4f m) {
        return m.transformPosition(HAND, new Vector3f()).x;
    }

    @Test
    void aCutReloadIsCaughtUpWithoutAJump() {
        draw("RELOAD@0", 1000, 0F, arm(2F, 60F, 0.5F), false);
        float was = 2F, thick = 0.5F, most = 0F;
        for (long t = 1010; t <= 1300; t += 10) {
            Matrix4f m = draw("", t, 0F, arm(0F, 0F, 0.55F), false);
            Vector3f s = m.getScale(new Vector3f());
            assertEquals(s.x, s.y, 1e-5F, "never drawn out");
            most = Math.max(most, Math.abs(hand(m) - was));
            assertTrue(s.x >= thick - 1e-5F && s.x <= 0.55F + 1e-5F);
            thick = s.x;
            was = hand(m);
        }
        assertTrue(most < 0.2F, "a frame's way " + most);
        assertEquals(0F, was, 1e-5F);
        assertEquals(0.55F, thick, 1e-5F);
    }

    @Test
    void aChangeOfSizeAloneIsNoJumpEither() {
        draw("RELOAD@0", 1000, 0F, arm(0F, 0F, 0.45F), false);
        assertEquals(0.45F, draw("", 1010, 0F, arm(0F, 0F, 0.55F), false).getScale(new Vector3f()).x, 1e-5F);
    }

    @Test
    void theHandStaysWithAGunThatKicks() {
        draw("RELOAD@0", 1000, 0F, arm(1F, 0F, 0.5F), false);
        assertEquals(1.3F, hand(draw("CYCLE@1010", 1010, 0.3F, arm(0.3F, 0F, 0.5F), false)), 1e-5F);
    }

    @Test
    void theTriggerHandIsAtItsPlaceAtOnceInAShot() {
        draw("RELOAD@0", 1000, 0F, arm(1F, 0F, 0.5F), true);
        assertEquals(0F, hand(draw("CYCLE@1010", 1010, 0F, arm(0F, 0F, 0.5F), true)), 1e-6F);
    }

    @Test
    void aShotAfterAShotIsNotTouched() {
        Matrix4f arm = arm(0F, 0F, 0.5F);
        draw("CYCLE@0", 1000, 0F, arm, false);
        Matrix4f next = arm(0.4F, 8F, 0.5F); // the gun kicks, the hand with it
        assertEquals(next, draw("CYCLE@1010", 1010, 0.4F, next, false));
    }

    @Test
    void aGunPutUprightAtOnceTakesItsHandAlong() {
        // the draw's first frame: the gun is turned, the hand holds the same place, the arm comes from the same shoulder
        Matrix4f arm = arm(0.02F, 5F, 0.5F);
        c.draw(GUN, "", 1000, 1000, new Matrix4f().rotateZ(1.2F).translate(0F, 0F, 1F), arm(0F, 0F, 0.5F), null, 12, false, false, false);
        assertEquals(arm, draw("EQUIP@1010", 1010, 0F, arm, false));
    }

    @Test
    void anotherGunOrAHandThatWasAwayStartsAnew() {
        draw("RELOAD@0", 1000, 0F, arm(2F, 0F, 0.5F), false);
        assertEquals(0F, hand(c.draw(new Object(), "", 1010, 1010, body(0F), arm(0F, 0F, 0.5F), null, 12, false, false, false)), 1e-6F);
        draw("RELOAD@0", 2000, 0F, arm(2F, 0F, 0.5F), false);
        c.lost();
        assertEquals(0F, hand(draw("", 2010, 0F, arm(0F, 0F, 0.5F), false)), 1e-6F);
        draw("RELOAD@0", 3000, 0F, arm(2F, 0F, 0.5F), false);
        assertEquals(0F, hand(draw("", 3000 + ArmCatch.AWAY + 1, 0F, arm(0F, 0F, 0.5F), false)), 1e-6F);
    }

    @Test
    void aCutInTheMiddleOfAnotherGoesOnFromWhereTheArmIs() {
        draw("RELOAD@0", 1000, 0F, arm(2F, 0F, 0.5F), false);
        draw("", 1010, 0F, arm(0F, 0F, 0.5F), false);
        float at = hand(draw("", 1110, 0F, arm(0F, 0F, 0.5F), false));
        assertEquals(1F, at, 0.01F);
        assertEquals(at, hand(draw("INSPECT@1120", 1120, 0F, arm(0F, 0F, 0.5F), false)), 1e-5F);
    }

    // a frame of an animation that began at 1000 with the hand at `first`
    private Matrix4f begun(long now, float first, Matrix4f arm) {
        return c.draw(GUN, "RELOAD@1000", now, 1000, body(0F), arm, new ArmCatch.Start(body(0F), arm(first, 0F, 0.5F)), 12, false, false, false);
    }

    @Test
    void theWayGoneBeforeTheFirstFrameIsNoJump() {
        draw("", 990, 0F, arm(0F, 0F, 0.5F), false);
        // the hand leaves the grip at once and is far by the first frame: it is where its path has it, then and after
        for (long t = 1045; t < 1300; t += 10) {
            Matrix4f on = arm((t - 1000) / 100F, 0F, 0.5F);
            assertEquals(on, begun(t, 0F, on), "at " + t);
        }
    }

    @Test
    void withoutItsStartTheSameWayIsCaughtUp() {
        draw("", 990, 0F, arm(0F, 0F, 0.5F), false);
        Matrix4f on = arm(0.45F, 0F, 0.5F);
        assertTrue(hand(c.draw(GUN, "RELOAD@1000", 1045, 1000, body(0F), on, null, 12, false, false, false)) < 0.1F);
    }

    @Test
    void aRealJumpIsTheSameHoweverLateItsFirstFrame() {
        Matrix4f on = arm(0F, 0F, 0.5F);
        draw("INSPECT@0", 990, 0F, arm(2F, 0F, 0.5F), false);
        begun(1000, 0F, on);
        float inTime = hand(begun(1060, 0F, on));
        c.lost();
        draw("INSPECT@0", 990, 0F, arm(2F, 0F, 0.5F), false);
        float late = hand(begun(1060, 0F, on));
        assertEquals(inTime, late, 1e-5F);
        assertTrue(late > 1.5F && late < 2F, "on its way: " + late);
        assertEquals(0F, hand(begun(1200, 0F, on)), 1e-5F);
    }

    @Test
    void anAnimationFoundInTheMiddleHasNoStart() {
        draw("", 1490, 0F, arm(0F, 0F, 0.5F), false);
        assertEquals(0F, hand(begun(1500, 0F, arm(2F, 0F, 0.5F))), 1e-5F);
        assertEquals(1F, hand(begun(1600, 0F, arm(2F, 0F, 0.5F))), 0.01F);
    }

    @Test
    void onlyAnArmDrawnJustNowAsksForTheStart() {
        assertFalse(c.changes(GUN, "RELOAD@1000", 1010), "never drawn");
        draw("", 990, 0F, arm(0F, 0F, 0.5F), false);
        assertTrue(c.changes(GUN, "RELOAD@1000", 1010));
        assertFalse(c.changes(GUN, "", 1010), "nothing new");
        assertFalse(c.changes(new Object(), "RELOAD@1000", 1010), "another gun");
        assertFalse(c.changes(GUN, "RELOAD@1000", 990 + ArmCatch.AWAY + 1), "away too long");
        c.lost();
        assertFalse(c.changes(GUN, "RELOAD@1000", 1010), "hidden");
    }
}
