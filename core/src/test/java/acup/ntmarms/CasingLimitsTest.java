package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

/** NTM's casings kept in one array of places are limited as those that are objects of a list. */
class CasingLimitsTest {
    private static CasingLimits<float[]> limits() {
        return new CasingLimits<>(new CasingLimits.Staff<>() {
            public boolean known(float[] c) { return true; }
            public float x(float[] c) { return c[0]; }
            public float y(float[] c) { return c[1]; }
            public float z(float[] c) { return c[2]; }
            public boolean inView(float x, float y, float z) { return x + z > -10; }
        });
    }

    @Test
    void theArrayAsTheList() {
        Random r = new Random(11);
        int some = 0;
        CasingLimits<float[]> a = limits(), b = limits();
        for (int frame = 0; frame < 300; frame++) {
            int n = r.nextInt(700), max = r.nextInt(5) == 0 ? -1 : r.nextInt(150);
            List<float[]> list = new ArrayList<>();
            float[] places = new float[n * 3 + r.nextInt(9)];
            for (int i = 0; i < n; i++) {
                float[] c = {(r.nextFloat() - 0.5F) * 110, r.nextFloat() * 6 - 3, (r.nextFloat() - 0.5F) * 110};
                list.add(c);
                System.arraycopy(c, 0, places, i * 3, 3);
            }
            assertTrue(a.begin(list, max));
            b.begin(places, n, max);
            for (float[] c : list) assertEquals(a.body(c[0], c[1], c[2]), b.body(c[0], c[1], c[2]));
            assertEquals(a.drawn(), b.drawn());
            assertEquals(n, b.alive());
            some += b.drawn();
        }
        assertTrue(some > 1000);
    }

    // a casing's body is drawn farther off at a higher quality step, and the one at the feet at every step
    @Test
    void theStepsDistance() {
        CasingLimits<float[]> w = limits();
        for (Quality q : Quality.values()) QualitySteps.at(q, () -> {
            float far = QualityTable.CASING_FAR.at(q);
            for (int max : new int[] {-1, 10}) {
                w.begin(new float[] {1, 0, 0}, 1, max);
                assertTrue(w.body(1, 0, 0), q.id);
                assertTrue(w.body(0, 0, far - 0.1F), q.id);
                assertFalse(w.body(0, 0, far + 0.1F), q.id);
            }
        });
        assertEquals((float) CasingLimits.FAR, QualityTable.CASING_FAR.at(Quality.HIGH));
    }
}
