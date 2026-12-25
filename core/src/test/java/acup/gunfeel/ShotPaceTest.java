package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ShotPaceTest {
    @Test
    void onlyAShorterPauseIsFaster() {
        assertEquals(0.6F, ShotPace.of(25, 15));
        assertEquals(1F, ShotPace.of(25, 25));
        assertEquals(1F, ShotPace.of(3, 12));
        assertEquals(1F, ShotPace.of(0, 15));
        assertEquals(1F, ShotPace.of(25, 0));
    }

    @Test
    void everyTickOfNtmsComesOnceAndInOrder() {
        for (float pace : new float[] {0.3F, 0.6F, 0.68F, 0.96F, 1F}) {
            int next = 0;
            for (int tick = 0; tick < 60; tick++) {
                assertEquals(next, ShotPace.first(tick, pace), "pace " + pace + ", tick " + tick);
                next = ShotPace.first(tick + 1, pace);
                assertTrue(next > ShotPace.first(tick, pace), "a tick plays at least one of NTM's");
            }
            assertTrue(next >= 60);
        }
    }

    // NTM closes a bolt on tick 16 of 25: at a pause of 15 the next shot came first, and the sound never did
    @Test
    void theBoltClosesBeforeTheNextShot() {
        int[][] guns = {{25, 15}, {25, 17}};
        for (int[] g : guns) {
            float pace = ShotPace.of(g[0], g[1]);
            int at = 0;
            while (ShotPace.first(at + 1, pace) <= 16) at++;
            assertEquals(Math.round(16 * pace), at);
            assertTrue(at < g[1]);
        }
    }
}
