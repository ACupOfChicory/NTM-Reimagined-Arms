package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

class AiSoldierSmokeParityTest {
    static boolean invoke(boolean old, HatchSmokeFixture f, boolean over, HatchSmokeFixture.Vector at, long tick) {
        var b = f.bots.get((int) (tick % f.bots.size()));
        if (over) return old ? OldSoldierSmoke.smokeOver(f, b.s, b, f.level, at, tick) : AiSmokeBase.smokeOver(f, b.s, b, f.level, at, tick);
        return old ? OldSoldierSmoke.smoke(f, b.s, b, f.level, at, tick) : AiSmokeBase.smoke(f, b.s, b, f.level, at, tick);
    }

    @Test void twoThousandSmokeHistories() {
        long[] noSmoke = new long[6];
        long[] threw = new long[2];
        for (int history = 0; history < 2000; history++) {
            var a = new HatchSmokeFixture(1 + history % 6);
            var b = new HatchSmokeFixture(1 + history % 6);
            try {
                for (int t = 0; t < 200; t++) {
                    a.perturb(history + 211, t);
                    b.perturb(history + 211, t);
                    if (t % 10 == 0) {
                        for (var f : new HatchSmokeFixture[] {a, b}) for (var bot : f.bots) {
                            bot.s.lastSmoke = Long.MIN_VALUE / 2;
                            bot.s.throwUntil = Long.MIN_VALUE;
                        }
                    }
                    var at = new HatchSmokeFixture.Vector(t % 9 == 0 ? 21 : 55.12345, -17.213, t % 9 == 0 ? 21 : 77.9991);
                    boolean over = t % 2 == 0;
                    boolean x = invoke(true, a, over, at, 500 + t);
                    boolean y = invoke(false, b, over, at, 500 + t);
                    assertEquals(x, y, history + ":" + t);
                    assertEquals(a.journal, b.journal, "journal " + history + ":" + t);
                    assertEquals(a.snapshot(), b.snapshot(), "state " + history + ":" + t);
                    if (y) threw[over ? 1 : 0]++;
                }
                for (int i = 0; i < 6; i++) noSmoke[i] += b.noSmoke[i];
            } finally { a.close(); b.close(); }
        }
        System.out.println("Дым: 2000 историй × 200 тиков; noSmoke=" + Arrays.toString(noSmoke) + "; smoke/smokeOver=" + Arrays.toString(threw));
        for (int i = 0; i < noSmoke.length; i++) assertTrue(noSmoke[i] > 0, "noSmoke " + i);
        assertTrue(threw[0] > 0 && threw[1] > 0);
    }
}
