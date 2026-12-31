package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.*;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

// A pistol drawn for the first time: NTM's rest pose is read in a pass of its own before the first frame (Arms.measuring),
// so its hip place is known while the draw animation still plays.
class PistolFirstDrawTest {
    boolean animating;

    final PistolPlaces<Object> places = new PistolPlaces<>(new PistolPlaces.Guns<Object>() {
        public boolean animating() { return animating; }
        public boolean ends(Object item, Vector3f back, Vector3f front) {
            back.set(0.1F, 0F, 0.3F);
            front.set(0.1F, 0.05F, 1.1F);
            return true;
        }
        public boolean middle(Object item, Vector3f out) {
            out.set(0.1F, 0F, 0.7F);
            return true;
        }
        public Vector3f[] corners(Object item) { return new Vector3f[] {new Vector3f(0.05F, -0.2F, 0.3F), new Vector3f(0.15F, 0.1F, 1.1F)}; }
        public Matrix4f moved(Object item) { return new Matrix4f(); }
    });

    // one drawing of the gun by NTM, measured at its end; the hip place it was given
    Vector3f draw(Object gun, boolean measured) {
        Vector3f hip = new Vector3f();
        places.setup();
        assertTrue(places.placing());
        boolean placed = places.hip(new Matrix4f(), gun, 0, -0.1, 0.4, hip);
        places.framed(new Matrix4f().translate(0.1F, -0.1F, 0.4F), gun);
        if (measured) places.placed(gun);
        return placed ? hip : null;
    }

    @Test
    void theRestPoseReadFirstGivesTheHipPlaceDuringTheDraw() {
        places.view(new Matrix4f());
        // the rest pose's pass: no animation in it
        animating = false;
        assertNull(draw("pistol", true));
        // the draw animation from its first frame on, then the gun at rest
        animating = true;
        Vector3f first = draw("pistol", true);
        assertNotNull(first, "the first frame of the draw");
        assertEquals(first, draw("pistol", true));
        animating = false;
        assertEquals(first, draw("pistol", true), "the draw's end");
    }

    @Test
    void withoutItThePlaceIsKnownOnlyAfterTheDraw() {
        places.view(new Matrix4f());
        animating = true;
        assertNull(draw("pistol", true));
        assertNull(draw("pistol", true));
        animating = false;
        assertNull(draw("pistol", true));
        assertNotNull(draw("pistol", true));
    }
}
