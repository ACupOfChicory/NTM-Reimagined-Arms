package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import org.junit.jupiter.api.Test;

class HurtCapRuleTest {
    private static final HurtCapRule.Cap ALL = new HurtCapRule.Cap(17, 20);
    private static final HurtCapRule.Cap OWN = new HurtCapRule.Cap(8, 60);

    private static HurtCapRule.Ledger ledger() {
        return new HurtCapRule.Ledger(60);
    }

    private static float hit(HurtCapRule.Ledger l, HurtCapRule.Cap own, long now, float damage) {
        return HurtCapRule.take(l, ALL, own, now, 0F, damage).damage();
    }

    @Test void fourHitsOfOneTickShareTheRoom() {
        var l = ledger();
        assertEquals(15F, hit(l, null, 100, 15F));
        assertEquals(2F, hit(l, null, 100, 15F));
        assertEquals(0F, hit(l, null, 100, 15F));
        assertEquals(0F, hit(l, null, 100, 15F));
        assertEquals(17.0, l.lately(100, 20), 1e-9);
    }

    @Test void theRoomComesBackWithTheTickThatTookIt() {
        var l = ledger();
        assertEquals(10F, hit(l, null, 100, 10F));
        assertEquals(7F, hit(l, null, 110, 10F));
        assertEquals(0F, hit(l, null, 119, 10F));
        assertEquals(10F, hit(l, null, 120, 20F));
        assertEquals(7F, hit(l, null, 130, 20F));
    }

    @Test void aSetsOwnCapHoldsThreeSeconds() {
        var l = ledger();
        assertEquals(8F, hit(l, OWN, 100, 50F));
        assertEquals(0F, hit(l, OWN, 159, 50F));
        assertEquals(8F, hit(l, OWN, 160, 50F));
    }

    @Test void withoutItsOwnCapTheCommonOneIsLeft() {
        var l = ledger();
        assertEquals(8F, hit(l, OWN, 100, 50F));
        // the electric shock takes the set's cap away in the same second
        assertEquals(9F, hit(l, null, 105, 50F));
        // and the set's cap, back again, still sees what was lost without it
        assertEquals(0F, hit(l, OWN, 130, 50F));
    }

    @Test void theShieldCountsAndGetsBackWhatIsOver() {
        var l = ledger();
        var cut = HurtCapRule.take(l, ALL, null, 100, 12F, 10F);
        assertEquals(5F, cut.damage());
        assertEquals(0F, cut.shield());
        cut = HurtCapRule.take(l, ALL, null, 100, 3F, 10F);
        assertEquals(0F, cut.damage());
        assertEquals(3F, cut.shield());
    }

    @Test void anUncappedHitTakesTheRoomOfTheNext() {
        var l = ledger();
        HurtCapRule.pass(l, 100, 0F, Float.POSITIVE_INFINITY);
        assertEquals(0F, hit(l, null, 110, 5F));
        assertEquals(5F, hit(l, null, 160, 5F));
    }

    @Test void anotherWorldsClockHoldsNothing() {
        var l = ledger();
        hit(l, null, 5000, 17F);
        assertEquals(17F, hit(l, null, 10, 30F));
    }

    @Test void brokenDamageTakesNothing() {
        var l = ledger();
        assertEquals(0F, hit(l, null, 100, Float.NaN));
        assertEquals(0F, hit(l, null, 100, -4F));
        assertEquals(17F, hit(l, null, 100, Float.POSITIVE_INFINITY));
    }

    @Test void anIdleLedgerIsKnown() {
        var l = ledger();
        assertTrue(l.idle(100));
        hit(l, null, 100, 1F);
        assertFalse(l.idle(159));
        assertTrue(l.idle(160));
    }

    @Test void aWindowLongerThanTheLedgerIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> ledger().lately(100, 61));
    }

    // any window of any run of hits, not only the windows that end with one
    @Test void noWindowEverLosesMore() {
        var random = new Random(7);
        for (int run = 0; run < 200; run++) {
            boolean own = run % 2 == 1;
            var l = ledger();
            double[] lost = new double[400];
            for (int t = 0; t < lost.length; t++)
                for (int n = random.nextInt(4); n > 0; n--) {
                    float s = random.nextInt(3) == 0 ? random.nextFloat() * 5F : 0F, d = random.nextFloat() * 12F;
                    var cut = HurtCapRule.take(l, ALL, own ? OWN : null, t, s, d);
                    assertTrue(cut.damage() >= 0F && cut.damage() <= d && cut.shield() >= 0F && cut.shield() <= s);
                    lost[t] += (double) s - cut.shield() + cut.damage();
                }
            assertWindows(lost, ALL);
            if (own) assertWindows(lost, OWN);
        }
    }

    private static void assertWindows(double[] lost, HurtCapRule.Cap cap) {
        for (int from = 0; from + cap.ticks() <= lost.length; from++) {
            double sum = 0;
            for (int t = from; t < from + cap.ticks(); t++) sum += lost[t];
            assertTrue(sum <= cap.hp() + 1e-3, sum + " from " + from);
        }
    }
}
