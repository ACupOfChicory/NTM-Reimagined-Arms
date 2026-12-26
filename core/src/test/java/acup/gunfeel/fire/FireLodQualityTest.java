package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import acup.gunfeel.Quality;
import acup.gunfeel.QualityTable;

// Voxel fire at every step of the quality: fewer cubes the lower the step, but as much of the screen covered, so a puddle
// or a burning mob is seen as well at minimal as at high.
class FireLodQualityTest {
    private static final double[] FAR = {1, 4, 6, 10, 16, 24, 32, 48, 80};

    @AfterEach void asItWas() throws Exception {
        now(Quality.HIGH);
    }

    private static void now(Quality q) throws Exception {
        var f = Quality.class.getDeclaredField("now");
        f.setAccessible(true);
        f.set(null, q);
    }

    @Test void asMuchIsCoveredAtEveryStep() throws Exception {
        for (Quality q : Quality.values()) for (int kind = FireLod.BODY; kind <= FireLod.LUMP; kind++) for (double far : FAR) {
            now(q);
            FireLod.viewKnown = true;
            FireLod.viewX = FireLod.viewY = FireLod.viewZ = 0;
            FireRng dice = new FireRng(11);
            double covered = 0;
            int n = 60_000;
            for (int i = 0; i < n; i++) {
                float s = FireLod.thin(kind, far, 0, 0, dice);
                covered += s * s;
            }
            FireLod.viewKnown = false;
            assertEquals(1, covered / n, 0.05, q + " " + FireLod.NAMES[kind] + " " + far);
        }
    }

    @Test void nearByAllStepsAreTheSame() throws Exception {
        for (Quality q : Quality.values()) for (int kind = 0; kind < FireLod.NAMES.length; kind++) {
            now(q);
            assertEquals(1F, FireLod.size(kind, 4 * 4), q + " " + kind);
        }
    }

    @Test void aLowerStepHasNoMoreCubes() throws Exception {
        for (int kind = 0; kind < FireLod.NAMES.length; kind++) for (double far : FAR) {
            float last = Float.MAX_VALUE;
            for (Quality q : Quality.values()) {
                now(q);
                float s = FireLod.size(kind, far * far);
                assertTrue(s <= last, q + " " + kind + " " + far);
                last = s;
            }
        }
        assertEquals(1F, QualityTable.FIRE_FAR.at(Quality.HIGH));
    }
}
