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

    /** 26.2's PistolHold before the decision came to core: which gun is asked for its measures, and when they count */
    private static final class Old {
        final java.util.Set<Object> asked = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        Object now;

        boolean asks(Object item, java.util.function.BooleanSupplier scoped) {
            if (asked.contains(item) || !PistolPlace.on() && !PistolPlace.aimOn()) return false;
            asked.add(item);
            if (PistolPlace.on() || !scoped.getAsBoolean()) now = item;
            return now != null;
        }
    }

    @Test
    void eachGunIsMeasuredOnceAsBefore() {
        float hold = Config.pistolHold, aim = Config.aimHold;
        String kick = Config.kickPreset;
        boolean enabled = Config.enabled;
        try {
            Config.enabled = true;
            int passes = 0;
            for (int bits = 0; bits < 32; bits++) {
                Old old = new Old();
                var now = new PistolPlaces<Object>(null);
                boolean scoped = (bits & 8) != 0, over = (bits & 16) != 0;
                Object[] guns = {"first", "second", "first", "third"};
                for (int i = 0; i < guns.length; i++) {
                    // the settings of the second gun drawn are the other way round
                    int b = i == 1 ? ~bits : bits;
                    Config.pistolHold = (b & 1) != 0 ? 1F : 0F;
                    Config.aimHold = (b & 2) != 0 ? 1F : 0F;
                    Config.kickPreset = (b & 4) != 0 ? "pistol" : "default";
                    boolean asks = old.asks(guns[i], () -> scoped);
                    assertEquals(asks, now.asks(guns[i], () -> scoped), bits + ", " + i);
                    for (Object gun : new Object[] {"first", "second", "third", null}) assertEquals(gun == old.now, now.measures(gun), bits + ", " + i + ", " + gun);
                    if (!asks) continue;
                    passes++;
                    if (over) {
                        old.now = null;
                        assertFalse(now.over(guns[i]), "nothing was measured");
                    }
                }
            }
            assertTrue(passes > 10, passes + " passes");
        } finally {
            Config.pistolHold = hold;
            Config.aimHold = aim;
            Config.kickPreset = kick;
            Config.enabled = enabled;
        }
    }
}
