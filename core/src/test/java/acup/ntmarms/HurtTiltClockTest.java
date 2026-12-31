package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The view's tilt under NTM's hits, which pass the game's cooldown: one for a shot's pellets, no jerk a round. */
class HurtTiltClockTest {
    // the view's angle a quarter of a tick apart, as GameRenderer.bobHurt turns it: the biggest change between two
    private static float jump(HurtTiltClock clock, int from, int to, java.util.function.IntConsumer tick) {
        float last = 0F, max = 0F;
        for (int t = from; t < to; t++) {
            tick.accept(t);
            for (int q = 0; q < 4; q++) {
                float time = clock.left(t) - q / 4F;
                float now = time < 0F ? 0F : HurtTilt.tilt(time / HurtTiltClock.TICKS, 1.0);
                max = Math.max(max, Math.abs(now - last));
                last = now;
            }
        }
        return max;
    }

    @Test
    void aHitTiltsAsTheGames() {
        var clock = new HurtTiltClock();
        assertEquals(-1, clock.left(100));
        clock.hit(100, 90F, false);
        // the game's hurtTime: 10 on the hit's tick, one less a tick
        for (int t = 0; t <= 10; t++) assertEquals(10 - t, clock.left(100 + t));
        assertEquals(-1, clock.left(111));
        assertEquals(90F, clock.dir());
    }

    @Test
    void aShotsPelletsTiltOnce() {
        var clock = new HurtTiltClock();
        for (int i = 0; i < 8; i++) clock.hit(50, 10F, false);
        // the far ones a tick or two behind
        clock.hit(51, 14F, false);
        clock.hit(52, 6F, false);
        assertEquals(1, clock.count());
        assertEquals(7, clock.left(53));
        assertEquals(10F, clock.dir(), "the tilt under way keeps its way");
    }

    @Test
    void aBurstDoesNotJerk() {
        var one = new HurtTiltClock();
        float smooth = jump(one, 0, 30, t -> {
            if (t == 0) one.hit(t, 0F, false);
        });
        var burst = new HurtTiltClock();
        assertEquals(smooth, jump(burst, 0, 60, t -> {
            if (t % 2 == 0) burst.hit(t, 0F, false);
        }), 1e-4F);
        assertEquals(6, burst.count(), "every half a second, as the game's cooldown lets");
    }

    @Test
    void theBurningNoOftenerThanFire() {
        var clock = new HurtTiltClock();
        for (int t = 0; t < 100; t += FlamerScheme.BATCH) clock.hit(t, 0F, true);
        assertEquals(5, clock.count(), "once a second");
        // a tick early or late on the way
        var late = new HurtTiltClock();
        for (int t : new int[] {0, 10, 19, 30, 39, 51}) late.hit(t, 0F, true);
        assertEquals(3, late.count());
        // nor right after a bullet's
        clock.hit(100, 0F, false);
        clock.hit(110, 0F, true);
        assertEquals(6, clock.count());
    }

    @Test
    void anotherHitsTiltIsNotCut() {
        var clock = new HurtTiltClock();
        // a fist's: the game's hurtTime 7 at tick 20
        clock.other(20, 7, 45F);
        clock.hit(21, 90F, false);
        assertEquals(6, clock.left(21));
        assertEquals(45F, clock.dir());
        assertEquals(0, clock.count());
        clock.hit(27, 90F, false);
        assertEquals(10, clock.left(27));
        assertEquals(90F, clock.dir());
    }

    @Test
    void aNewLifeStartsAnew() {
        var clock = new HurtTiltClock();
        clock.hit(5000, 0F, false);
        assertEquals(-1, clock.left(3));
        clock.hit(3, 0F, false);
        assertEquals(10, clock.left(3));
        clock.clear();
        assertTrue(clock.left(3) < 0);
    }
}
