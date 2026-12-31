package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import org.junit.jupiter.api.Test;

class HurtCapRuleTest {
    private static final HurtCapRule.Cap ALL = new HurtCapRule.Cap(17, 20);
    private static final HurtCapRule.Grows FLAT = HurtCapRule.Grows.flat(17), GROWS = new HurtCapRule.Grows(17, 20, 40);
    private static final HurtCapRule.Cap OWN = new HurtCapRule.Cap(8, 60);

    private static HurtCapRule.Ledger ledger() {
        return new HurtCapRule.Ledger(60);
    }

    private static float hit(HurtCapRule.Ledger l, HurtCapRule.Cap own, long now, float damage) {
        return HurtCapRule.take(l, FLAT, 20, own, null, now, 0F, damage).damage();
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
        var cut = HurtCapRule.take(l, FLAT, 20, null, null, 100, 12F, 10F);
        assertEquals(5F, cut.damage());
        assertEquals(0F, cut.shield());
        cut = HurtCapRule.take(l, FLAT, 20, null, null, 100, 3F, 10F);
        assertEquals(0F, cut.damage());
        assertEquals(3F, cut.shield());
    }

    @Test void anUncappedHitTakesTheRoomOfTheNext() {
        var l = ledger();
        HurtCapRule.pass(l, null, 100, 0F, Float.POSITIVE_INFINITY);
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
                    var cut = HurtCapRule.take(l, FLAT, 20, own ? OWN : null, null, t, s, d);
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

    private static float press(HurtCapRule.Ledger l, HurtCapRule.Cap own, Object shooter, long now, float damage) {
        return HurtCapRule.take(l, GROWS, 20, own, shooter == null ? null : new HurtCapRule.Press(shooter, now), now, 0F, damage).damage();
    }

    @Test void theCapGrowsWithTheStrike() {
        assertEquals(17, GROWS.of(5), 0);
        assertEquals(17, GROWS.of(17), 0);
        assertEquals(18.5, GROWS.of(28.5), 1e-9);
        assertEquals(20, GROWS.of(39.9999), 1e-3);
        assertEquals(Double.POSITIVE_INFINITY, GROWS.of(40), 0);
        assertEquals(17, HurtCapRule.Grows.flat(17).of(500), 0);
        assertEquals(Double.POSITIVE_INFINITY, HurtCapRule.Grows.NONE.of(1), 0);
        // a pack's numbers in the wrong order: never less than the first
        assertEquals(30, new HurtCapRule.Grows(30, 20, 40).of(35), 0);
        assertEquals(50, new HurtCapRule.Grows(50, 20, 40).of(60), 0);
    }

    @Test void oneStrongStrikeLeavesALifeAndAnOverkillDoesNot() {
        assertEquals(18.0435F, press(ledger(), null, null, 100, 25F), 1e-3F);
        assertEquals(40F, press(ledger(), null, null, 100, 40F));
        // full health and thirty more hearts' worth: the whole of it still
        assertEquals(65F, press(ledger(), null, null, 100, 65F));
        // a set's own cap holds an overkill as well
        assertEquals(8F, press(ledger(), OWN, null, 100, 65F));
    }

    @Test void thePelletsOfAPressAreOneStrike() {
        for (float all : new float[] {10F, 17F, 25F, 39F, 40.01F, 65F}) for (int pellets : new int[] {1, 2, 8, 13}) {
            var l = ledger();
            double taken = 0;
            for (int i = 0; i < pellets; i++) taken += press(l, null, "one", 100, all / pellets);
            assertEquals(Math.min(all, GROWS.of(all)), taken, 1e-3, all + " in " + pellets);
        }
        var l = ledger();
        for (int i = 0; i < 4; i++) press(l, null, "one", 100, 12F);
        assertEquals(48, l.lately(100, 20), 1e-4, "what was held of the first ones came with the one that made it an overkill");
    }

    @Test void aCrowdOrABurstIsNoOverkill() {
        var l = ledger();
        double taken = 0;
        for (int i = 0; i < 10; i++) taken += press(l, null, "shooter " + i, 100, 15F);
        assertEquals(17, taken, 1e-4);
        l = ledger();
        taken = 0;
        for (int t = 0; t < 20; t++) taken += press(l, null, "one", 100 + t, 10F);
        assertEquals(17, taken, 1e-4);
        // two strong ones at once: the stronger one's cap, not both
        l = ledger();
        assertEquals(20, press(l, null, "a", 100, 25F) + press(l, null, "b", 100, 39.99F), 0.01);
    }

    @Test void aHeadshotCountsForItsPress() {
        var l = ledger();
        var press = new HurtCapRule.Press("one", 100);
        HurtCapRule.pass(l, press, 100, 0F, 30F);
        assertEquals(10F, HurtCapRule.take(l, GROWS, 20, null, press, 100, 0F, 10F).damage());
    }

    @Test void theShieldOfAnOverkillIsNotGivenBack() {
        var l = ledger();
        var press = new HurtCapRule.Press("one", 100);
        var first = HurtCapRule.take(l, GROWS, 20, null, press, 100, 20F, 0F);
        assertEquals(20F - (float) GROWS.of(20), first.shield(), 1e-4F);
        var second = HurtCapRule.take(l, GROWS, 20, null, press, 100, 5F, 20F);
        assertEquals(0F, second.shield());
        // the shield has its share back, so health bears it
        assertEquals(20F + first.shield(), second.damage(), 1e-4F);
    }
}
