package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import org.junit.jupiter.api.Test;

/** A blow between players: the pace of the heavy ones, the stun, the drink and the gauntlet's shell. */
class MeleeRuleTest {
    private static final HurtNumbers N = HurtNumbers.get();
    private static final double SWORD = 12.5;
    private final MeleeRule rule = new MeleeRule(N);
    private final UUID one = new UUID(1, 1), two = new UUID(2, 2);

    @Test
    void aSwordIsAsFastAsTheGameHasIt() {
        for (String sword : new String[]{"desh_sword", "cmb_sword", "dnt_sword"}) {
            assertEquals(0, rule.rest(sword, SWORD), sword);
            for (int t = 0; t < 40; t += 3) assertEquals(1, rule.pace(one, sword, 1000 + t, 1, SWORD, 1), sword);
        }
        // the game's own rest of an axe and of a mace
        assertEquals(0, rule.rest("bismuth_axe", 20));
        assertEquals(0, rule.rest("mace", 33.3));
        assertEquals(0, rule.rest("no_such_blade", SWORD));
    }

    @Test
    void aHammerWaitsForTheTable() {
        assertEquals(40, rule.rest("schrabidium_hammer", SWORD));
        assertEquals(30, rule.rest("shimmer_sledge", SWORD));
        assertEquals(28, rule.rest("smashing_hammer", 16.7));
        assertEquals(1, rule.pace(one, "schrabidium_hammer", 1000, 1, SWORD, 1), "the first blow is a whole one");
        double half = rule.pace(one, "schrabidium_hammer", 1020, 1, SWORD, 1);
        assertEquals(MeleeRule.weak(20.5 / 40), half, 1e-9);
        assertEquals(half, rule.pace(one, "schrabidium_hammer", 1020, 1, SWORD, 1), "the same blow on another");
        assertEquals(1, rule.pace(two, "schrabidium_hammer", 1020, 1, SWORD, 1), "another's hand");
        assertEquals(1, rule.pace(one, "schrabidium_hammer", 1060, 1, SWORD, 1));
        // Haste shortens the table's rest as it does the game's
        assertEquals(1, rule.pace(one, "schrabidium_hammer", 1080, 1, SWORD, 0.5));
        // a blow of another item starts the rest too
        rule.pace(one, "desh_sword", 1200, 1, SWORD, 1);
        assertTrue(rule.pace(one, "schrabidium_hammer", 1212, 1, SWORD, 1) < 0.4);
        assertEquals(1, rule.pace(one, "schrabidium_hammer", 5, 1, SWORD, 1), "another world's clock");
    }

    @Test
    void aBlowAtOneStillSafeTiresNoHand() {
        assertEquals(1, rule.again(one), "nobody's last blow");
        rule.pace(one, "schrabidium_hammer", 1000, 1, 10, 1);
        double half = rule.pace(one, "schrabidium_hammer", 1020, 1, 10, 1);
        assertEquals(half, rule.again(one));
        assertEquals(1, rule.pace(one, "schrabidium_hammer", 1060, 1, 10, 1), "counted from the blow that struck");
        // 1.7.10's half second of safety is a sword's own rest
        assertEquals(0, rule.rest("desh_sword", 10));
        assertEquals(20, rule.rest("fist", 10));
    }

    @Test
    void hittingOftenBringsNoMore() {
        // HP a second of a hammer on one who stands: struck at any pace no more than at the table's
        double whole = 20.0 / 40;
        for (int every : new int[]{1, 5, 10, 13, 20, 30, 40}) {
            var r = new MeleeRule(N);
            double sum = 0, last = 0;
            int until = 0;
            for (int t = 0; t < 4000; t += every) {
                double swing = Math.min(1, (every + 0.5) / SWORD);
                double share = MeleeRule.weak(swing) * r.pace(one, "schrabidium_hammer", 10_000 + t, swing, SWORD, 1);
                // the game's half a second: only what is over the last blow
                if (t >= until) {
                    until = t + 10;
                    sum += last = share;
                } else if (share > last) {
                    sum += share - last;
                    last = share;
                }
            }
            // the first ones come whole; a weak blow is never nothing, as in the game
            assertTrue(sum / 200 <= whole * 1.1, every + " ticks: " + sum / 200);
        }
    }

    @Test
    void aSlowedBlowIsNotWonBackByACritical() {
        double pace = 0.5;
        double ntm = N.bladeLine("shimmer_sledge").force().ntm();
        assertEquals(ntm * 0.5, rule.paced("shimmer_sledge", (float) ntm, 1, pace), 1e-3);
        assertEquals(ntm * 1.2 * 0.5, rule.paced("shimmer_sledge", (float) ntm * 1.5F, 1, pace), 1e-3);
        assertEquals(45F, rule.paced("shimmer_sledge", 45F, 1, 1), "a whole one is the door's to weigh");
    }

    @Test
    void aStunLastsASecondOnceInFive() {
        assertEquals(20, rule.stunTicks());
        assertEquals(0.6, rule.stunSpeed(), 1e-9);
        assertTrue(rule.stuns("desh_sword"));
        assertFalse(rule.stuns("dnt_sword"));
        assertFalse(rule.stuns("no_such_blade"));
        assertTrue(rule.stun(one, 100));
        assertFalse(rule.stun(one, 199));
        assertTrue(rule.stun(two, 150));
        assertTrue(rule.stun(one, 200));
        rule.forget(one);
        assertTrue(rule.stun(one, 201));
    }

    @Test
    void aBlowPaysOnce() {
        assertTrue(rule.first(one, 100));
        assertFalse(rule.first(one, 100), "a sweep's");
        assertTrue(rule.first(two, 100));
        assertTrue(rule.first(one, 101));
    }

    @Test
    void aBladeGivesNoMoreThanItTook() {
        assertEquals(0.25F, rule.drinks("cmb_sword", 9F));
        assertEquals(0.1F, rule.drinks("cmb_sword", 0.1F), 1e-6F);
        assertEquals(0F, rule.drinks("cmb_sword", 0F));
        assertEquals(0F, rule.drinks("desh_sword", 9F));
        assertEquals(0F, rule.drinks("no_such_blade", 9F));
    }

    @Test
    void aShellIsOneBlow() {
        double whole = N.bladeLine(MeleeRule.GAUNTLET).force().ntm();
        var shell = rule.shell(one, 1000);
        assertSame(shell, rule.shell(one, 1000), "the pellets of one shell");
        double sum = 0;
        for (int i = 0; i < 8; i++) sum += shell.takes(3.75F);
        assertEquals(whole, sum, 1e-3, "a magnum of 30");
        assertEquals(0F, shell.takes(5F));
        assertEquals(whole, rule.shell(two, 1000).takes((float) whole - 1), 1e-3, "a slug: the punch is in the blow");
        // four shells in a second share a blow
        double all = 0;
        for (int t = 5; t <= 20; t += 5) {
            var next = rule.shell(one, 1000 + t);
            assertNotSame(shell, next);
            all += next.takes(1000F);
        }
        assertEquals(whole, all, 1e-3);
    }

    @Test
    void theOldIsForgotten() {
        rule.pace(one, "desh_sword", 100, 1, SWORD, 1);
        rule.stun(two, 100);
        rule.sweep(150);
        assertFalse(rule.stun(two, 150));
        rule.sweep(100 + MeleeRule.KEEP);
        assertTrue(rule.stun(two, 100 + MeleeRule.KEEP));
    }
}
