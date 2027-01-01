package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

// A gun that fires on the run (the GL-54): what ends its holder's sprint, and the gun up between two shots.
class RunFireTest {
    private static final float DT = 1F / 60F;

    @Test
    void onlyAimingEndsTheSprintOfAGunThatFiresOnTheRun() {
        assertTrue(SprintHold.stops(true, false, true, false));
        assertFalse(SprintHold.stops(true, false, false, true));
        // any other gun: aiming and a fire key
        assertTrue(SprintHold.stops(true, true, true, false));
        assertTrue(SprintHold.stops(true, true, false, true));
        assertFalse(SprintHold.stops(true, true, false, false));
        // the delay off for all: nothing ends it
        assertFalse(SprintHold.stops(false, false, true, true));
    }

    private static float sprint(WalkSprintBase.Walker w, float seconds, boolean shot) {
        float most = 0F;
        for (float t = 0F; t < seconds; t += DT) {
            w.shot = shot && t == 0F;
            w.weights(DT, 0F, false, true, true, true, false, false);
            most = Math.max(most, w.sprint);
        }
        return most;
    }

    @Test
    void theGunStaysUpBetweenShotsOnTheRun() {
        var w = new WalkSprintBase.Walker();
        w.fromTheRun = true;
        assertEquals(1F, sprint(w, 1F, false), 1e-3F);
        sprint(w, 0.4F, true);
        assertEquals(0F, w.sprint);
        // clicks 0.8 s apart: it never leaves for the sprint pose
        for (int i = 0; i < 4; i++) assertEquals(0F, sprint(w, 0.8F, true));
        // and a while after the last one it does
        assertEquals(1F, sprint(w, 2F, false), 1e-3F);
    }

    @Test
    void anotherGunGoesBackAsBefore() {
        var w = new WalkSprintBase.Walker();
        sprint(w, 1F, false);
        assertTrue(sprint(w, 0.8F, true) > 0.5F);
        assertEquals(0F, w.ready);
    }
}
