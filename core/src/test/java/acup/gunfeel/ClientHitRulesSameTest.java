package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Random;
import org.junit.jupiter.api.Test;

/** ClientHitRules against the expressions ClientHits and HitReports had, word for word */
class ClientHitRulesSameTest {
    private static final float[] FLOATS = { Float.NaN, Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY, -0F, 0F, Float.MIN_VALUE,
            -1F, .999F, 1F, Float.MAX_VALUE, -Float.MAX_VALUE };

    @Test
    void numbers() {
        // ClientHits.patience
        int[] latencies = { Integer.MIN_VALUE, -1000, -1, 0, 1, 49, 50, 51, 99, 100, 101, 749, 750, 751, 1000, 100000, Integer.MAX_VALUE };
        for (int latency : latencies) assertEquals(Math.clamp((int) Math.ceil(latency / 50.0) + 5, 5, 20), ClientHitRules.patience(latency), "" + latency);
        for (int latency = -200; latency < 2000; latency++)
            assertEquals(Math.clamp((int) Math.ceil(latency / 50.0) + 5, 5, 20), ClientHitRules.patience(latency));
        var random = new Random(0xc11e);
        int[] lives = { Integer.MIN_VALUE, -5, 0, 1, 2, 40, 200, 1000, Integer.MAX_VALUE };
        for (int i = 0; i < 20000; i++) {
            double speed = i % 50 == 0 ? Double.NaN : random.nextDouble() * 20, motion = random.nextDouble() * 3;
            int expires = i % 3 == 0 ? lives[random.nextInt(lives.length)] : random.nextInt(400) - 10;
            // ClientHits.announced
            double old = speed * motion * Math.max(1.0, (double) expires) * 2 + 16;
            assertEquals(Double.doubleToRawLongBits(old), Double.doubleToRawLongBits(ClientHitRules.reach(speed, motion, expires)));
            int ticks = i % 7 == 0 ? lives[random.nextInt(lives.length)] : random.nextInt(300) - 5;
            float age = i % 5 == 0 ? FLOATS[random.nextInt(FLOATS.length)]
                    : i % 5 == 1 ? (float) (ticks + 1 - 1e-3) + (random.nextInt(5) - 2) * Math.ulp((float) ticks + 1)
                    : i % 5 == 2 ? (float) (ticks + 1e-3) + (random.nextInt(5) - 2) * Math.ulp((float) ticks + 1)
                    : i % 5 == 3 ? expires + 1 + (random.nextInt(5) - 2) * Math.ulp((float) expires + 1)
                    : random.nextFloat() * 400 - 10;
            // ClientHits.check, hold, candidates, claim
            assertEquals(!Float.isFinite(age) || age < 0 || age > expires + 1, ClientHitRules.badAge(age, expires), age + " " + expires);
            assertEquals(age >= ticks + 1 - 1e-3, ClientHitRules.testedThrough(age, ticks), age + " " + ticks);
            assertEquals(age > ticks + 1e-3, ClientHitRules.later(age, ticks), age + " " + ticks);
            assertEquals(age <= ticks + 1e-3, ClientHitRules.due(age, ticks), age + " " + ticks);
        }
    }

    /** HitReports.zone as it was, the head and the limb test given */
    private static byte oldZone(ModelHeads.Hit head, boolean limb, int[] asked) {
        if (!head.applied()) return 0;
        if ((!head.head() || head.source().equals("height")) && limb(limb, asked)) return 2;
        return head.head() ? (byte) 1 : (byte) 0;
    }

    private static boolean limb(boolean limb, int[] asked) {
        asked[0]++;
        return limb;
    }

    @Test
    void parts() {
        assertEquals(0, ClientHitRules.BODY);
        assertEquals(1, ClientHitRules.HEAD);
        assertEquals(2, ClientHitRules.LIMB);
        for (boolean applied : new boolean[] { false, true }) for (boolean head : new boolean[] { false, true })
            for (String source : new String[] { "height", "model", "client", "" }) for (boolean limb : new boolean[] { false, true }) {
                var hit = new ModelHeads.Hit(applied, head, source, "x", .5F);
                int[] oldAsked = { 0 }, nowAsked = { 0 };
                byte old = oldZone(hit, limb, oldAsked);
                byte now = ClientHitRules.zone(hit, () -> limb(limb, nowAsked));
                String what = applied + " " + head + " " + source + " " + limb;
                assertEquals(old, now, what);
                assertEquals(oldAsked[0], nowAsked[0], "the limb asked " + what);
            }
        // ClientHits.part
        for (int z = Byte.MIN_VALUE; z <= Byte.MAX_VALUE; z++) {
            byte zone = (byte) z;
            ModelHeads.Hit old = switch (zone) {
                case 1 -> new ModelHeads.Hit(true, true, "client", "клиент стрелка", 1F);
                case 2 -> new ModelHeads.Hit(true, false, "limbs", "клиент стрелка", 1F);
                default -> new ModelHeads.Hit(true, false, "client", "клиент стрелка", 1F);
            };
            var now = ClientHitRules.part(zone);
            assertEquals(old.applied(), now.applied());
            assertEquals(old.head(), now.head());
            assertEquals(old.source(), now.source());
            assertEquals(old.reason(), now.reason());
            assertEquals(Float.floatToRawIntBits(old.confidence()), Float.floatToRawIntBits(now.confidence()));
        }
    }
}
