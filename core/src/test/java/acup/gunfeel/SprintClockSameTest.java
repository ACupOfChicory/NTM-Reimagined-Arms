package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.SplittableRandom;

import org.junit.jupiter.api.Test;

/** SprintClock against main 9310864's SprintFire.tick and step (the time and the tick, with the reads as arguments). */
class SprintClockSameTest {
    // main's State and the lines of tick that use it, word for word
    static final class Old {
        float time;
        int tick = Integer.MIN_VALUE;

        static float step(float time, boolean sprinting, float max, float dt) {
            float t = sprinting ? Math.min(max, time + dt) : time - dt;
            return t < 1e-4F ? 0F : t;
        }

        // the result: -1 the tick was counted already, -2 off, else the time before the step
        float tick(int now, boolean on, boolean sprinting, float max) {
            if (tick == now) return -1F;
            if (now != tick + 1) time = 0F;
            tick = now;
            if (!on) {
                time = 0F;
                return -2F;
            }
            float before = time;
            time = step(time, sprinting, max, 0.05F);
            return before;
        }
    }

    // the new tick's lines over SprintClock
    static float now(SprintClock s, int now, boolean on, boolean sprinting, float max) {
        if (!s.next(now)) return -1F;
        if (!on) {
            s.time = 0F;
            return -2F;
        }
        return s.advance(sprinting, max);
    }

    @Test
    void sameClock() {
        SplittableRandom r = new SplittableRandom(5L);
        int stepped = 0, missed = 0, again = 0, full = 0;
        for (int run = 0; run < 500; run++) {
            Old o = new Old();
            SprintClock n = new SprintClock();
            int t = r.nextInt(-5, 100_000);
            if (r.nextInt(20) == 0) t = Integer.MAX_VALUE - r.nextInt(50);
            float max = switch (r.nextInt(5)) {
                case 0 -> 0F;
                case 1 -> 0.15F;
                case 2 -> 0.05F;
                case 3 -> -0.1F;
                default -> (float) r.nextDouble(0, 2);
            };
            boolean sprint = r.nextBoolean();
            for (int k = 0; k < 400; k++) {
                int roll = r.nextInt(30);
                if (roll == 0) t += r.nextInt(2, 40);
                else if (roll != 1) t++;
                if (roll == 0) missed++;
                if (roll == 1) again++;
                if (r.nextInt(8) == 0) sprint = !sprint;
                boolean on = r.nextInt(25) != 0;
                if (r.nextInt(100) == 0) max = (float) r.nextDouble(0, 1);
                float a = o.tick(t, on, sprint, max), b = now(n, t, on, sprint, max);
                String where = "run " + run + " tick " + k;
                assertEquals(Float.floatToRawIntBits(a), Float.floatToRawIntBits(b), where + " result");
                assertEquals(Float.floatToRawIntBits(o.time), Float.floatToRawIntBits(n.time), where + " time");
                assertEquals(o.tick, n.tick, where + " tick");
                if (b >= 0F) stepped++;
                if (n.time > 0F && n.time == max) full++;
            }
        }
        assertTrue(stepped > 100_000 && missed > 3000 && again > 3000 && full > 10_000, stepped + " " + missed + " " + again + " " + full);
    }

    @Test
    void sameStep() {
        SplittableRandom r = new SplittableRandom(9L);
        for (int i = 0; i < 200_000; i++) {
            float time = r.nextInt(10) == 0 ? 0F : (float) r.nextDouble(-0.2, 2), max = (float) r.nextDouble(-0.1, 2);
            float dt = r.nextInt(4) == 0 ? 0.05F : (float) r.nextDouble(0, 0.2);
            boolean s = r.nextBoolean();
            assertEquals(Float.floatToRawIntBits(Old.step(time, s, max, dt)), Float.floatToRawIntBits(SprintClock.step(time, s, max, dt)), "step " + i);
        }
    }
}
